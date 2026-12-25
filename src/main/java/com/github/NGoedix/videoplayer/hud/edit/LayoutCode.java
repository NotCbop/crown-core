package com.github.NGoedix.videoplayer.hud.edit;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** A layout as one short word to send to a friend: only what differs from the defaults, packed. */
final class LayoutCode {

    private static final String PREFIX = "crown1-";
    /** Far more than any real layout; stops a hostile code from unpacking without end. */
    private static final int LIMIT = 32 * 1024;

    private LayoutCode() {}

    static String write(List<Element> elements) {
        StringBuilder text = new StringBuilder();
        for (Element e : elements) {
            Spot s = e.spot();
            if (s.same(e.home())) continue;
            text.append(e.key).append(' ').append(brief(s.x())).append(' ').append(brief(s.y())).append(' ')
                    .append(brief(s.scale())).append(' ').append(s.on() ? '1' : '0').append('\n');
        }
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(pack(text.toString().getBytes(StandardCharsets.UTF_8)));
    }

    /** The spots in a code (elements it leaves out sit at home), or null when it is not one. */
    static Map<String, Spot> read(String code) {
        String c = code == null ? "" : code.strip();
        if (!c.startsWith(PREFIX) || c.length() > LIMIT) return null;
        try {
            Map<String, Spot> spots = new HashMap<>();
            String text = new String(unpack(Base64.getUrlDecoder().decode(c.substring(PREFIX.length()))), StandardCharsets.UTF_8);
            for (String line : text.split("\n")) {
                if (line.isEmpty()) continue;
                String[] p = line.split(" ");
                if (p.length != 5) return null;
                spots.put(p[0], new Spot(number(p[1]), number(p[2]), number(p[3]), p[4].equals("1")));
            }
            return spots;
        } catch (IllegalArgumentException | DataFormatException e) {
            return null;
        }
    }

    private static float number(String s) {
        float f = Float.parseFloat(s);
        if (!Float.isFinite(f)) throw new NumberFormatException(s);
        return f;
    }

    private static String brief(float v) {
        String s = String.format(Locale.ROOT, "%.4f", v);
        return s.replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static byte[] pack(byte[] raw) {
        Deflater d = new Deflater(Deflater.BEST_COMPRESSION, true);
        d.setInput(raw);
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[512];
        while (!d.finished()) out.write(buffer, 0, d.deflate(buffer));
        d.end();
        return out.toByteArray();
    }

    private static byte[] unpack(byte[] packed) throws DataFormatException {
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[512];
            while (!inflater.finished()) {
                int n = inflater.inflate(buffer);
                if (n == 0 || out.size() > LIMIT) throw new DataFormatException("not a layout");
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } finally {
            inflater.end();
        }
    }
}
