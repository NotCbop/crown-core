package com.github.NGoedix.videoplayer.spectate;

import com.github.NGoedix.videoplayer.client.CrownKeys;
import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudLayout;
import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.UUID;

/**
 * The row of everyone still in, with the player whose eyes you are using on a card in the middle. A key moves the row
 * one step: the next face slides into the card and the old one out of it. The keys sit where the row goes to.
 */
final class SpectatorBar extends HudPiece {

    private static final int HEIGHT = 52;
    private static final int BAR_Y = 8, BAR_H = 22;
    private static final int CARD_Y = 4;
    /** One face in the row, with its frame and the gap to the next. */
    private static final int STEP = 20;
    private static final int MOVE_MS = 460;

    private final KeyCap next = new KeyCap(CrownKeys.SPECTATE_NEXT);
    private final KeyCap previous = new KeyCap(CrownKeys.SPECTATE_PREVIOUS);
    private final KeyCap free = new KeyCap(CrownKeys.SPECTATE_FREE);
    private final Motion.Glide width = new Motion.Glide(420f);
    private final Motion.Glide open = new Motion.Glide(320f);
    private final Motion.Glide aside = new Motion.Glide(420f);
    private final Motion.Glide lift = new Motion.Glide(420f);
    private final Motion.Glide gone = new Motion.Glide(300f);

    /** What was last shown, so that the bar can leave in peace after the round reset cleared everything. */
    private List<CrownState.Player> row = List.of();
    private WatchCard card;
    private WatchCard old;
    private int index;
    private int direction = 1;
    private long movedAt;
    private String hint = "";

    SpectatorBar() {
        super("spectator", "Spectator bar");
    }

    @Override
    public float defaultX() {
        return 0.5f;
    }

    @Override
    public float defaultY() {
        return 1f;
    }

    /** Clear of the hotbar, the hearts and the server's action bar line. */
    @Override
    public int bottomMargin() {
        return 74;
    }

    @Override
    public int height() {
        return HEIGHT;
    }

    @Override
    public boolean wanted() {
        return CrownConfig.spectatorBar.get() && Spectate.allowed() && !Spectate.row().isEmpty()
                && !CrownState.event().game().equals("sot") && (Spectate.watching() != null || next.bound());
    }

    /** Whole pixels, and the same parity as the window so that a centred bar sits on the pixel grid. */
    @Override
    public int width() {
        int w = Math.round(width.to(card != null ? cardWidth() : hintWidth()));
        return w + ((Minecraft.getInstance().getWindow().getGuiScaledWidth() - w) & 1);
    }

    // ---- what is on it ----

    private void update(long now) {
        if (!wanted()) return;
        row = Spectate.row();
        UUID id = Spectate.watching();
        CrownState.Player player = CrownState.player(id);
        if (player == null) {
            card = null;
            hint = hintFor(row.get(0));
            return;
        }
        int at = row.indexOf(player);
        if (card == null) {
            old = null;
            movedAt = now - MOVE_MS;
            card = new WatchCard(player);
        } else if (!card.id.equals(id)) {
            old = card;
            card = new WatchCard(player);
            int by = at - index, size = row.size();
            if (Math.abs(by) > size / 2f) by -= Integer.signum(by) * size;
            direction = by < 0 ? -1 : 1;
            movedAt = now;
        }
        index = Math.max(0, at);
        card.update(player, Spectate.health(id));
    }

    private static String hintFor(CrownState.Player first) {
        CrownState.Team mine = CrownState.myTeam();
        return mine != null && mine.id().equals(first.team()) ? "to watch a teammate" : "to watch a player";
    }

    /** Faces on each side of the card: fewer in a small window, and never the same player twice. */
    private int side() {
        int gui = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return Math.min(gui >= 720 ? 3 : gui >= 540 ? 2 : 1, row.size() / 2);
    }

    private int capWidth() {
        return Math.max(previous.width(), next.width());
    }

    /** From the end of the bar to the key. */
    private int inset() {
        return side() > 1 ? 6 : 4;
    }

    private int cardWidth() {
        int side = side();
        return WatchCard.WIDTH + (side == 0 ? 0 : 2 * (side * STEP + 4 + capWidth() + inset()));
    }

