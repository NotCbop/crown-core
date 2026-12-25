package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.web.PlayerProfile.GameAverage;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** The game they are best at, large, over a sticker for each game of the event. */
final class GamesPage extends Page {

    private static final int PAPER = 0x4A2C86;
    private static final int LEFT = 12, TOP = 128, CELL_W = 30, CELL_H = 37, ART = 25;

    private final List<Sticker> stickers = List.copyOf(Sticker.GAMES.values());
    private final List<String> games = List.copyOf(Sticker.GAMES.keySet());
    private final Motion.Glide number = new Motion.Glide(420f, 0f);
    private String picked = "";

    GamesPage(Album album) {
        super(album);
    }

    @Override
    String title() {
        return "Games";
    }

    @Override
    int paper() {
        return PAPER;
    }

    @Override
    void arrived(long now) {
        album.stick(stickers, now);
    }

    @Override
    boolean news() {
        return album.waiting(stickers);
    }

    @Override
    void paint(GuiGraphics g, float mx, float my, long now) {
        heading(g, album.count(stickers) + " of " + stickers.size());
        int hit = at(mx, my);
        if (hit >= 0) picked = games.get(hit);
        GameAverage best = album.career.profile.bestGame();
        String show = !picked.isEmpty() ? picked : best == null ? games.getFirst() : best.game();
        feature(g, show, best != null && best.game().equals(show));
        for (int i = 0; i < stickers.size(); i++) place(g, i, i == hit || games.get(i).equals(show), now);
    }

    private void feature(GuiGraphics g, String id, boolean favourite) {
        GameAverage a = album.career.game(id);
        Games.of(id).drawLogo(g, 8, 18, 124, 76, 1f);
        float value = number.to(a == null ? 0f : (float) a.average());
        int quiet = Ink.solid(Ink.quietOn(PAPER));
        if (a != null) {
            Type.gold(g, Type.number(Math.round(value)), W - 14, 38, 3, 1f, Type.RIGHT);
            Type.on(g, Type.title("coins a game"), W - 14, 67, quiet, PAPER, Type.RIGHT);
        }
        Type.on(g, Type.body(standing(a, favourite)), LEFT, 99, Ink.solid(Ink.CREAM), PAPER, Type.LEFT);
        GameAverage mine = album.you == null ? null : album.you.game(id);
        String second = mine != null ? "You average " + Type.number(Math.round(mine.average()))
                : a == null ? "" : "Best result " + Type.number(a.best()) + ", played " + (a.played() == 1 ? "once" : a.played() == 2 ? "twice" : a.played() + " times");
        Type.on(g, Type.body(second), LEFT, 111, mine != null ? Ink.solid(Ink.GOLD) : quiet, PAPER, Type.LEFT);
    }

    private String standing(GameAverage a, boolean favourite) {
        if (a == null) return "Not played yet";
        int more = (int) Math.round((a.strength() - 1) * 100);
        String against = more > 0 ? more + "% above average" : more < 0 ? -more + "% below average" : "exactly average";
        if (!favourite) return Character.toUpperCase(against.charAt(0)) + against.substring(1);
        return (album.own ? "Your best game, " : "Their best game, ") + against;
    }

    private void place(GuiGraphics g, int i, boolean lit, long now) {
        Sticker s = stickers.get(i);
        int x = LEFT + i % 6 * CELL_W, y = TOP + i / 6 * CELL_H, ax = x + (CELL_W - ART) / 2;
        float on = album.on(s, now);
        if (on < 1f) StickerArt.outline(g, s, ax, y, ART, ART, PAPER, lit ? 1f : 0f);
        StickerArt.stuck(g, s, ax, y, ART, ART, on, lit ? 1f : 0f);
        GameAverage a = album.career.game(games.get(i));
        if (a != null) Type.on(g, Type.title(Type.number(Math.round(a.average()))), x + CELL_W / 2f, y + ART + 1,
                Ink.solid(lit ? Ink.GOLD : Ink.CREAM), PAPER, Type.CENTER);
    }

    private int at(float mx, float my) {
        if (!in(mx, my, LEFT, TOP, 6 * CELL_W, 2 * CELL_H)) return -1;
        return (int) ((my - TOP) / CELL_H) * 6 + (int) ((mx - LEFT) / CELL_W);
    }

    @Override
    Tip tip(float mx, float my) {
        int i = at(mx, my);
        return i < 0 ? null : StickerPage.tip(album, stickers.get(i), new Tip.Spot(LEFT + i % 6 * CELL_W, TOP + i / 6 * CELL_H, CELL_W, ART, true));
    }
}
