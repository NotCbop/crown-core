package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A gold rush: the crew stands next to its cart, each on the pile of gold they have mined so far. */
final class RailroadRushMine {

    /** Even a slow start should look like little: the tallest pile only fills the room from here on. */
    private static final int FULL_PILE = 24;
    private static final int BRICK_W = 6, BRICK_H = 3, BRICKS = 4;
    private static final int PILE_W = BRICK_W * BRICKS;
    private static final int HEAD = 16;
    private static final int CART = 32;

    private final Map<UUID, Motion.Glide> mined = new HashMap<>();
    private final Motion.Glide scale = new Motion.Glide(900f, FULL_PILE);

    void clear() {
        mined.clear();
        scale.snap(FULL_PILE);
    }

    /** The crew in roster order (at most four fit) with the cart on the left, all standing on one rail. */
    void draw(GuiGraphics g, CrownState.Team team, List<CrownState.Player> crew, GameData data, int x, int y, int w, int h,
              float alpha) {
        int ground = y + h - 7;
        rail(g, x, ground, w, alpha);
        Games.of("rrr").drawIcon(g, x + 2, ground - CART + 3, CART, alpha);

        int shown = Math.min(4, crew.size());
        if (shown == 0) return;
        int most = FULL_PILE;
        for (int i = 0; i < shown; i++) most = Math.max(most, data.player(crew.get(i).id()).i("m", 0));
        float full = scale.to(most);
        int left = x + CART + 6, pitch = Math.min(34, (w - CART - 8) / shown);
        int room = ground - y - HEAD - 11;
        for (int i = 0; i < shown; i++) {
            CrownState.Player p = crew.get(i);
            float amount = mined.computeIfAbsent(p.id(), k -> new Motion.Glide(600f, 0f)).to(data.player(p.id()).i("m", 0));
            int px = left + i * pitch + (pitch - PILE_W) / 2;
            miner(g, team, p, px, ground, amount, Math.round(amount / full * room), alpha);
        }
    }

    private static void miner(GuiGraphics g, CrownState.Team team, CrownState.Player p, int x, int ground, float amount,
                              int pile, float alpha) {
        pile(g, x, ground, pile, alpha);
        boolean away = p.status() == CrownState.Status.OFFLINE;
        int head = ground - pile - HEAD - 1;
        Heads.framed(g, p.id(), p.name(), x + (PILE_W - HEAD) / 2, head, HEAD, p.isMe() ? Ink.GOLD : team.rgb(), away, alpha);
        Type.on(g, Type.title(Type.number(Math.round(amount))), x + PILE_W / 2f, head - 10,
                Ink.a(alpha, p.isMe() ? Ink.GOLD : Ink.CREAM), RailroadRushHud.EARTH, Type.CENTER);
    }

    /** Gold bars laid like bricks from the ground up; the top course rises out of the one below. */
    private static void pile(GuiGraphics g, int x, int ground, int height, float alpha) {
        if (height <= 0) return;
        Draw.clip(g, x - 1, ground - height, PILE_W + 2, height);
        int line = Ink.a(alpha, Ink.GOLD_DEEP), body = Ink.a(alpha, Ink.GOLD_WARM), lit = Ink.a(alpha, Ink.GOLD_LIGHT);
        int courses = (height + BRICK_H - 1) / BRICK_H;
        for (int c = 0; c < courses; c++) {
            int y = ground - (c + 1) * BRICK_H;
            g.fill(x, y, x + PILE_W, y + BRICK_H, line);
            int shift = c % 2 == 0 ? 0 : BRICK_W / 2;
            for (int bx = -shift; bx < PILE_W; bx += BRICK_W) {
                int l = Math.max(0, bx), r = Math.min(PILE_W, bx + BRICK_W - 1);
                if (r <= l) continue;
                g.fill(x + l, y, x + r, y + 1, lit);
                g.fill(x + l, y + 1, x + r, y + BRICK_H - 1, body);
            }
        }
        Draw.unclip(g);
    }

    private static void rail(GuiGraphics g, int x, int y, int w, float alpha) {
        int sleeper = Ink.a(alpha, Ink.dark(Ink.GOLD_DEEP, 0.25f));
        for (int sx = 1; sx + 4 <= w; sx += 7) g.fill(x + sx, y + 2, x + sx + 4, y + 5, sleeper);
        g.fill(x, y, x + w, y + 1, Ink.a(alpha, 0xD8DCE6));
        g.fill(x, y + 1, x + w, y + 2, Ink.a(alpha, 0x7C8494));
    }
}