    private int hintWidth() {
        return 34 + Type.width(Type.title("Press")) + 5 + next.width() + 6 + Type.width(Type.title(hint)) + 12;
    }

    /**
     * How far to step aside for a game panel that reaches into the middle of a small window, and how far to rise above
     * it when there are panels on both sides.
     */
    private Room room(int guiW, int guiH) {
        HudLayout.Place mine = HudLayout.of(this);
        // Somebody who places the bar by hand gets it exactly there.
        if (Hud.editing || mine.x != defaultX() || mine.y != defaultY()) return Room.NONE;
        float left = Hud.left(this, guiW), right = left + width() * Hud.scale(this);
        float top = Hud.top(this, guiH), bottom = top + HEIGHT * Hud.scale(this);
        float fromLeft = 0f, fromRight = 0f, above = top;
        for (HudPiece other : Hud.pieces()) {
            float at = HudLayout.of(other).x;
            // Only what stands at a side can be cleared by stepping aside.
            if (other == this || at > 0.34f && at < 0.66f || !HudLayout.of(other).on || !other.wanted()) continue;
            float x = Hud.left(other, guiW), y = Hud.top(other, guiH), s = Hud.scale(other);
            float x1 = x + other.width() * s, y1 = y + other.height() * s;
            if (y >= bottom || y1 <= top || x >= right || x1 <= left) continue;
            if (at > 0.5f) {
                fromRight = Math.min(fromRight, x - 4f - right);
                above = Math.min(above, y);
            } else {
                fromLeft = Math.max(fromLeft, x1 + 4f - left);
            }
        }
        if (fromRight == 0f || fromLeft == 0f && left + fromRight >= 1f) return new Room(fromLeft + fromRight, 0f);
        return new Room(fromLeft, Math.max(4f - top, above - 4f - bottom));
    }

    private record Room(float aside, float up) {
        static final Room NONE = new Room(0f, 0f);
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics g, float alpha, long now) {
        update(now);
        int w = width();
        float shown = open.to(card != null ? 1f : 0f);
        Room room = room(g.guiWidth(), g.guiHeight());
        g.pose().translate(Math.round(aside.to(room.aside())) / Hud.scale(this), Math.round(lift.to(room.up())) / Hud.scale(this));
        Kit.panel(g, 0, BAR_Y, w, BAR_H, Ink.NIGHT, alpha, 3, Kit.DIAGONAL, false);
        if (shown < 0.98f && card == null) hint(g, w, alpha * (1f - shown));
        if (card != null) watching(g, w, alpha * shown, now);
    }

    @Override
    public void renderPreview(GuiGraphics g, float alpha, long now) {
        if (wanted()) {
            render(g, alpha, now);
            return;
        }
        hint = "to watch a teammate";
        int w = width();
        Kit.panel(g, 0, BAR_Y, w, BAR_H, Ink.NIGHT, alpha, 3, Kit.DIAGONAL, false);
        hint(g, w, alpha);
    }

    /** Nobody is being watched: which key starts it, next to the face it would bring up. */
    private void hint(GuiGraphics g, int w, float alpha) {
        CrownState.Player first = row.isEmpty() ? CrownState.me() : row.get(0);
        if (first != null) Heads.framed(g, first.id(), first.name(), 5, BAR_Y - 4, 24, Teams.look(first.team()).rgb(), false, alpha);
        Component press = Type.title("Press");
        int x = 36, y = BAR_Y + 7, ink = Ink.a(alpha, Ink.CREAM);
        Type.on(g, press, x, y, ink, Ink.NIGHT, Type.LEFT);
        x += Type.width(press) + 5;
        next.draw(g, x, BAR_Y + 4, alpha);
        Type.on(g, Type.title(hint), x + next.width() + 6, y, ink, Ink.NIGHT, Type.LEFT);
    }

    private void watching(GuiGraphics g, int w, float alpha, long now) {
        float p = Motion.out(Motion.progress(now, movedAt, 0, MOVE_MS));
        int left = (w - WatchCard.WIDTH) / 2, right = left + WatchCard.WIDTH;
        int side = side();
        if (side > 0) {
            // Faces come and go beside the keys, never on top of them.
            int keys = inset() + capWidth() + 2;
            Draw.clip(g, keys, 0, w - 2 * keys, HEIGHT);
            faces(g, left, right, side, p, alpha);
            Draw.unclip(g);
            if (previous.bound()) previous.draw(g, inset(), BAR_Y + 4, alpha);
            if (next.bound()) next.draw(g, w - inset() - next.width(), BAR_Y + 4, alpha);
        }
        if (free.bound()) freeTab(g, w, alpha);
        card(g, left, p, alpha);
    }

