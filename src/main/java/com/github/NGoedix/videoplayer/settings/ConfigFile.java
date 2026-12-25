package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.Reference;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Saving what the player set up so that neither a crash nor a typo in the file costs all of it. */
public final class ConfigFile {

    private ConfigFile() {}

    /** Replaces the file in one step: a crash while writing leaves the old one. */
    public static void write(Path file, String text) throws IOException {
        Path fresh = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(fresh, text);
        Files.move(fresh, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Sets a file aside that could not be read, before the next save writes over it. */
    public static void keepBroken(Path file) {
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not set the unreadable " + file.getFileName() + " aside: " + e);
        }
    }
}
