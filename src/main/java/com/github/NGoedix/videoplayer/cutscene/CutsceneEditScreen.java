package com.github.NGoedix.videoplayer.cutscene;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The cutscene timeline, in the manner of Flashback / Replay Mod: transport buttons, a ruler to scrub on and one
 * track each for the camera, the voice lines and every character. The world stays visible above it.
 * <ul>
 *   <li>drag on the ruler or an empty track to scrub, drag a mark or a character's bar to move it in time;</li>
 *   <li>click one to select it: its buttons show up on the right;</li>
 *   <li>drag the red ends on the ruler to cut off the start or the end;</li>
 *   <li>the wheel zooms the timeline, the middle button drags it sideways;</li>
 *   <li>hold the right button over the world to look around and fly.</li>
 * </ul>
 * Longer forms (text of a line, recording, settings) are the script's own dialogs, which open on top of this screen
 * and come back to it.
 */
@Environment(EnvType.CLIENT)
final class CutsceneEditScreen extends Screen {

    static final int PANEL = 0xFF16181D;
    static final int DIM = 0xFF8A93A3;
    static final int CAM = 0xFFFFC83D;
    static final int LINE = 0xFF5BD67A;
    static final int HEAD = 0xFFFF5252;
    private static final int ACTOR = 0xFF4C8DDB;
    private static final int TRACK = 0xFF22262E;
    private static final int BUTTON = 0xFF2D323C;
    private static final int BUTTON_HOT = 0xFF444C5A;
    private static final int WHITE = 0xFFFFFFFF;

    private static final int LABELS = 72;
    private static final int BAR = 18;
    private static final int ROW = 13;
    private static final int MAX_ACTORS = 5;
    /** How close (gui pixels) the mouse has to be to a mark to take hold of it. */
    private static final int GRAB = 4;
    /** While watching through the camera the panel hides itself after this long without the mouse moving. */
    private static final long HIDE_AFTER = 1500;

    private static final List<String> MODES = List.of("cut", "smooth", "glide", "linear");

    private enum Kind { NONE, CAM, LINE, ACTOR }
    private enum Drag { NONE, SEEK, MARK, FROM, TO, PAN }