    /** Everybody's place is counted from the card, so moving the row is one number. */
    private void faces(GuiGraphics g, int left, int right, int side, float p, float alpha) {
        int size = row.size();
        float shift = Motion.reduced() ? 0f : direction * (1f - p);
        int before = Math.min(side, (size - 1) / 2), after = Math.min(side, size / 2);
        for (int i = -before - 1; i <= after + 1; i++) {
            float at = i + shift, far = Math.abs(at);
            float limit = at < 0 ? before : after;
            if (i == 0 || far < 0.05f || far >= limit + 1f) continue;
            float a = Math.min(1f, far) * (far > limit ? limit + 1f - far : 1f);
            CrownState.Player q = row.get(Math.floorMod(index + i, size));
            float x = at < 0 ? left - 2 - 18 - (far - 1f) * STEP : right + 2 + (far - 1f) * STEP;
            g.pose().pushMatrix();
            g.pose().translate(x, 0f);
            face(g, q, alpha * a);
            g.pose().popMatrix();
        }
    }

    /** Framed in the full team colour: at this size it is the quickest way to tell friend from enemy. */
    private static void face(GuiGraphics g, CrownState.Player q, float alpha) {
        int team = Ink.a(alpha, Teams.look(q.team()).rgb());
        Kit.cut(g, 0, BAR_Y + 2, 18, 18, 1, Kit.ALL, team, team);
        Heads.draw(g, q.id(), q.name(), 1, BAR_Y + 3, 16, Ink.a(alpha, Spectate.standing(q.id()) ? Ink.WHITE : 0x4A5470));
    }

    /** The way out hangs from the card. */
    private void freeTab(GuiGraphics g, int w, float alpha) {
        Component text = Type.title("Fly around");
        int tab = Type.width(text) + free.width() + 21, x = (w - tab) / 2, y = CARD_Y + WatchCard.HEIGHT - 2;
        int fill = Ink.a(alpha, Ink.NIGHT), line = Ink.a(alpha, Ink.dark(Ink.NIGHT, 0.7f));
        Kit.cut(g, x, y, tab, HEIGHT - y, 4, Kit.BOTTOM, line, line);
        Kit.cut(g, x + 1, y, tab - 2, HEIGHT - y - 1, 3, Kit.BOTTOM, fill, fill);
        free.draw(g, x + 7, y + 4, alpha);
        Type.on(g, text, x + 7 + free.width() + 5, y + 7, Ink.a(alpha, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
    }

    private void card(GuiGraphics g, int x, float p, float alpha) {
        boolean moving = old != null && p < 0.995f;
        float dim = gone.to(card.out() ? 1f : 0f);
        int rgb = moving ? Ink.mix(old.rgb, card.rgb, p) : card.rgb;
        rgb = Ink.dark(rgb, 0.42f * dim);
        g.pose().pushMatrix();
        g.pose().translate(x, CARD_Y);
        Kit.panel(g, 0, 0, WatchCard.WIDTH, WatchCard.HEIGHT, rgb, alpha);
        // The faces look over the top edge, so only the sides are clipped.
        Draw.clip(g, 1, -CARD_Y, WatchCard.WIDTH - 2, WatchCard.HEIGHT + CARD_Y);
        float way = Motion.reduced() ? 0f : direction * WatchCard.WIDTH;
        if (moving) page(g, old, -way * p, rgb, alpha * (1f - p));
        page(g, card, moving ? way * (1f - p) : 0f, rgb, moving && Motion.reduced() ? alpha * p : alpha);
        Draw.unclip(g);
        g.pose().popMatrix();
    }

    private static void page(GuiGraphics g, WatchCard card, float x, int surface, float alpha) {
        g.pose().pushMatrix();
        g.pose().translate(x, 0f);
        card.draw(g, surface, alpha);
        g.pose().popMatrix();
    }
}
