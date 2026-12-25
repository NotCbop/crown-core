package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.Motion;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/** Nine places for stickers, three by three, with their names printed under them. */
final class StickerPage extends Page {

    private static final int LEFT = 12, TOP = 20, CELL_W = 60, CELL_H = 60, ART_W = 46, ART_H = 42;

    private final String title;
    private final int paper;
    private final List<Sticker> stickers;
    private final Motion.Glide[] over;

    StickerPage(Album album, String title, int paper, List<Sticker> stickers) {
        super(album);
        this.title = title;
        this.paper = paper;
        this.stickers = stickers;
        over = new Motion.Glide[stickers.size()];
        for (int i = 0; i < over.length; i++) over[i] = new Motion.Glide(160f, 0f);
    }

    @Override
    String title() {
        return title;
    }

    @Override
    int paper() {
        return paper;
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
        for (int i = 0; i < stickers.size(); i++) {
            Sticker s = stickers.get(i);
            float lit = over[i].to(i == hit ? 1f : 0f);
            int x = LEFT + i % 3 * CELL_W, y = TOP + i / 3 * CELL_H, ax = x + (CELL_W - ART_W) / 2;
            float on = album.on(s, now);
            if (on < 1f || !album.has(s)) StickerArt.outline(g, s, ax, y, ART_W, ART_H, paper, lit);
            StickerArt.stuck(g, s, ax, y, ART_W, ART_H, on, lit);
            int ink = album.has(s) ? Ink.CREAM : Ink.mix(Ink.quietOn(paper), Ink.CREAM, lit * 0.6f);
            Type.on(g, Type.fit(s.name(), Type.TITLE, CELL_W - 2), x + CELL_W / 2f, y + ART_H + 4, Ink.solid(ink), paper, Type.CENTER);
        }
        if (stickers.size() <= 6) closedRow(g);
    }

    /** Someone else's deeds live on their computer: say so instead of leaving a hole. */
    private void closedRow(GuiGraphics g) {
        int y = TOP + 2 * CELL_H + 8;
        Kit.well(g, 16, y, W - 32, 40, paper, 1f);
        Type.paragraph(g, Type.body("Team wipes, clutches and flawless rounds only show in their own copy of this album."),
                24, y + 7, W - 48, Ink.solid(Ink.quietOn(paper)), Ink.shadowOn(paper), 0);
    }

    private int at(float mx, float my) {
        if (!in(mx, my, LEFT, TOP, 3 * CELL_W, 3 * CELL_H)) return -1;
        int i = (int) ((my - TOP) / CELL_H) * 3 + (int) ((mx - LEFT) / CELL_W);
        return i < stickers.size() ? i : -1;
    }

    @Override
    Tip tip(float mx, float my) {
        int i = at(mx, my);
        return i < 0 ? null : tip(album, stickers.get(i), new Tip.Spot(LEFT + i % 3 * CELL_W, TOP + i / 3 * CELL_H, CELL_W, CELL_H, false));
    }

    static Tip tip(Album album, Sticker s, Tip.Spot spot) {
        Sticker.Progress p = s.progress().apply(album.career);
        if (!p.done()) return new Tip(s.name(), s.rule(), p.have(), p.need() > 1 ? p.need() : 0, spot);
        return Tip.of(s.name(), s.rule() + (p.note().isEmpty() ? "" : ".\n" + p.note()), spot);
    }
}