    private record Btn(int x, int y, int w, int h, String label, String tip, int color, Runnable run) {
        boolean at(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    /** Rebuilt every frame while drawing; clicks use the ones that were last on screen. */
    private final List<Btn> buttons = new ArrayList<>();

    // Kept when the screen closes and opens again, which it does for every dialog.
    private static Kind kind = Kind.NONE;
    private static int index;
    /** After a move the server sorts its list again: select whatever is at this tick once the new scene arrives. */
    private static int expect = -1;
    private static CutsceneScene seen;
    private static double viewFrom;
    private static double viewTo;
    private static int scroll;

    private Drag drag = Drag.NONE;
    private double dragTick;
    private double grabbedAt;
    private boolean moved;
    private boolean flying;
    private static long touched;

    CutsceneEditScreen() {
        super(Component.literal("Cutscene editor"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // the scene behind it is what is being edited: no blur, no dimming
    }

    /** Escape or the inventory key: fly around with the mouse caught, the small timeline stays at the top. */
    @Override
    public void onClose() {
        CutsceneEditor.open = false;
        super.onClose();
    }

    @Override
    public void tick() {
        if (flying && !minecraft.isWindowActive()) fly(false);
    }

    @Override
    public void removed() {
        fly(false);
    }

    // ------------------------------------------------------------------ geometry

    private int actorRows(CutsceneScene s) {
        return Math.max(2, Math.min(MAX_ACTORS, s.actors().size()));
    }

    private int top(CutsceneScene s) {
        return height - (BAR + ROW * (3 + actorRows(s)) + 4);
    }

    private int rowY(CutsceneScene s, int row) {
        return top(s) + BAR + row * ROW;
    }

    private int trackWidth() {
        return width - LABELS - 8;
    }

    private double xOf(double tick) {
        return LABELS + (tick - viewFrom) / (viewTo - viewFrom) * trackWidth();
    }

    private double tickAt(double x) {
        return viewFrom + (x - LABELS) / trackWidth() * (viewTo - viewFrom);
    }

    private boolean hidden() {
        return CutsceneEditor.view && CutsceneEditor.playing && CutsceneEditor.now() - touched > HIDE_AFTER;
    }

    /** A new version of the scene: keep the zoom and the selection where that still makes sense. */
    private static void follow(CutsceneScene s) {
        if (s == seen) return;
        if (seen == null || !seen.name().equals(s.name())) {
            kind = Kind.NONE;
            expect = -1;
            scroll = 0;
            viewFrom = 0;
            viewTo = s.total();
        } else if (viewFrom <= 0 && viewTo >= seen.total()) {
            viewTo = s.total();
        }
        seen = s;
        if (expect >= 0) {
            index = -1;
            for (int i = 0; i < count(s); i++) if (Math.abs(tickOf(s, i) - expect) <= 1) index = i;
            expect = -1;
        }
        if (!selected(s)) kind = Kind.NONE;
    }

    /** Something is selected and exists. A camera that was just added does not until the server's answer is here. */
    private static boolean selected(CutsceneScene s) {
        return index >= 0 && index < count(s);
    }

    private static int count(CutsceneScene s) {
        return switch (kind) {
            case CAM -> s.cams().size();
            case LINE -> s.lines().size();
            case ACTOR -> s.actors().size();
            case NONE -> 0;
        };
    }

    private static int tickOf(CutsceneScene s, int i) {
        return switch (kind) {
            case CAM -> s.cams().get(i).tick();
            case LINE -> s.lines().get(i).tick();
            case ACTOR -> s.actors().get(i).offset();
            case NONE -> 0;
        };
    }

    /** Where something is drawn: under the mouse while it is being dragged. */
    private double shown(Kind k, int i, int tick) {
        return drag == Drag.MARK && kind == k && index == i ? dragTick : tick;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        buttons.clear();
        CutsceneScene s = CutsceneEditor.scene;
        if (s == null) return;
        follow(s);
        if (hidden()) {
            int w = (int) (width * Math.min(1, CutsceneEditor.playhead() / Math.max(1, s.to())));
            g.fill(0, height - 2, w, height, HEAD);
            return;
        }
        int top = top(s);
        g.fill(0, top, width, height, PANEL);
        g.fill(0, top, width, top + 1, 0xFF3A404C);

        transport(g, top + 3, s);
        ruler(g, s);
        tracks(g, s, mouseX, mouseY);

        // the playhead, over every track
        double x = xOf(CutsceneEditor.playhead());
        if (x >= LABELS - 1 && x <= LABELS + trackWidth() + 1) {
            int at = (int) Math.round(x);
            g.fill(at - 2, rowY(s, 0) + 1, at + 3, rowY(s, 0) + 5, HEAD);
            g.fill(at, rowY(s, 0), at + 1, height - 4, HEAD);
        }

        if (selected(s)) inspector(g, s, top);
        subtitle(g, s, top);
        if (flying) {
            int c = 0xC0FFFFFF;
            g.fill(width / 2 - 3, height / 2, width / 2 + 4, height / 2 + 1, c);
            g.fill(width / 2, height / 2 - 3, width / 2 + 1, height / 2 + 4, c);
        } else {
            String help = CutsceneEditor.view
                    ? "Looking through the camera. V = leave"
                    : "Hold right mouse = fly   Space = play   K = camera   Esc = hide";
            g.fill(3, 3, 9 + font.width(help), 15, 0xA0101216);
            g.drawString(font, help, 6, 5, 0xFFD0D6E0, false);
        }
        for (Btn b : buttons) {
            boolean hot = !flying && drag == Drag.NONE && b.at(mouseX, mouseY);
            g.fill(b.x, b.y, b.x + b.w, b.y + b.h, hot ? BUTTON_HOT : BUTTON);
            g.drawString(font, b.label, b.x + (b.w - font.width(b.label)) / 2 + 1, b.y + (b.h - 8) / 2 + 1, b.color, false);
            if (hot && b.tip != null) g.setTooltipForNextFrame(Component.literal(b.tip), mouseX, mouseY);
        }
    }

    private int button(int x, int y, String label, String tip, int color, Runnable run) {
        int w = Math.max(16, font.width(label) + 8);
        buttons.add(new Btn(x, y, w, 13, label, tip, color, run));
        return x + w + 2;
    }

    private void transport(GuiGraphics g, int y, CutsceneScene s) {
        int x = 4;
        x = button(x, y, "|<", "Back to the start", WHITE, () -> { pause(); CutsceneEditor.seek(s.from() + 1); });
        x = button(x, y, "<", "Previous mark (Down)", WHITE, () -> CutsceneEditor.send("jump/prev"));
        x = button(x, y, CutsceneEditor.playing ? "Pause" : "Play", "Space", CutsceneEditor.playing ? LINE : WHITE, this::toggle);
        x = button(x, y, ">", "Next mark (Up)", WHITE, () -> CutsceneEditor.send("jump/next"));
        String speed = CutsceneEditor.speed == (int) CutsceneEditor.speed
                ? (int) CutsceneEditor.speed + "x" : CutsceneEditor.speed + "x";
        x = button(x, y, speed, "Speed. Voice lines only sound at 1x", WHITE, () -> {
            float next = CutsceneEditor.speed >= 4 ? 0.25f : CutsceneEditor.speed * 2;
            CutsceneEditor.send("speed/" + (next == (int) next ? String.valueOf((int) next) : String.valueOf(next)));
        });
        x += 4;
        x = button(x, y, "+ Camera", "A camera spot where you are, at the playhead (K)", CAM, this::addCamera);
        x = button(x, y, "+ Line", "A voice line at the playhead (L)", LINE, () -> CutsceneEditor.send("line/new"));
        x = button(x, y, "Record", "Act a character while the others play", HEAD, () -> CutsceneEditor.send("char/new"));
        button(x, y, "Watch", "The finished scene, through the camera", WHITE, () -> { touched = 0; CutsceneEditor.send("watch"); });

        // the rest sits on the right edge
        String[][] right = {{"Undo", "Ctrl+Z"}, {"Menu", "Settings, lists, other scenes"}, {"X", "Close the editor. Everything is saved"}};
        String[] send = {"undo", "menu", "close"};
        int rx = width - 2;
        for (int i = right.length - 1; i >= 0; i--) {
            String action = send[i];
            rx -= Math.max(16, font.width(right[i][0]) + 8) + 2;
            button(rx, y, right[i][0], right[i][1], i == 2 ? HEAD : WHITE, () -> CutsceneEditor.send(action));
        }
    }

    private void ruler(GuiGraphics g, CutsceneScene s) {
        int y = rowY(s, 0);
        String time = CutsceneScene.seconds(CutsceneEditor.playhead()) + " / " + CutsceneScene.seconds(s.to()) + "s";
        g.drawString(font, time, 5, y + 3, WHITE, false);
        g.enableScissor(LABELS - 3, y, LABELS + trackWidth() + 4, height);
        // a number every 1, 2, 5, 10... seconds, whatever leaves room for it
        double pixels = trackWidth() / (viewTo - viewFrom) * 20;
        int step = 60;
        for (int c : new int[]{30, 10, 5, 2, 1}) if (pixels * c >= 24) step = c;
        for (int sec = (int) Math.max(0, viewFrom / 20 / step) * step; sec * 20 <= viewTo; sec += step) {
            int x = (int) Math.round(xOf(sec * 20));
            g.fill(x, y + 9, x + 1, y + ROW, DIM);
            g.drawString(font, String.valueOf(sec), x + 2, y + 2, DIM, false);
        }
        int from = (int) Math.round(xOf(drag == Drag.FROM ? dragTick : s.from()));
        int to = (int) Math.round(xOf(drag == Drag.TO ? dragTick : s.to()));
        g.fill(from - 1, y, from + 1, y + ROW, HEAD);
        g.fill(to, y, to + 2, y + ROW, HEAD);
        g.disableScissor();
    }

    private void tracks(GuiGraphics g, CutsceneScene s, int mouseX, int mouseY) {
        int rows = actorRows(s);
        scroll = Math.max(0, Math.min(scroll, s.actors().size() - rows));
        int right = LABELS + trackWidth();
        for (int row = 1; row < 3 + rows; row++) {
            int y = rowY(s, row);
            int a = row - 3 + scroll;
            String label = row == 1 ? "Camera" : row == 2 ? "Voice lines" : a < s.actors().size() ? pretty(s.actors().get(a).name()) : "";
            g.drawString(font, font.plainSubstrByWidth(label, LABELS - 9), 5, y + 3, row == 1 ? CAM : row == 2 ? LINE : 0xFFB9D3F5, false);
            g.fill(LABELS, y + 1, right, y + ROW, TRACK);
        }
        if (s.actors().isEmpty()) g.drawString(font, "Press Record to act the first character", LABELS + 5, rowY(s, 3) + 3, DIM, false);

        g.enableScissor(LABELS - 3, rowY(s, 1), right + 4, height);
        int cy = rowY(s, 1) + 1 + (ROW - 1) / 2;
        for (int i = 0; i < s.cams().size(); i++) {
            CutsceneScene.Cam c = s.cams().get(i);
            int x = (int) Math.round(xOf(shown(Kind.CAM, i, c.tick())));
            // a line back to the spot it flies from; a cut has none
            if (i > 0 && !c.mode().equals("cut")) {
                g.fill((int) Math.round(xOf(shown(Kind.CAM, i - 1, s.cams().get(i - 1).tick()))), cy, x, cy + 1, 0xFF8A7430);
            }
        }
        for (int i = 0; i < s.cams().size(); i++) {
            diamond(g, (int) Math.round(xOf(shown(Kind.CAM, i, s.cams().get(i).tick()))), cy, kind == Kind.CAM && index == i ? WHITE : CAM);
        }
        for (int i = 0; i < s.lines().size(); i++) {
            CutsceneScene.Line l = s.lines().get(i);
            double at = shown(Kind.LINE, i, l.tick());
            // the next line takes over the subtitle
            int until = i + 1 < s.lines().size() ? Math.min(l.until(), s.lines().get(i + 1).tick()) : l.until();
            bar(g, rowY(s, 2), at, at + Math.max(1, until - l.tick()), LINE, kind == Kind.LINE && index == i,
                    l.text().isEmpty() ? l.sound() : l.text());
        }
        for (int row = 0; row < rows && row + scroll < s.actors().size(); row++) {
            int i = row + scroll;
            CutsceneScene.Actor a = s.actors().get(i);
            double at = shown(Kind.ACTOR, i, a.offset());
            bar(g, rowY(s, 3 + row), at, at + a.frames(), ACTOR, kind == Kind.ACTOR && index == i, "");
        }
        // what is cut off at both ends
        int from = (int) Math.round(xOf(drag == Drag.FROM ? dragTick : s.from()));
        int to = (int) Math.round(xOf(drag == Drag.TO ? dragTick : s.to()));
        g.fill(LABELS, rowY(s, 1), Math.max(LABELS, from), height - 4, 0x90101216);
        g.fill(Math.min(right, to), rowY(s, 1), right, height - 4, 0x90101216);
        g.disableScissor();

        if (drag == Drag.MARK || drag == Drag.FROM || drag == Drag.TO) {
            g.setTooltipForNextFrame(Component.literal(CutsceneScene.seconds(dragTick) + "s"), mouseX, mouseY);
            g.requestCursor(CursorTypes.RESIZE_EW);
        } else if (drag == Drag.NONE && !flying && (hit(s, mouseX, mouseY) != null || edge(s, mouseX, mouseY) != Drag.NONE)) {
            g.requestCursor(CursorTypes.RESIZE_EW);
        }
    }

    private void bar(GuiGraphics g, int y, double from, double to, int color, boolean selected, String text) {
        int x0 = (int) Math.round(xOf(from));
        int x1 = Math.max(x0 + 3, (int) Math.round(xOf(to)));
        if (selected) g.fill(x0 - 1, y + 1, x1 + 1, y + ROW, WHITE);
        g.fill(x0, y + 2, x1, y + ROW - 1, color);
        if (!text.isEmpty()) g.drawString(font, font.plainSubstrByWidth(text, x1 - x0 - 4), x0 + 2, y + 3, 0xFF0E2415, false);
    }

    private static void diamond(GuiGraphics g, int x, int y, int color) {
        for (int i = -3; i <= 3; i++) {
            int w = 3 - Math.abs(i);
            g.fill(x - w, y + i, x + w + 1, y + i + 1, color);
        }
    }

    /** The buttons for what is selected, above the timeline on the right. */
    private void inspector(GuiGraphics g, CutsceneScene s, int top) {
        int w = 176;
        int h = 62;
        int x = width - w - 4;
        int y = top - h - 4;
        g.fill(x, y, x + w, y + h, 0xF0181B21);
        String n = String.valueOf(index + 1);
        String title;
        int bx = x + 4;
        int y1 = y + 15;
        int y2 = y + 30;
        int y3 = y + 45;
        switch (kind) {
            case CAM -> {
                CutsceneScene.Cam c = s.cams().get(index);
                title = "Camera spot " + n + "  " + CutsceneScene.seconds(c.tick()) + "s";
                button(bx, y1, "Move: " + modeName(c.mode()), "How it gets here. Click to change", CAM,
                        () -> saveCam(c, MODES.get((MODES.indexOf(c.mode()) + 1) % MODES.size()), c.look()));
                button(bx, y2, "Turns with: " + (c.look().isEmpty() ? "nobody" : pretty(c.look())),
                        "Stays pointed at this character until the next spot. Click to change", CAM,
                        () -> saveCam(c, c.mode(), nextLook(s, c.look())));
                bx = button(bx, y3, "Go there", null, WHITE, () -> { pause(); CutsceneEditor.send("cam/" + n + "/go"); });
                bx = button(bx, y3, "Put it here", "Where you are now, looking where you look", WHITE, () -> {
                    expect = c.tick();
                    CutsceneEditor.send("cam/" + n + "/here", Map.of("time", CutsceneScene.seconds(c.tick())));
                });
                button(bx, y3, "Delete", null, HEAD, this::delete);
            }
            case LINE -> {
                CutsceneScene.Line l = s.lines().get(index);
                title = pretty(l.actor()) + "  " + CutsceneScene.seconds(l.tick()) + "s";
                g.drawString(font, font.plainSubstrByWidth(l.text(), w - 8), x + 4, y1 + 3, 0xFFD0D6E0, false);
                g.drawString(font, font.plainSubstrByWidth(l.sound().equals("-") ? "no sound" : l.sound(), w - 8), x + 4, y2 + 3, DIM, false);
                bx = button(bx, y3, "Edit...", null, WHITE, () -> CutsceneEditor.send("line/" + n));
                bx = button(bx, y3, "Listen", null, LINE, () -> { pause(); CutsceneEditor.send("line/" + n + "/listen"); });
                button(bx, y3, "Delete", null, HEAD, this::delete);
            }
            case ACTOR -> {
                CutsceneScene.Actor a = s.actors().get(index);
                title = pretty(a.name());
                g.drawString(font, CutsceneScene.seconds(a.frames()) + "s long, starts at " + CutsceneScene.seconds(a.offset()) + "s",
                        x + 4, y1 + 3, 0xFFD0D6E0, false);
                bx = button(bx, y3, "Edit...", "Name and start", WHITE, () -> CutsceneEditor.send("char/" + n));
                bx = button(bx, y3, "Record again", null, HEAD, () -> CutsceneEditor.send("char/" + n + "/record"));
                button(bx, y3, "Delete", null, HEAD, this::delete);
            }
            default -> title = "";
        }
        g.drawString(font, title, x + 5, y + 4, WHITE, false);
    }

    /** The action bar has it too, but the panel covers that. */
    private void subtitle(GuiGraphics g, CutsceneScene s, int top) {
        double t = CutsceneEditor.playhead();
        CutsceneScene.Line now = null;
        for (CutsceneScene.Line l : s.lines()) if (l.tick() <= t && t < l.until()) now = l;
        if (now == null) return;
        String text = pretty(now.actor()) + ": " + now.text();
        int w = font.width(text);
        int x = (width - w) / 2;
        int y = top - (selected(s) ? 84 : 18);
        g.fill(x - 4, y - 3, x + w + 4, y + 11, 0xA0000000);
        g.drawString(font, text, x, y, WHITE, false);
    }

    private static String pretty(String name) {
        return name.replace('_', ' ');
    }

    private static String modeName(String mode) {
        return switch (mode) {
            case "cut" -> "jump";
            case "glide" -> "fly, stop here";
            case "linear" -> "fly, steady";
            default -> "fly, smooth curve";
        };
    }

    private static String nextLook(CutsceneScene s, String now) {
        List<String> all = new ArrayList<>(List.of(""));
        for (CutsceneScene.Actor a : s.actors()) all.add(a.name());
        return all.get((all.indexOf(now) + 1) % all.size());
    }

    // ------------------------------------------------------------------ actions

    private static void pause() {
        if (CutsceneEditor.playing) CutsceneEditor.send("play/off");
    }

    private void toggle() {
        CutsceneEditor.send(CutsceneEditor.playing ? "play/off" : "play/on");
    }

    private void addCamera() {
        if (CutsceneEditor.view) return;
        pause();
        kind = Kind.CAM;
        index = -1;
        expect = (int) Math.round(CutsceneEditor.playhead());
        CutsceneEditor.send("camera/add");
    }

    private static void saveCam(CutsceneScene.Cam c, String mode, String look) {
        expect = c.tick();
        CutsceneEditor.send("cam/" + (index + 1) + "/save", Map.of(
                "time", CutsceneScene.seconds(c.tick()), "mode", mode, "look", look.isEmpty() ? "-" : look));
    }

    private void delete() {
        String path = switch (kind) {
            case CAM -> "cam/";
            case LINE -> "line/";
            case ACTOR -> "char/";
            case NONE -> null;
        };
        if (path == null || CutsceneEditor.scene == null || !selected(CutsceneEditor.scene)) return;
        CutsceneEditor.send(path + (index + 1) + "/delete");
        kind = Kind.NONE;
    }

    // ------------------------------------------------------------------ mouse

    private record Hit(Kind kind, int index, int tick) {}

    private Hit hit(CutsceneScene s, double mx, double my) {
        if (mx < LABELS - GRAB || mx > LABELS + trackWidth() + GRAB) return null;
        int row = (int) Math.floor((my - rowY(s, 0)) / ROW);
        Hit best = null;
        if (row == 1) {
            double near = GRAB + 0.5;
            for (int i = 0; i < s.cams().size(); i++) {
                double d = Math.abs(xOf(s.cams().get(i).tick()) - mx);
                if (d <= near) {
                    near = d;
                    best = new Hit(Kind.CAM, i, s.cams().get(i).tick());
                }
            }
        } else if (row == 2) {
            for (int i = 0; i < s.lines().size(); i++) {
                CutsceneScene.Line l = s.lines().get(i);
                if (mx >= xOf(l.tick()) - 1 && mx <= Math.max(xOf(l.tick()) + 4, xOf(l.until()))) best = new Hit(Kind.LINE, i, l.tick());
            }
        } else if (row >= 3 && row - 3 + scroll < s.actors().size() && row < 3 + actorRows(s)) {
            CutsceneScene.Actor a = s.actors().get(row - 3 + scroll);
            if (mx >= xOf(a.offset()) && mx <= xOf(a.offset() + a.frames())) best = new Hit(Kind.ACTOR, row - 3 + scroll, a.offset());
        }
        return best;
    }

    /** The red start and end on the ruler. */
    private Drag edge(CutsceneScene s, double mx, double my) {
        if (my < rowY(s, 0) || my >= rowY(s, 1)) return Drag.NONE;
        if (Math.abs(xOf(s.to()) - mx) <= 3) return Drag.TO;
        if (Math.abs(xOf(s.from()) - mx) <= 3) return Drag.FROM;
        return Drag.NONE;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        touched = CutsceneEditor.now();
        CutsceneScene s = CutsceneEditor.scene;
        if (s == null || flying || drag != Drag.NONE) return true;
        double mx = event.x();
        double my = event.y();
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (Btn b : List.copyOf(buttons)) {
                if (!b.at(mx, my)) continue;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                b.run.run();
                return true;
            }
        }
        if (my < top(s)) {
            if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && !CutsceneEditor.view) fly(true);
            else if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) kind = Kind.NONE;
            return true;
        }
        if (my < rowY(s, 0)) return true;
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            drag = Drag.PAN;
            return true;
        }
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT || mx < LABELS - GRAB) return true;

