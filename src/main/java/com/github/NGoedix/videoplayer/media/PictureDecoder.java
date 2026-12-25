package com.github.NGoedix.videoplayer.media;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Set;

/**
 * PNG, JPG and GIF to pixels with the readers that come with Java. The size is checked before any pixel is read, so a
 * small file that unpacks to something enormous is refused. Slow: never call it on the render thread.
 */
final class PictureDecoder {

    static final int MAX_SIDE = 2048;
    static final int MAX_FRAMES = 200;
    /** Pixels kept for one animation, 4 bytes each. */
    private static final long MAX_KEPT = 20_000_000;
    private static final long MAX_NANOS = 8_000_000_000L;
    /** What browsers use for frames that ask for no time at all. */
    private static final int DEFAULT_DELAY = 100;
    /** Every scan of a JPG is another pass over the whole picture. Real ones have about ten. */
    private static final int MAX_SCANS = 100;
    /** The parts of a PNG that make the picture. Its texts and profiles can unpack to gigabytes in Java's reader. */
    private static final Set<String> PNG_PARTS = Set.of("IHDR", "PLTE", "tRNS", "IDAT", "IEND");

    private PictureDecoder() {}

    /** @param boxW the room it will get on screen, in GUI pixels */
    static Picture decode(byte[] file, float boxW, float boxH, float guiScale) throws IOException {
        String format = format(file);
        if (format.equals("png")) file = pictureOnly(file);
        if (format.equals("jpeg") && scans(file) > MAX_SCANS) throw new IOException("too many scans");
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName(format);
        if (!readers.hasNext()) throw new IOException("no " + format + " reader");
        ImageReader reader = readers.next();
        try (MemoryCacheImageInputStream in = new MemoryCacheImageInputStream(new ByteArrayInputStream(file))) {
            reader.setInput(in, false, false);
            return format.equals("gif") ? animation(reader, boxW, boxH, guiScale) : still(reader, boxW, boxH, guiScale);
        } catch (RuntimeException e) {
            // The readers answer damaged files with whatever goes wrong first.
            throw new IOException("damaged " + format + " file", e);
        } finally {
            reader.dispose();
        }
    }

