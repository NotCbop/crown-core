package com.github.NGoedix.videoplayer.recap;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.recap.RecapData.TeamLine;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntToDoubleFunction;
import java.util.function.ToDoubleFunction;

/**
 * The teams as a race: every strip is as long as the team's coins, so gaps are real distances. The order is read from
 * the numbers on show, which is why a team that counts past another one glides past it at that very moment.
 */
final class Ladder {

    static final int PLACE_W = 22;
    private static final int GAIN_W = 40;

    private final Map<String, Motion.Glide> rows = new HashMap<>();
    private final Map<String, Motion.Glide> lengths = new HashMap<>();
    private int myPlace;

    /** Your team's place as drawn last, 0 before the first frame. */
    int myPlace() {
        return myPlace;
    }

    /**
     * @param shown  the value to draw now, {@code max} the longest strip's
     * @param arrive 0..1 per row index, for a staggered entrance
     * @param gain   writes what each team got in this game after its strip
     */
    void draw(GuiGraphics g, List<TeamLine> teams, String mine, ToDoubleFunction<TeamLine> shown, double max, int x, int y, int w,
              int rowH, int pitch, float alpha, IntToDoubleFunction arrive, boolean gain) {
        List<TeamLine> order = new ArrayList<>(teams);
        order.sort((a, b) -> Double.compare(shown.applyAsDouble(b), shown.applyAsDouble(a)));
        int full = w - PLACE_W - (gain ? GAIN_W : 0);
        TeamLine own = null;
        int ownIndex = 0;
        for (int i = 0; i < order.size(); i++) {
            TeamLine t = order.get(i);
            float in = (float) arrive.applyAsDouble(i);
            // The places stand still; only the teams move past them.
            Icon.place(g, place(order, t, shown), x + 1, y + i * pitch + (rowH - 16) / 2f, alpha * in, Ink.NIGHT);
            if (t.id().equals(mine)) {
                own = t;
                ownIndex = i;
                continue;
            }
            row(g, t, false, shown, max, i, x, y, full, rowH, pitch, alpha, in, gain);
        }
        // Last, so that your row passes in front of the others.
        if (own == null) return;
        myPlace = place(order, own, shown);
        row(g, own, true, shown, max, ownIndex, x, y, full, rowH, pitch, alpha, (float) arrive.applyAsDouble(ownIndex), gain);
    }

    /** Shared on ties. */
    private static int place(List<TeamLine> order, TeamLine of, ToDoubleFunction<TeamLine> shown) {
        double value = Math.floor(shown.applyAsDouble(of));
        int place = 1;
        for (TeamLine o : order) if (Math.floor(shown.applyAsDouble(o)) > value) place++;
        return place;
    }

    private void row(GuiGraphics g, TeamLine t, boolean mine, ToDoubleFunction<TeamLine> shown, double max, int index, int x, int y, int full,
                     int rowH, int pitch, float alpha, float in, boolean gain) {
        double value = shown.applyAsDouble(t);
        float ry = rows.computeIfAbsent(t.id(), k -> new Motion.Glide(520f)).to(index * pitch);
        float a = alpha * in;
        if (a <= 0.01f) return;
        String total = Type.number((long) Math.floor(value));
        int need = 16 + Math.min(Type.width(Type.title(t.name())), full - 60) + 8 + Type.width(Type.title(total)) + 14;
        float share = max <= 0 ? 0f : (float) (value / max);
        int len = Math.round(lengths.computeIfAbsent(t.id(), k -> new Motion.Glide(120f)).to(Math.min(full, Math.max(need, share * full))));

        g.pose().pushMatrix();
        g.pose().translate(x - (Motion.reduced() ? 0f : (1f - in) * 18f), y + ry);
        int sx = PLACE_W, ty = (rowH - 7) / 2;
        if (mine) Kit.strip(g, sx - 2, -1, len + 4, rowH + 2, Ink.GOLD, a, 9);
        Kit.strip(g, sx, 0, len, rowH, t.rgb(), a, 8);
        t.emblem(g, sx + 2, (rowH - 9) / 2f, 9, a);
        int ink = Ink.a(a, Ink.textOn(t.rgb()));
        Type.on(g, Type.fit(t.name(), Type.TITLE, Math.max(20, len - 38 - Type.width(Type.title(total)))), sx + 15, ty, ink, t.rgb(), Type.LEFT);
        Type.on(g, Type.title(total), sx + len - 11, ty, ink, t.rgb(), Type.RIGHT);
        if (gain && t.coins() > 0) {
            // Two rows passing each other would print these on top of one another.
            float still = mine ? 1f : 1f - Ink.clamp01(Math.abs(ry - index * pitch) / pitch * 2f);
            Type.on(g, Type.title(Type.signed(t.coins())), sx + len + 4, ty, Ink.a(a * still, mine ? Ink.GOLD : Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
        }
        g.pose().popMatrix();
    }
}
