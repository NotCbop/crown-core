package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** One best on a little plate that stands on a shelf: the number, and a few words under it. */
final class Plaque {

    static final int TALL = 32, SMALL = 24;

    final Track track;
    final int width;
    final int height;
    private final Component number;
    private final Component caption;

    /** The game's colour, deep enough for white lettering. */
    static int enamel(Games.Game game) {
        return Ink.dark(game.rgb(), 0.46f);
    }

    /** @param tall the game's main number: twice as big as the rest */
    Plaque(Track track, boolean tall, int maxCaption) {
        this.track = track;
        height = tall ? TALL : SMALL;
        number = Type.title(PersonalBests.covered(track) ? "Hidden" : track.kind.words(track.best().value()));
        caption = Type.fit(Wording.caption(track), net.minecraft.network.chat.FontDescription.DEFAULT, maxCaption);
        width = Math.max(Type.width(number) * (tall ? 2 : 1), Type.width(caption)) + 14;
    }

    /**
     * @param floor the shelf's top edge; the plate stands on it
     * @param rgb   the enamel of a plate that is not gold
     */
    void draw(GuiGraphics g, int x, int floor, int rgb, boolean gold, boolean fresh, float alpha, float glint) {
        int y = floor - height, mid = x + width / 2;
        int scale = height == TALL ? 2 : 1, captionY = height - 11;
        if (gold) {
            Kit.plate(g, x, y, width, height, alpha, Kit.TOP, glint);
            Type.draw(g, number, mid + 1 - Type.width(number) * scale / 2, y + 4, scale, Ink.a(alpha, Ink.GOLD_OUTLINE), Ink.GOLD_LIGHT, Type.LEFT);
            Type.draw(g, caption, mid + 1 - Type.width(caption) / 2, y + captionY, 1f, Ink.a(alpha, 0x7A3208), -1, Type.LEFT);
        } else {
            Kit.panel(g, x, y, width, height, rgb, alpha, 3, Kit.TOP, false);
            Type.draw(g, number, mid + 1 - Type.width(number) * scale / 2, y + 4, scale, Ink.a(alpha, Ink.CREAM), Ink.shadowOn(rgb), Type.LEFT);
            Type.on(g, caption, mid + 1 - Type.width(caption) / 2, y + captionY, Ink.a(alpha, Ink.quietOn(rgb)), rgb, Type.LEFT);
        }
        if (fresh) Icon.large(g, "star", x + width - 10, y - 7, alpha);
    }
}
