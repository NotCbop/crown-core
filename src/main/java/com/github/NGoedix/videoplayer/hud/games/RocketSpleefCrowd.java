package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who is still flying: a chip for every player in blocks of their team, which drops out when they do. For the last
 * five the chips make way for their faces.
 */
final class RocketSpleefCrowd {

    private static final int FINAL = 5;
    private static final int CHIP_W = 3, CHIP_H = 7, BLOCK = 18, PER_ROW = 5;

    private record Block(CrownState.Team team, List<CrownState.Player> players) {}

    private final Map<UUID, Motion.Glide> up = new HashMap<>();
    private final List<CrownState.Player> finalists = new ArrayList<>();
    private final Motion.Glide faces = new Motion.Glide(500f, 0f);
    private final Motion.Glide figure = new Motion.Glide(300f);
    private List<Block> blocks = List.of();
    private Object seenPlayers, seenTeams;
    private int alive;

    void clear() {
        up.clear();
        finalists.clear();
        faces.snap(0f);
        seenPlayers = null;
    }

    /** Sorted by team number so nobody changes place; only done when the roster was sent again. */
    private void refresh() {
        if (seenPlayers == CrownState.players() && seenTeams == CrownState.teams()) return;
        seenPlayers = CrownState.players();
        seenTeams = CrownState.teams();
        List<Block> now = new ArrayList<>();
        List<CrownState.Player> standing = new ArrayList<>();
        for (CrownState.Team team : CrownState.teams()) {
            List<CrownState.Player> members = CrownState.members(team.id());
            if (members.isEmpty()) continue;
            now.add(new Block(team, members.size() > 4 ? members.subList(0, 4) : members));
            for (CrownState.Player p : members) if (p.status() == CrownState.Status.ALIVE) standing.add(p);
        }
        now.sort(Comparator.comparingInt(b -> b.team().number()));
        blocks = now;
        alive = standing.size();
        if (alive > FINAL) {
            finalists.clear();
        } else if (standing.stream().anyMatch(p -> finalists.stream().noneMatch(f -> f.id().equals(p.id())))) {
            finalists.clear();
            standing.sort(Comparator.comparingInt(p -> p.teamInfo() == null ? 0 : p.teamInfo().number()));
            finalists.addAll(standing);
        }
    }

    void draw(GuiGraphics g, int x, int y, int width, float alpha, int surface) {
        refresh();
        Type.gold(g, Type.number(alive), x, y + 1, 2, alpha, Type.LEFT);
        float label = x + figure.to(Type.width(Type.title(Type.number(alive))) * 2 + 4);
        int quiet = Ink.a(alpha, Ink.quietOn(surface));
        Type.on(g, Type.title(alive == 1 ? "player" : "players"), label, y - 1, quiet, surface, Type.LEFT);
        Type.on(g, Type.title("left"), label, y + 9, quiet, surface, Type.LEFT);
        float f = faces.to(finalists.isEmpty() ? 0f : 1f);
        int right = x + width;
        if (f < 0.98f) {
            Draw.clip(g, x, y - 2, width, CHIP_H * 2 + 5);
            chips(g, right - Math.min(PER_ROW, blocks.size()) * BLOCK + 3, y, alpha * (1f - f), surface);
            Draw.unclip(g);
        }
        if (f > 0.02f) faces(g, right, y - 1, alpha * f);
    }

    private void chips(GuiGraphics g, int x, int y, float alpha, int surface) {
        CrownState.Player subject = CrownState.player(Spectate.subject());
        int shift = blocks.size() <= PER_ROW ? 5 : 0;
        Draw.begin();
        for (int i = 0; i < blocks.size(); i++) {
            Block block = blocks.get(i);
            int bx = x + i % PER_ROW * BLOCK, by = y + i / PER_ROW * (CHIP_H + 2) + shift;
            int rgb = block.team().rgb();
            for (int n = 0; n < block.players().size(); n++) {
                chip(g, block.players().get(n), bx + n * (CHIP_W + 1), by, rgb, alpha, surface);
            }
            if (subject != null && subject.team().equals(block.team().id())) {
                Draw.fill(g, bx, by + CHIP_H, bx + block.players().size() * (CHIP_W + 1) - 1, by + CHIP_H + 1, Ink.a(alpha, Ink.GOLD));
            }
        }
        Draw.end(g);
    }

    private void chip(GuiGraphics g, CrownState.Player p, int x, int y, int rgb, float alpha, int surface) {
        Draw.fill(g, x, y, x + CHIP_W, y + CHIP_H, Ink.a(alpha, Ink.dark(Ink.mix(surface, rgb, 0.18f), 0.35f)));
        boolean in = p.status() == CrownState.Status.ALIVE;
        float here = up.computeIfAbsent(p.id(), k -> new Motion.Glide(620f, in ? 1f : 0f)).to(in ? 1f : 0f);
        if (here <= 0.02f) return;
        int drop = Motion.reduced() ? 0 : Math.round((1f - here) * 6f);
        float a = alpha * here;
        Draw.fill(g, x, y + drop, x + CHIP_W, y + drop + CHIP_H, Ink.a(a, rgb));
        Draw.fill(g, x, y + drop, x + CHIP_W, y + drop + 1, Ink.a(a, Ink.light(rgb, 0.5f)));
        Draw.fill(g, x, y + drop + CHIP_H - 1, x + CHIP_W, y + drop + CHIP_H, Ink.a(a, Ink.dark(rgb, 0.35f)));
    }

    /** The five stay in their places; whoever falls is crossed out. */
    private void faces(GuiGraphics g, int right, int y, float alpha) {
        int x = right - finalists.size() * 21 + 3;
        for (CrownState.Player was : finalists) {
            CrownState.Player p = CrownState.player(was.id());
            CrownState.Team team = was.teamInfo();
            Heads.framed(g, was.id(), was.name(), x, y, 16, team == null ? Ink.ROYAL : team.rgb(),
                    p == null || p.status() != CrownState.Status.ALIVE, alpha);
            x += 21;
        }
    }
}