    /** The PNG without everything that is not needed to draw it. */
    static byte[] pictureOnly(byte[] png) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(png.length);
        out.write(png, 0, 8);
        ByteBuffer in = ByteBuffer.wrap(png);
        for (int at = 8; at + 12 <= png.length; ) {
            int length = in.getInt(at);
            if (length < 0 || length > png.length - at - 12) throw new IOException("damaged png file");
            if (PNG_PARTS.contains(new String(png, at + 4, 4, StandardCharsets.US_ASCII))) out.write(png, at, length + 12);
            at += length + 12;
        }
        return out.toByteArray();
    }

    private static int scans(byte[] jpeg) {
        int n = 0;
        for (int i = 0; i + 1 < jpeg.length; i++) if ((jpeg[i] & 255) == 0xFF && (jpeg[i + 1] & 255) == 0xDA) n++;
        return n;
    }

    /** Fails for everything that is not a picture. */
    static String format(byte[] f) throws IOException {
        if (f.length > 8) {
            if ((f[0] & 255) == 0x89 && f[1] == 'P' && f[2] == 'N' && f[3] == 'G') return "png";
            if ((f[0] & 255) == 0xFF && (f[1] & 255) == 0xD8) return "jpeg";
            if (f[0] == 'G' && f[1] == 'I' && f[2] == 'F' && f[3] == '8') return "gif";
        }
        throw new IOException("not a PNG, JPG or GIF");
    }

    private static Picture still(ImageReader reader, float boxW, float boxH, float guiScale) throws IOException {
        int w = reader.getWidth(0), h = reader.getHeight(0);
        checkSize(w, h);
        BufferedImage canvas = canvas(w, h);
        Graphics2D g = canvas.createGraphics();
        g.drawImage(reader.read(0), 0, 0, null);
        g.dispose();
        Fit fit = Fit.of(w, h, boxW, boxH, guiScale);
        return new Picture(w, h, fit.px(), fit.py(), fit.smooth(), new int[][]{scaled(canvas, fit.px(), fit.py())}, new int[]{0});
    }

    // ---- GIF ----

    /** Position, time and clean-up rule of one GIF frame. */
    private record Step(int x, int y, int delay, String disposal) {}

    private static Picture animation(ImageReader reader, float boxW, float boxH, float guiScale) throws IOException {
        int count = reader.getNumImages(true);
        if (count < 1 || count > MAX_FRAMES) throw new IOException(count + " frames");
        Node screen = child(root(reader.getStreamMetadata()), "LogicalScreenDescriptor");
        int w = number(screen, "logicalScreenWidth", reader.getWidth(0));
        int h = number(screen, "logicalScreenHeight", reader.getHeight(0));
        checkSize(w, h);
        Fit fit = Fit.of(w, h, boxW, boxH, guiScale).within(MAX_KEPT / count);
        BufferedImage canvas = canvas(w, h);
        int[] pixels = pixels(canvas);
        int[][] frames = new int[count][];
        int[] ends = new int[count];
        int time = 0;
        long start = System.nanoTime();
        Graphics2D g = canvas.createGraphics();
        try {
            for (int i = 0; i < count; i++) {
                if (System.nanoTime() - start > MAX_NANOS) throw new IOException("takes too long to unpack");
                checkSize(reader.getWidth(i), reader.getHeight(i));
                Step step = step(reader.getImageMetadata(i));
                BufferedImage frame = reader.read(i);
                // Before the first frame there is nothing to go back to; other players leave it standing then.
                int[] before = i > 0 && step.disposal().equals("restoreToPrevious") ? pixels.clone() : null;
                g.drawImage(frame, step.x(), step.y(), null);
                frames[i] = scaled(canvas, fit.px(), fit.py());
                time += step.delay();
                ends[i] = time;
                if (before != null) {
                    System.arraycopy(before, 0, pixels, 0, before.length);
                } else if (step.disposal().equals("restoreToBackgroundColor")) {
                    g.setComposite(AlphaComposite.Clear);
                    g.fillRect(step.x(), step.y(), frame.getWidth(), frame.getHeight());
                    g.setComposite(AlphaComposite.SrcOver);
                }
            }
        } finally {
            g.dispose();
        }
        return new Picture(w, h, fit.px(), fit.py(), fit.smooth(), frames, ends);
    }

    private static Step step(IIOMetadata meta) {
        Node root = root(meta);
        Node place = child(root, "ImageDescriptor"), control = child(root, "GraphicControlExtension");
        int delay = number(control, "delayTime", 0) * 10;
        return new Step(number(place, "imageLeftPosition", 0), number(place, "imageTopPosition", 0),
                delay <= 10 ? DEFAULT_DELAY : delay, attribute(control, "disposalMethod"));
    }

    private static Node root(IIOMetadata meta) {
        return meta == null ? null : meta.getAsTree(meta.getNativeMetadataFormatName());
    }

    private static Node child(Node parent, String name) {
        for (Node n = parent == null ? null : parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n.getNodeName().equals(name)) return n;
        }
        return null;
    }

    private static String attribute(Node node, String name) {
        NamedNodeMap all = node == null ? null : node.getAttributes();
        Node value = all == null ? null : all.getNamedItem(name);
        return value == null ? "" : value.getNodeValue();
    }

    private static int number(Node node, String name, int fallback) {
        try {
            return Integer.parseInt(attribute(node, name));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    // ---- pixels ----

    private static void checkSize(int w, int h) throws IOException {
        if (w < 1 || h < 1 || w > MAX_SIDE || h > MAX_SIDE) throw new IOException(w + "x" + h + " pixels");
    }

    private static BufferedImage canvas(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    private static int[] pixels(BufferedImage canvas) {
        return ((DataBufferInt) canvas.getRaster().getDataBuffer()).getData();
    }

    /** Averages every source pixel into the smaller picture, weighted by its opacity so edges get no dark fringe. */
    private static int[] scaled(BufferedImage canvas, int w, int h) {
        int[] in = pixels(canvas);
        int srcW = canvas.getWidth(), srcH = canvas.getHeight();
        int[] out = new int[w * h];
        if (w == srcW && h == srcH) {
            for (int i = 0; i < out.length; i++) out[i] = abgr(in[i]);
            return out;
        }
        float stepX = srcW / (float) w, stepY = srcH / (float) h;
        for (int y = 0; y < h; y++) {
            float top = y * stepY, bottom = Math.min(srcH, top + stepY);
            for (int x = 0; x < w; x++) {
                float left = x * stepX, right = Math.min(srcW, left + stepX);
                out[y * w + x] = average(in, srcW, left, top, right, bottom);
            }
        }
        return out;
    }

    private static int average(int[] in, int srcW, float left, float top, float right, float bottom) {
        float a = 0, r = 0, g = 0, b = 0, area = 0;
        for (int y = (int) top; y < bottom; y++) {
            float high = Math.min(bottom, y + 1) - Math.max(top, y);
            for (int x = (int) left; x < right; x++) {
                float share = high * (Math.min(right, x + 1) - Math.max(left, x));
                int c = in[y * srcW + x];
                float seen = share * (c >>> 24);
                area += share;
                a += seen;
                r += seen * ((c >> 16) & 255);
                g += seen * ((c >> 8) & 255);
                b += seen * (c & 255);
            }
        }
        if (a < 0.5f * area) return 0;
        return Math.round(a / area) << 24 | Math.round(b / a) << 16 | Math.round(g / a) << 8 | Math.round(r / a);
    }

    private static int abgr(int argb) {
        return argb & 0xFF00FF00 | (argb >> 16) & 0xFF | (argb & 0xFF) << 16;
    }
}
