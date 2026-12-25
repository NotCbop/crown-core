package com.github.NGoedix.videoplayer.web;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * The website's answers as small json files, so screens open at once and still work offline. Losing it costs nothing, so
 * a file that can't be read or written is simply not there.
 */
final class DiskCache {

    record Entry(long saved, JsonElement data) {}

    private final Path dir;

    DiskCache(Path dir) {
        this.dir = dir;
    }

    Entry read(String name) {
        try {
            JsonObject o = JsonParser.parseString(Files.readString(file(name))).getAsJsonObject();
            return new Entry(o.get("saved").getAsLong(), o.get("data"));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    void write(String name, long saved, JsonElement data) {
        JsonObject o = new JsonObject();
        o.addProperty("saved", saved);
        o.add("data", data);
        Path file = file(name), part = file.resolveSibling(file.getFileName() + ".part");
        try {
            Files.createDirectories(dir);
            Files.writeString(part, o.toString());
            try {
                Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
        }
    }

    /** Event ids come from the website, so nothing but plain characters may reach the file name. */
    private Path file(String name) {
        return dir.resolve(name.replaceAll("[^A-Za-z0-9_-]", "_") + ".json");
    }
}
