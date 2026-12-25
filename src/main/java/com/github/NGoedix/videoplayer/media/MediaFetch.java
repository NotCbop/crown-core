package com.github.NGoedix.videoplayer.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Downloads a picture. The server only names it: this list decides where the client may go, on every redirect too, so
 * nobody can use the event to make players' computers open other addresses.
 */
final class MediaFetch {

    private static final Set<String> HOSTS = Set.of("crown-championship.cc", "www.crown-championship.cc",
            "cdn.discordapp.com", "media.discordapp.net");
    private static final int MAX_REDIRECTS = 3;
    private static final int MAX_SECONDS = 15;

    private static HttpClient http;

    private MediaFetch() {}

    static boolean allowed(String url) {
        if (url.isEmpty() || url.length() > 1024) return false;
        try {
            return allowed(URI.create(url));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean allowed(URI uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                && (uri.getPort() == -1 || uri.getPort() == 443) && HOSTS.contains(uri.getHost().toLowerCase(Locale.ROOT));
    }

    /** Blocking. Fails when the file is larger than {@code maxBytes} or does not arrive in time. */
    static byte[] get(String url, int maxBytes) throws IOException, InterruptedException {
        if (http == null) {
            http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(8)).build();
        }
        URI at = URI.create(url);
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            if (!allowed(at)) throw new IOException("that address is not on the list");
            HttpRequest request = HttpRequest.newBuilder(at).header("User-Agent", "CrownCore")
                    .timeout(Duration.ofSeconds(MAX_SECONDS)).GET().build();
            HttpResponse<InputStream> reply = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = reply.body()) {
                int code = reply.statusCode();
                if (code == 200) return read(in, maxBytes);
                String next = reply.headers().firstValue("Location").orElse("");
                if (code < 300 || code >= 400 || next.isEmpty()) throw new IOException("the website answered " + code);
                at = at.resolve(next);
            } catch (IllegalArgumentException e) {
                throw new IOException("a broken redirect");
            }
        }
        throw new IOException("too many redirects");
    }

    private static byte[] read(InputStream in, int maxBytes) throws IOException {
        // Closing the stream is the only way to end a read that got stuck.
        CompletableFuture<Void> limit = new CompletableFuture<>();
        limit.completeOnTimeout(null, MAX_SECONDS, TimeUnit.SECONDS).thenRun(() -> closeQuietly(in));
        try {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buffer = new byte[16_384];
            for (int n; (n = in.read(buffer)) >= 0; ) {
                if (all.size() + n > maxBytes) throw new IOException("larger than " + maxBytes / 1_048_576 + " MB");
                all.write(buffer, 0, n);
            }
            return all.toByteArray();
        } finally {
            limit.cancel(false);
        }
    }

    private static void closeQuietly(InputStream in) {
        try {
            in.close();
        } catch (IOException e) {
            // already closed
        }
    }
}