        Drag edge = edge(s, mx, my);
        if (edge != Drag.NONE) {
            drag = edge;
            dragTick = edge == Drag.TO ? s.to() : s.from();
            grabbedAt = tickAt(mx) - dragTick;
            moved = false;
            return true;
        }
        Hit hit = hit(s, mx, my);
        if (hit == null) {
            pause();
            drag = Drag.SEEK;
            CutsceneEditor.seek(tickAt(mx));
            return true;
        }
        kind = hit.kind;
        index = hit.index;
        expect = -1;
        if (doubleClick) {
            // the exact form, for typing a time
            CutsceneEditor.send((kind == Kind.CAM ? "cam/" : kind == Kind.LINE ? "line/" : "char/") + (index + 1));
            return true;
        }
        drag = Drag.MARK;
        dragTick = hit.tick;
        grabbedAt = tickAt(mx) - hit.tick;
        moved = false;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        touched = CutsceneEditor.now();
        CutsceneScene s = CutsceneEditor.scene;
        if (s == null) return true;
        if (flying) {
            look(dx, dy);
            return true;
        }
        double tick = tickAt(event.x());
        switch (drag) {
            case SEEK -> CutsceneEditor.seek(tick);
            case PAN -> pan(-dx / trackWidth() * (viewTo - viewFrom), s);
            case MARK, FROM, TO -> {
                double to = Math.max(0, Math.min(600 * 20, tick - grabbedAt));
                // marks stick to the playhead, that is what one usually lines them up with
                double head = Math.round(CutsceneEditor.playhead());
                if (!event.hasShiftDown() && Math.abs(xOf(to) - xOf(head)) <= 3) to = head;
                if (drag == Drag.FROM) to = Math.min(to, s.to() - 1);
                if (drag == Drag.TO) to = Math.max(s.from() + 1, Math.min(to, s.length()));
                to = Math.round(to);
                if (to != dragTick) moved = true;
                dragTick = to;
            }
            default -> { }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (flying) {
            if (event.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) fly(false);
            return true;
        }
        Drag was = drag;
        drag = Drag.NONE;
        CutsceneScene s = CutsceneEditor.scene;
        if (s == null || !moved) return true;
        moved = false;
        String at = CutsceneScene.seconds(dragTick);
        String n = String.valueOf(index + 1);
        if (was == Drag.MARK) {
            expect = (int) dragTick;
            switch (kind) {
                case CAM -> CutsceneEditor.send("cam/" + n + "/move", Map.of("time", at));
                case LINE -> CutsceneEditor.send("line/" + n + "/move", Map.of("time", at));
                // characters are not sorted by time: it stays the same one
                case ACTOR -> {
                    expect = -1;
                    CutsceneEditor.send("char/" + n + "/save", Map.of("start", at));
                }
                default -> { }
            }
        } else if (was == Drag.FROM) {
            CutsceneEditor.send("set/save", Map.of("start", at, "end", CutsceneScene.seconds(s.to())));
        } else if (was == Drag.TO) {
            CutsceneEditor.send("set/save", Map.of("start", CutsceneScene.seconds(s.from()), "end", at));
        }
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        touched = CutsceneEditor.now();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        CutsceneScene s = CutsceneEditor.scene;
        if (s == null || my < top(s)) return true;
        if (mx < LABELS) {
            scroll -= (int) Math.signum(scrollY);
            return true;
        }
        // zoom around the mouse, never closer than one second and never further out than the whole scene
        double at = tickAt(mx);
        double part = (mx - LABELS) / trackWidth();
        double span = Math.max(20, Math.min(s.total(), (viewTo - viewFrom) * (scrollY > 0 ? 0.8 : 1.25)));
        viewFrom = at - part * span;
        viewTo = viewFrom + span;
        pan(0, s);
        return true;
    }

