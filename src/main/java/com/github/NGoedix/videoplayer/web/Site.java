package com.github.NGoedix.videoplayer.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the website's public tables. The address and the public key are the ones the website itself hands to every
 * browser; they are looked up when needed and kept in memory only, so they can change without a mod update and are never
 * written to a file or the log. Blocking: call it off the render thread.
 */
final class Site {

    static final String HOME = "https://www.crown-championship.cc";

    private static final Pattern URL = Pattern.compile("\\burl:\\s*'(https?://[^']+)'");
    private static final Pattern KEY = Pattern.compile("\\banonKey:\\s*'([^']+)'");
    /** The website never sends more rows at once, whatever is asked for. */
    private static final int PAGE = 1000;
    private static final int MAX_ROWS = 200_000;
    /** After a failure every request fails at once for a moment, so several open screens don't each wait for a timeout. */
    private static final long DOWN_MS = 5_000;
    /** For a whole answer. The request's own timeout ends with the headers, a body that stops half way would hang for ever. */
    private static final long ANSWER_S = 30;

    private record Access(String url, String key) {}

    private final String home;
    private HttpClient http;
    private Access access;
    private long downUntil;
    private String downWhy;
    private int requests;

    Site(String home) {
        this.home = home;
    }

    /** All rows of {@code table?query}, however many pages that takes. The query must have an order. */
    synchronized JsonArray rows(String query) throws SiteException {
        if (System.nanoTime() / 1_000_000 < downUntil) throw new SiteException(downWhy);
        try {
            boolean known = access != null;
            try {
                return pages(query);
            } catch (Refused e) {
                // The key or address may have been replaced since it was looked up.
                if (!known) throw new SiteException(SiteException.CHANGED);
                access = null;
                try {
                    return pages(query);
                } catch (Refused again) {
                    throw new SiteException(SiteException.CHANGED);
                }
            }
        } catch (SiteException e) {
            downUntil = System.nanoTime() / 1_000_000 + DOWN_MS;
            downWhy = e.getMessage();
            throw e;
        }
    }

    /** How many requests were sent so far. */
    synchronized int requests() {
        return requests;
    }

    private JsonArray pages(String query) throws SiteException, Refused {
        if (access == null) access = discover();
        JsonArray all = new JsonArray();
        while (true) {
            HttpResponse<String> reply = get(HttpRequest.newBuilder(uri(access.url() + "/rest/v1/" + query
                            + "&limit=" + PAGE + "&offset=" + all.size()))
                    .header("apikey", access.key()).header("Prefer", "count=exact"));
            JsonArray page;
            try {
                page = JsonParser.parseString(reply.body()).getAsJsonArray();
            } catch (JsonParseException | IllegalStateException e) {
                throw new SiteException(SiteException.CHANGED);
            }
            all.addAll(page);
            if (page.isEmpty() || all.size() >= total(reply) || all.size() > MAX_ROWS) return all;
        }
    }

    /** From "0-999/12359"; without a total the pages are read until one is empty. */
    private static int total(HttpResponse<String> reply) {
        String range = reply.headers().firstValue("Content-Range").orElse("");
        try {
            return Integer.parseInt(range.substring(range.indexOf('/') + 1));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private Access discover() throws SiteException, Refused {
        String script = get(HttpRequest.newBuilder(uri(home + "/supabase-config.js"))).body();
        Matcher url = URL.matcher(script), key = KEY.matcher(script);
        if (!url.find() || !key.find()) throw new SiteException(SiteException.CHANGED);
        // The key and every answer would cross the net in the open.
        if (home.startsWith("https:") && !url.group(1).startsWith("https:")) throw new SiteException(SiteException.CHANGED);
        return new Access(url.group(1).replaceAll("/+$", ""), key.group(1));
    }

    private static URI uri(String text) throws SiteException {
        try {
            return URI.create(text);
        } catch (IllegalArgumentException e) {
            throw new SiteException(SiteException.CHANGED);
        }
    }

    private HttpResponse<String> get(HttpRequest.Builder builder) throws SiteException, Refused {
        if (http == null) {
            // The bare domain redirects to www, and Java follows nothing unless told to.
            http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build();
        }
        HttpRequest request;
        try {
            request = builder.header("User-Agent", "CrownCore").timeout(Duration.ofSeconds(15)).GET().build();
        } catch (IllegalArgumentException e) {
            throw new SiteException(SiteException.CHANGED);
        }
        String why = SiteException.OFFLINE;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                if (attempt > 0) Thread.sleep(800);
                requests++;
                HttpResponse<String> reply = send(request);
                int code = reply.statusCode();
                if (code == 200 || code == 206) return reply;
                if (code != 429 && code < 500) throw new Refused();
                why = SiteException.BUSY;
            } catch (ExecutionException | TimeoutException e) {
                why = SiteException.OFFLINE;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new SiteException(why);
    }

    private HttpResponse<String> send(HttpRequest request) throws ExecutionException, TimeoutException, InterruptedException {
        CompletableFuture<HttpResponse<String>> answer = http.sendAsync(request, HttpResponse.BodyHandlers.ofString());
        try {
            return answer.get(ANSWER_S, TimeUnit.SECONDS);
        } finally {
            answer.cancel(true);
        }
    }

    /** The website understood the request and said no. */
    private static final class Refused extends Exception {
        Refused() {
            super(null, null, false, false);
        }
    }
}
