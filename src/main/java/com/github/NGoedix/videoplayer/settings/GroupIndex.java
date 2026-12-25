package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.NameTag;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * The groups of settings down the left edge of the screen. One gold plate, stuck to that edge, glides to the chosen
 * group; on narrow screens only the icons are left.
 */
final class GroupIndex extends CrownWidget {

    private final List<CrownConfig.Group> groups;
    private final int rowH;
    private final boolean words;
    private final IntConsumer changed;
    private final Motion.Glide plate;
    private final Motion.Glide plateShown;
    private final Motion.Glide[] over;
    private int index;

    GroupIndex(int y, int w, int rowH, boolean words, List<CrownConfig.Group> groups, int index, IntConsumer changed) {
        super(0, y, w, rowH * groups.size(), "Groups");
        this.groups = groups;
        this.rowH = rowH;
        this.words = words;
        this.index = index;
        this.changed = changed;
        plate = new Motion.Glide(340f, Math.max(0, index));
        plateShown = new Motion.Glide(260f, index < 0 ? 0f : 1f);
        over = new Motion.Glide[groups.size()];
        for (int i = 0; i < over.length; i++) over[i] = new Motion.Glide(180f, 0f);
    }

    /** @param i -1 while the search shows every group at once */
    void set(int i) {
        index = i;
    }

    /** False when there is only room for the pictures. */
    boolean words() {
        return words;
    }

    private int at(double mouseY) {
        int i = (int) Math.floor((mouseY - getY()) / rowH);
        return i >= 0 && i < groups.size() ? i : -1;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int hovered = isHovered() ? at(mouseY) : -1;
        float p = plate.to(index < 0 ? plate.target() : index), shown = plateShown.to(index < 0 ? 0f : 1f);
        g.pose().pushMatrix();
        g.pose().translate(Motion.reduced() ? 0f : (shown - 1f) * 12f, getY() + p * rowH);
        Kit.plate(g, -6, 0, width + 6, rowH, alphaIn * shown, Kit.TR | Kit.BR, -1f);
        g.pose().popMatrix();
        for (int i = 0; i < groups.size(); i++) row(g, i, hovered == i, p, shown);
        if (isFocused() && index >= 0 && Minecraft.getInstance().getLastInputType().isKeyboard())
            g.fill(width + 3, getY() + index * rowH + 4, width + 5, getY() + (index + 1) * rowH - 4, Ink.a(alphaIn, Ink.WHITE));
        handleCursor(g);
        if (!words && hovered >= 0 && hovered != index) NameTag.beside(g, groups.get(hovered).title, width + 4, getY() + hovered * rowH + rowH / 2, alphaIn);
    }

    private void row(GuiGraphics g, int i, boolean hovered, float plateAt, float plateShown) {
        CrownConfig.Group group = groups.get(i);
        int y = getY() + i * rowH;
        float h = over[i].to(hovered && i != index ? 1f : 0f);
        if (h > 0.01f) Draw.rectH(g, 0, y + 1, width, rowH - 2, Ink.a(alphaIn * h * 0.35f, Ink.BRIGHT), Ink.a(0f, Ink.BRIGHT));
        boolean gold = plateShown > 0.5f && Math.abs(plateAt - i) < 0.5f;
        float nudge = Motion.reduced() ? 0f : h * 2f;
        g.pose().pushMatrix();
        g.pose().translate(nudge, 0f);
        Icon.sized(g, group.icon, words ? 9 : (width - 16) / 2f, y + (rowH - 16) / 2f, 16, alphaIn);
        if (words) {
            int ty = y + (rowH - 8) / 2;
            if (gold) Kit.plateText(g, Type.title(group.title), 30, ty, alphaIn, Type.LEFT);
            else Type.on(g, Type.title(group.title), 30, ty, Ink.a(alphaIn, Ink.CREAM), Ink.DEEP, Type.LEFT);
        }
        g.pose().popMatrix();
    }

    private void choose(int i) {
        if (i < 0 || i >= groups.size() || i == index) return;
        index = i;
        changed.accept(i);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        choose(at(event.y()));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isUp()) choose(Math.max(0, index - 1));
        else if (event.isDown()) choose(Math.min(groups.size() - 1, index + 1));
        else return false;
        return true;
    }
}