    private static void pan(double by, CutsceneScene s) {
        double span = viewTo - viewFrom;
        viewFrom = Math.max(0, Math.min(viewFrom + by, s.total() - span));
        viewTo = viewFrom + span;
    }

    // ------------------------------------------------------------------ flying

    private void fly(boolean on) {
        if (on == flying) return;
        flying = on;
        // straight to GLFW: grabMouse() would close this screen
        GLFW.glfwSetInputMode(minecraft.getWindow().handle(), GLFW.GLFW_CURSOR,
                on ? GLFW.GLFW_CURSOR_DISABLED : GLFW.GLFW_CURSOR_NORMAL);
        if (!on) KeyMapping.releaseAll();
    }

    /** The same feel as looking around in the game (see MouseHandler#turnPlayer). */
    private void look(double dx, double dy) {
        if (minecraft.player == null) return;
        Window window = minecraft.getWindow();
        double s = minecraft.options.sensitivity().get() * 0.6 + 0.2;
        double k = s * s * s * 8.0;
        double x = dx * window.getScreenWidth() / window.getGuiScaledWidth() * k;
        double y = dy * window.getScreenHeight() / window.getGuiScaledHeight() * k;
        minecraft.player.turn(minecraft.options.invertMouseX().get() ? -x : x, minecraft.options.invertMouseY().get() ? -y : y);
    }

