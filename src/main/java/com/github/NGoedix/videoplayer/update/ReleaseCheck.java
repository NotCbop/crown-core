package com.github.NGoedix.videoplayer.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Asks Modrinth which CrownCore is the newest for this Minecraft. A plain public request: nothing about the player or
 * their version goes along. No answer within five seconds, or any other trouble, counts as "nothing new".
 */
final class ReleaseCheck {

    private static final String VERSIONS = "https://api.modrinth.com/v2/project/crown-core/version";
    private static final Duration PATIENCE = Duration.ofSeconds(5);
    /** The answer ends up on the title screen, so only something that reads like a version gets there. */
    private static final Pattern VERSION = Pattern.compile("\\d{1,4}(\\.\\d{1,4}){0,3}([-+][0-9A-Za-z.]{1,24})?");

    private ReleaseCheck() {}

    /** @param found gets the newest release, on a thread of its own; not called when there is no usable answer */
    static void start(String minecraft, Consumer<String> found) {
        Thread worker = new Thread(() -> {
            String newest = newest(minecraft);
            if (newest != null) found.accept(newest);
        }, "crown-update-check");
        worker.setDaemon(true);
        worker.start();
    }

    static boolean readable(String version) {
        return version != null && VERSION.matcher(version).matches();
    }

    private static String newest(String minecraft) {
        String query = "?game_versions=" + list(minecraft) + "&loaders=" + list("fabric");
        HttpRequest request = HttpRequest.newBuilder(URI.create(VERSIONS + query))
                .header("User-Agent", "CrownCore").timeout(PATIENCE).GET().build();
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(PATIENCE).build()) {
            HttpResponse<String> answer = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return answer.statusCode() == 200 ? newestOf(JsonParser.parseString(answer.body()).getAsJsonArray()) : null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Full releases only: whoever tests a beta knows where to find the next one. */
    private static String newestOf(JsonArray versions) {
        String best = null;
        for (JsonElement e : versions) {
            JsonObject v = e.getAsJsonObject();
            String number = v.get("version_number").getAsString();
            if (!"release".equals(v.get("version_type").getAsString()) || !readable(number)) continue;
            if (best == null || CrownUpdateGate.compareVersions(number, best) > 0) best = number;
        }
        return best;
    }

    private static String list(String value) {
        return URLEncoder.encode("[\"" + value + "\"]", StandardCharsets.UTF_8);
    }
}
