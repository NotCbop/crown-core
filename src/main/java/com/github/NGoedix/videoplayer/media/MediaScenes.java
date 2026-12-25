package com.github.NGoedix.videoplayer.media;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Art;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Base64;

/**
 * Demo scenes. They put a picture together from the pack's art, save it as a real PNG or GIF and hand it over in the
 * same messages the server sends, so everything but the network is the real thing.
 */
final class MediaScenes {

    private static final int PART = 18_000;

    private interface Drawing {
        byte[] file() throws IOException;
    }

    private MediaScenes() {}

    static void register() {
        Scenes.add("media.image", "Picture in the middle", () -> show(MediaScenes::winners, "center", 44, "Blue Bats win the Crown"));
        Scenes.add("media.gif", "Animated picture at the top", () -> show(MediaScenes::nextGame, "top", 30, "Up next"));
        Scenes.add("media.full", "Picture on the whole screen", () -> show(MediaScenes::winners, "full", 90, "Blue Bats win the Crown"));
        Scenes.add("media.left", "Picture on the left", () -> show(MediaScenes::winners, "left", 26, "Your champions"));
        Scenes.add("media.right", "Picture on the right", () -> show(MediaScenes::winners, "right", 26, ""));
        Scenes.add("media.corner", "Picture in the corner", () -> show(MediaScenes::head, "corner", 18, "Go Bats"));
        Scenes.add("media.hide", "Take the picture down", ServerMedia::hide);
    }

    private static void show(Drawing drawing, String place, int size, String caption) {
        byte[] file;
        try {
            file = drawing.file();
        } catch (IOException e) {
            Reference.LOGGER.warn("The demo picture could not be made: {}", e.toString());
            return;
        }
        String id = MediaLibrary.hash(file);
        for (int at = 0; at < file.length; at += PART) {
            JsonObject part = new JsonObject();
            part.addProperty("action", "part");
            part.addProperty("id", id);
            part.addProperty("size", file.length);
            part.addProperty("at", at);
            part.addProperty("data", Base64.getEncoder().encodeToString(Arrays.copyOfRange(file, at, Math.min(file.length, at + PART))));
            ServerMedia.accept(part);
        }
        JsonObject show = new JsonObject();
        show.addProperty("action", "show");
        show.addProperty("id", id);
        show.addProperty("place", place);
        show.addProperty("size", size);
        show.addProperty("ms", 7_000);
        show.addProperty("caption", caption);
        ServerMedia.accept(show);
    }

    // ---- pictures ----

    private static BufferedImage art(String path) throws IOException {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(Art.pack(path))) {
            return ImageIO.read(in);
        }
    }

    /** A 960x540 winners' picture: the team's head under a crown, on the light beams of its card. */
    private static byte[] winners() throws IOException {
        BufferedImage picture = new BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = picture.createGraphics();
        g.setColor(new Color(0x4A78FF));
        g.fillRect(0, 0, 960, 540);
        g.setColor(new Color(0x5789FF));
        g.fillPolygon(new int[]{130, 860, 610, 370}, new int[]{0, 0, 540, 540}, 4);
        g.setColor(new Color(0x216FD3));
        g.fillPolygon(new int[]{0, 190, 0}, new int[]{372, 540, 540}, 3);
        g.fillPolygon(new int[]{960, 770, 960}, new int[]{372, 540, 540}, 3);
        g.drawImage(art("_fonts/team/blue"), 336, 210, 288, 288, null);
        g.drawImage(art("_fonts/crown"), 400, 74, 160, 160, null);
        BufferedImage star = art("_fonts/star");
        g.drawImage(star, 150, 250, 96, 96, null);
        g.drawImage(star, 714, 250, 96, 96, null);
        g.dispose();
        return png(picture);
    }

    /** The pack's own 16x16 head, to see small pixel art stay sharp on the card. */
    private static byte[] head() throws IOException {
        return png(art("_fonts/team/blue"));
    }

    private static byte[] png(BufferedImage picture) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(picture, "png", out);
        return out.toByteArray();
    }

    /** Sky Battle's logo over the game's own moving checker, as an animation of eight frames. */
    private static byte[] nextGame() throws IOException {
        BufferedImage strip = art("games/sky_battle_anim"), logo = art("_fonts/sky_battle");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
            writer.setOutput(stream);
            writer.prepareWriteSequence(null);
            for (int i = 0; i < 8; i++) {
                BufferedImage frame = new BufferedImage(384, 216, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = frame.createGraphics();
                for (int x = 0; x < 384; x += 64) {
                    for (int y = 0; y < 216; y += 64) {
                        g.drawImage(strip, x, y, x + 64, y + 64, 0, i * 32, 32, i * 32 + 32, null);
                    }
                }
                g.drawImage(logo, 22, -10, 340, 236, null);
                g.dispose();
                writer.writeToSequence(new IIOImage(frame, null, timing(writer, frame, 15)), null);
            }
            writer.endWriteSequence();
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    private static IIOMetadata timing(ImageWriter writer, BufferedImage frame, int hundredths) throws IOException {
        IIOMetadata meta = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(frame), null);
        IIOMetadataNode root = new IIOMetadataNode(meta.getNativeMetadataFormatName());
        IIOMetadataNode control = new IIOMetadataNode("GraphicControlExtension");
        control.setAttribute("disposalMethod", "none");
        control.setAttribute("userInputFlag", "FALSE");
        control.setAttribute("transparentColorFlag", "FALSE");
        control.setAttribute("transparentColorIndex", "0");
        control.setAttribute("delayTime", Integer.toString(hundredths));
        root.appendChild(control);
        meta.mergeTree(meta.getNativeMetadataFormatName(), root);
        return meta;
    }
}
