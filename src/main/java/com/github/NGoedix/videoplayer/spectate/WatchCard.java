package com.github.NGoedix.videoplayer.spectate;

import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Set;
import java.util.UUID;

/** One watched player: face, name, hearts and what they have done in this game. */
final class WatchCard {

    static final int WIDTH = 164, HEIGHT = 30;
    private static final int TEXT_X = 36;
    private static final int RIGHT = WIDTH - 9;
    private static final Set<String> FIGHTS = Set.of("skb", "sg", "bb", "md", "rsr", "pkt", "db");

    final UUID id;
    final int rgb;
    private final Motion.Glide coins = new Motion.Glide(700f);
    private CrownState.Player player;
    private CrownState.Vital health;
    private Component name = Component.empty();
    private int statWidth = -1;

    WatchCard(CrownState.Player player) {
        this.id = player.id();
        this.rgb = Teams.look(player.team()).rgb();
        this.player = player;
    }

    void update(CrownState.Player now, CrownState.Vital hearts) {
        int room = statWidth();
        if (now != player || room != statWidth) name = Type.fit(now.shownName(), Type.TITLE, RIGHT - room - 6 - TEXT_X);
        statWidth = room;
        player = now;
        health = hearts;
    }

    boolean out() {
        return player.status() != CrownState.Status.ALIVE;
    }

    void draw(GuiGraphics g, int surface, float alpha) {
        int ink = Ink.a(alpha, Ink.textOn(surface));
        Heads.framed(g, id, player.name(), 5, -3, 24, rgb, out(), alpha);
        Type.on(g, name, TEXT_X, 6, ink, surface, Type.LEFT);
        if (out() || health == null || health.max() <= 0) {
            Type.on(g, Type.title(underName()), TEXT_X, 17, Ink.a(alpha, quiet(surface)), surface, Type.LEFT);
        } else {
            hearts(g, TEXT_X, 17, surface, alpha);
        }
        stats(g, surface, ink, alpha);
    }

    private String underName() {
        return switch (player.status()) {
            case ALIVE -> Teams.look(player.team()).name();
            case DONE -> "Finished";
            case OFFLINE -> "Left the server";
            default -> "Out";
        };
    }

    /** On yellow a pale tint would not read. */
    private static int quiet(int surface) {
        return Ink.luma(surface) > 0.74f ? Ink.mix(Ink.GOLD_OUTLINE, surface, 0.25f) : Ink.quietOn(surface);
    }

    /** Ten hearts as everybody knows them; golden ones on top would not fit, so then it is a heart and a number each. */
    private void hearts(GuiGraphics g, int x, int y, int surface, float alpha) {
        int hp = Math.round(health.health()), extra = Math.round(health.absorption());
        if (health.max() > 20f || extra > 0) {
            x = heartNumber(g, "heart", hp, x, y, surface, alpha);
        } else {
            // Red hearts would be lost on a red or pink card.
            int dark = Ink.a(alpha, Ink.dark(surface, 0.62f));
            Kit.cut(g, x - 2, y - 2, Math.round(health.max() / 2f) * 8 + 5, 11, 1, Kit.ALL, dark, dark);
            for (int i = 0; i < Math.round(health.max() / 2f); i++) {
                Icon.draw(g, "heart_empty", x + i * 8, y - 1, alpha);
                if (hp > i * 2) Icon.draw(g, hp > i * 2 + 1 ? "heart" : "heart_half", x + i * 8, y - 1, alpha);
            }
        }
        if (extra > 0) heartNumber(g, "heart_gold", extra, x, y, surface, alpha);
    }

    private static int heartNumber(GuiGraphics g, String icon, int halves, int x, int y, int surface, float alpha) {
        Component text = Type.title(halves % 2 == 0 ? String.valueOf(halves / 2) : halves / 2 + ".5");
        Icon.draw(g, "heart_empty", x, y - 1, alpha);
        Icon.draw(g, icon, x, y - 1, alpha);
        Type.on(g, text, x + 11, y, Ink.a(alpha, Ink.textOn(surface)), surface, Type.LEFT);
        return x + 11 + Type.width(text) + 6;
    }

    private void stats(GuiGraphics g, int surface, int ink, float alpha) {
        int y = 6;
        if (fights()) {
            stat(g, CrownState.event().game().equals("pkt") ? "hunter" : "kills", String.valueOf(player.kills()), y, surface, ink, alpha);
            y += 11;
        }
        if (!CrownState.hideScores()) stat(g, "coin", Type.number(Math.round(coins.to(player.game()))), y, surface, ink, alpha);
    }

    private static void stat(GuiGraphics g, String icon, String value, int y, int surface, int ink, float alpha) {
        Type.on(g, Type.title(value), RIGHT, y, ink, surface, Type.RIGHT);
        Icon.draw(g, icon, RIGHT - statWidth(value), y - 1, alpha);
    }

    private static int statWidth(String value) {
        return Type.width(Type.title(value)) + 12;
    }

    private static boolean fights() {
        return FIGHTS.contains(CrownState.event().game());
    }

    /** Room the name has to leave on its line. */
    private int statWidth() {
        return fights() ? statWidth(String.valueOf(player.kills())) : CrownState.hideScores() ? 0 : statWidth(Type.number(player.game()));
    }
}
