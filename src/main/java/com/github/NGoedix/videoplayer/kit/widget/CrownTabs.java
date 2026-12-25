package com.github.NGoedix.videoplayer.kit.widget;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Tabs that hang like flags from the edge above them; the chosen one is gold and hangs lower. Height 24. */
public class CrownTabs extends CrownWidget {

    /** @param icon a name from {@code kit.Icon} or null */
    public record Tab(String label, String icon) {}

    private static final int GAP = 3;
    private final List<Tab> tabs;
    private final List<Motion.Glide> drop = new ArrayList<>();
    private final IntConsumer changed;
    private int index;

    public CrownTabs(int x, int y, List<Tab> tabs, int index, IntConsumer changed) {
        super(x, y, width(tabs), 24, "Tabs");
        this.tabs = List.copyOf(tabs);
        this.index = index;
        this.changed = changed;
        for (int i = 0; i < tabs.size(); i++) drop.add(new Motion.Glide(320f, i == index ? 1f : 0f));
    }

    private static int width(Tab t) {
        return Type.width(Type.title(t.label())) + 16 + (t.icon() == null ? 0 : 13);
    }

    public static int width(List<Tab> tabs) {
        int w = -GAP;
        for (Tab t : tabs) w += width(t) + GAP;
        return Math.max(0, w);
    }

    public int index() {
        return index;
    }

    public void set(int i) {
        index = i;
    }

    private int at(double mouseX) {
        double x = getX();
        for (int i = 0; i < tabs.size(); i++) {
            int w = width(tabs.get(i));
            if (mouseX >= x && mouseX < x + w) return i;
            x += w + GAP;
        }
        return -1;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = getX(), over = isHovered() ? at(mouseX) : -1;
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            int w = width(t);
            float d = drop.get(i).to(i == index ? 1f : over == i ? 0.45f : 0f);
            g.pose().pushMatrix();
            g.pose().translate(x, getY() - 6 + (Motion.reduced() ? (i == index ? 6f : 0f) : d * 6f));
            int tx = 8 + (t.icon() == null ? 0 : 13);
            if (i == index) {
                Kit.plate(g, 0, 0, w, 22, alphaIn, Kit.BOTTOM, -1f);
                Kit.plateText(g, Type.title(t.label()), tx, 9, alphaIn, Type.LEFT);
            } else {
                Kit.panel(g, 0, 0, w, 22, Ink.mix(Ink.DEEP, Ink.ROYAL, d), alphaIn, 4, Kit.BOTTOM, false);
                Type.on(g, Type.title(t.label()), tx, 9, Ink.a(alphaIn, Ink.CREAM), Ink.DEEP, Type.LEFT);
            }
            if (t.icon() != null) Icon.draw(g, t.icon(), 6, 8, alphaIn);
            g.pose().popMatrix();
            x += w + GAP;
        }
        focusBrackets(g);
        handleCursor(g);
    }

    @Override
    protected String spokenValue() {
        return index >= 0 && index < tabs.size() ? tabs.get(index).label() : null;
    }

    private void choose(int i) {
        if (i < 0 || i == index) return;
        index = i;
        changed.accept(i);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        choose(at(event.x()));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isLeft()) choose(Math.max(0, index - 1));
        else if (event.isRight()) choose(Math.min(tabs.size() - 1, index + 1));
        else return false;
        return true;
    }
}