    // ------------------------------------------------------------------ keys

    @Override
    public boolean keyPressed(KeyEvent event) {
        touched = CutsceneEditor.now();
        if (flying) {
            // screens swallow the movement keys; while flying they go to the player
            KeyMapping.set(InputConstants.getKey(event), true);
            return true;
        }
        if (CutsceneEditor.scene == null) return super.keyPressed(event);
        if (minecraft.options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        double t = CutsceneEditor.playhead();
        // the start is tick 1: half a second later is tick 10, not 11
        double from = Math.round(t) <= 1 && !event.hasShiftDown() ? 0 : t;
        switch (event.key()) {
            case GLFW.GLFW_KEY_SPACE -> toggle();
            case GLFW.GLFW_KEY_LEFT -> { pause(); CutsceneEditor.seek(t - (event.hasShiftDown() ? 1 : 10)); }
            case GLFW.GLFW_KEY_RIGHT -> { pause(); CutsceneEditor.seek(from + (event.hasShiftDown() ? 1 : 10)); }
            case GLFW.GLFW_KEY_UP -> CutsceneEditor.send("jump/next");
            case GLFW.GLFW_KEY_DOWN -> CutsceneEditor.send("jump/prev");
            case GLFW.GLFW_KEY_HOME -> { pause(); CutsceneEditor.seek(1); }
            case GLFW.GLFW_KEY_K -> addCamera();
            case GLFW.GLFW_KEY_L -> CutsceneEditor.send("line/new");
            case GLFW.GLFW_KEY_V -> CutsceneEditor.send(CutsceneEditor.view ? "view/off" : "view/on");
            case GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_BACKSPACE -> delete();
            case GLFW.GLFW_KEY_Z -> { if (event.hasControlDownWithQuirk()) CutsceneEditor.send("undo"); }
            default -> { return super.keyPressed(event); }
        }
        return true;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (flying) KeyMapping.set(InputConstants.getKey(event), false);
        return super.keyReleased(event);
    }
}
