package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.web.Archive;
import com.github.NGoedix.videoplayer.web.Loaded;
import com.github.NGoedix.videoplayer.web.PlayerProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Somebody's career as an open sticker album. The book has one fixed size and is drawn at the largest whole number of
 * screen pixels that fits, so it looks the same at every GUI scale; when two pages would get too small it shows one.
 */
public final class AlbumScreen extends Screen {

    private static final int COVER = 6, FOLD = 4, BOOK_H = Page.H + 2 * COVER, SIDE = 27, TURN_MS = 480;
    private static final int TITLE_ROOM = 32, FOOT_ROOM = 18, TIP_W = 166;
    private static final float AWAY = -9999f;

    private record Divider(String label, String icon, int single, int spread) {}

    private static final List<Divider> DIVIDERS = List.of(new Divider("Career", "person", 0, 0),
            new Divider("Stickers", "star", 1, 2), new Divider("Events and games", "flag", 4, 4));

    private final Screen parent;
    private final UUID id;
    private final String name;
    private final Album album;
    private final List<Page> pages;

    private long openedAt;
    private boolean single;
    private boolean chrome;
    private float scale, bookX, bookY;
    private int bookW;

    private int page;
    private int from;
    private long turnedAt;
    private SearchField search;
    private boolean searching;
    private PlayerProfile seen, seenYou;
    private String trouble = "";
    private boolean waiting = true;
    private Tip tip;
    private long tipAt;

    /** @param id by uuid, else by {@code name}; one of them may be null */
    private AlbumScreen(Screen parent, UUID id, String name) {
        super(Component.literal(own(id, name) ? "My album" : "Sticker album"));
        this.parent = parent;
        this.id = own(id, name) && id == null ? Minecraft.getInstance().getUser().getProfileId() : id;
        this.name = name;
        album = new Album(this.id, name, own(id, name));
        pages = List.of(new PlayerPage(album), new StickerPage(album, "Results", 0x1B4FB8, Sticker.RESULTS),
                new StickerPage(album, "Fights and coins", 0x8C2323, Sticker.FIGHTS),
                new StickerPage(album, "Crown life", 0x1A7040, Sticker.LIFE), new SeasonPage(album), new GamesPage(album));
    }

    /** Your own; Esc goes back to {@code parent}. */
    public static AlbumScreen mine(Screen parent) {
        User self = Minecraft.getInstance().getUser();
        return new AlbumScreen(parent, self.getProfileId(), self.getName());
    }

    private static boolean own(UUID id, String name) {
        User self = Minecraft.getInstance().getUser();
        return self.getProfileId().equals(id) || self.getName().equalsIgnoreCase(name);
    }

    @Override
    public void added() {
        openedAt = Motion.now();
        Sfx.play("ui_open");
    }

    @Override
    public void onClose() {
        Sfx.play("ui_close");
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- layout ----

    @Override
    protected void init() {
        float px = minecraft.getWindow().getGuiScale();
        int two = 2 * (Page.W + COVER) + FOLD, one = Page.W + 2 * COVER;
        chrome = true;
        int spread = pixels(two, px), alone = pixels(one, px);
        single = spread < 2 && alone > spread;
        int pick = single ? alone : spread;
        if (pick < 2) {
            chrome = false;
            single = pixels(two, px) < 2;
            pick = pixels(single ? one : two, px);
        }
        scale = Math.max(1, pick) / px;
        bookW = single ? one : two;
        float top = chrome ? TITLE_ROOM : 0, room = height - top - (chrome ? FOOT_ROOM : 0);
        bookX = Math.round((width - bookW * scale) / 2f * px) / px;
        bookY = Math.round((top + (room - BOOK_H * scale) / 2f) * px) / px;
        if (!single) page &= ~1;
        from = page;
        search = null;
        if (chrome && width >= 400) {
            addRenderableWidget(search = new SearchField(width - 142, 7, 128));
        }
    }

    /** The search field must not grab the arrow keys on its own; they turn pages. */
    @Override
    protected void setInitialFocus() {}

    /** Real pixels one book pixel can have. */
    private int pixels(int w, float px) {
        float room = height - (chrome ? TITLE_ROOM + FOOT_ROOM : 4);
        return (int) Math.floor(Math.min(width * px / (w + 2f * SIDE), room * px / BOOK_H));
    }

    // ---- data ----

    private void refresh() {
        Loaded<PlayerProfile> data = Archive.peekProfile(id, name);
        trouble = data.error();
        waiting = data.loading();
        if (data.ready() && data.value() != seen) album.update(new Career(seen = data.value()));
        if (album.own) return;
        User self = minecraft.getUser();
        PlayerProfile you = Archive.peekProfile(self.getProfileId(), self.getName()).value();
        if (you != null && you.known() && you != seenYou) album.you = new Career(seenYou = you);
    }

    // ---- painting ----

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Draw.resetClips();
        long now = Motion.now();
        paint(g, mouseX, mouseY, now);
        super.render(g, mouseX, mouseY, delta);
        card(g, mouseX, mouseY, now);
    }

    /** Crown's backdrop: royal blue enamel cut by two broad beams of light, darker towards the lower corners. */
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float w = width, h = height, lean = h * 0.55f, back = lean * 0.3f;
        Draw.rect(g, 0, 0, w, h, Ink.solid(0x1B57D2), Ink.solid(0x133F9F));
        int beam = Ink.a(0.16f, 0x7FB2FF), end = Ink.a(0.02f, 0x7FB2FF);
        for (float[] x : new float[][]{{0.60f, 0.86f}, {0.92f, 0.97f}, {0.04f, 0.16f}}) {
            Draw.quad(g, w * x[0] + lean, 0, beam, w * x[1] + lean, 0, beam, w * x[1] - back, h, end, w * x[0] - back, h, end);
        }
        int low = Ink.a(0.55f, 0x0E2F7C);
        Draw.poly(g, low, 0, h * 0.62f, w * 0.26f, h, 0, h);
        Draw.poly(g, low, w, h * 0.55f, w, h, w * 0.72f, h);
    }

    private void paint(GuiGraphics g, int mouseX, int mouseY, long now) {
        refresh();
        if (chrome) {
            Kit.hangingPlate(g, Type.title(getTitle().getString()), 14, openedAt, now);
            help(g, searching ? "Looking for that player..." : album.career != null && !trouble.isEmpty() ? "Saved earlier. " + trouble
                    : page < 4 && (page > 0 || !single) ? "Point at a sticker to see how to get it. The arrow keys turn the pages."
                    : "The arrow keys turn the pages.", now);
        }
        float open = Motion.out(Motion.progress(now, openedAt, 60, 620));
        boolean still = open > 0.98f && turning(now) >= 1f;
        g.pose().pushMatrix();
        g.pose().translate(bookX, bookY + (1f - open) * (height - bookY));
        g.pose().scale(scale, scale);
        float mx = still ? toBookX(mouseX) : AWAY, my = still ? toBookY(mouseY) : AWAY;
        dividers(g, mx, my);
        cover(g);
        pages(g, mx, my, now, still);
        arrows(g, mx, my);
        g.pose().popMatrix();
    }

    /** One quiet line along the bottom edge. */
    private void help(GuiGraphics g, String text, long now) {
        float in = Motion.out(Motion.progress(now, openedAt, 135, 520));
        Type.on(g, Type.fit(text, FontDescription.DEFAULT, width - 28), 14, height - 14, Ink.a(in, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
    }

    private float toBookX(double x) {
        return (float) (x - bookX) / scale;
    }

    private float toBookY(double y) {
        return (float) (y - bookY) / scale;
    }

    private void cover(GuiGraphics g) {
        Kit.panel(g, 0, 0, bookW, BOOK_H, Ink.NIGHT, 1f, 5, Kit.ALL, false);
        // the edges of the pages below
        for (int i = 0; i < 3; i++) {
            int paper = Ink.solid(i % 2 == 0 ? 0xD9CDB0 : Ink.PAPER);
            g.fill(COVER - 3 + i, COVER + 3, COVER - 2 + i, BOOK_H - COVER - 1, paper);
            g.fill(bookW - COVER + 2 - i, COVER + 3, bookW - COVER + 3 - i, BOOK_H - COVER - 1, paper);
        }
        Kit.corner(g, 0, 0, Kit.TL, 1f);
        Kit.corner(g, bookW - 7, 0, Kit.TR, 1f);
        Kit.corner(g, 0, BOOK_H - 7, Kit.BL, 1f);
        Kit.corner(g, bookW - 7, BOOK_H - 7, Kit.BR, 1f);
    }

    private float turning(long now) {
        return page == from ? 1f : Motion.progress(now, turnedAt, 0, TURN_MS);
    }

    /** A turning sheet is an edge that sweeps across the book with the new pages coming out behind it. */
    private void pages(GuiGraphics g, float mx, float my, long now, boolean still) {
        float t = turning(now);
        if (t >= 1f) {
            from = page;
            open(g, page, mx, my, now, still);
            return;
        }
        boolean forward = page > from;
        int left = COVER, right = bookW - COVER, span = right - left;
        float p = Motion.inOut(t);
        int edge = left + Math.round((forward ? 1f - p : p) * span);
        Draw.clip(g, left, 0, edge - left, BOOK_H);
        open(g, forward ? from : page, AWAY, AWAY, now, false);
        Draw.unclip(g);
        Draw.clip(g, edge, 0, right - edge, BOOK_H);
        open(g, forward ? page : from, AWAY, AWAY, now, false);
        Draw.unclip(g);
        sheet(g, edge, left, right, forward);
    }

    /** The lifted sheet: a sliver of paper, widest over the middle of the book, and its shadow. */
    private void sheet(GuiGraphics g, int edge, int left, int right, boolean forward) {
        float middle = 1f - Math.abs((edge - left) / (float) (right - left) * 2f - 1f);
        float w = 5f + 17f * middle;
        int dark = Ink.a(0.42f, 0x050914), none = Ink.a(0f, 0x050914);
        float a = forward ? Math.max(left, edge - w) : edge, b = forward ? edge : Math.min(right, edge + w);
        float shadow = Math.min(26f, forward ? right - edge : edge - left);
        if (forward) Draw.rectH(g, edge, COVER, shadow, Page.H, dark, none);
        else Draw.rectH(g, edge - shadow, COVER, shadow, Page.H, none, dark);
        Draw.rectH(g, a, COVER, b - a, Page.H, Ink.solid(forward ? Ink.PAPER : 0xCDBE9C), Ink.solid(forward ? 0xCDBE9C : Ink.PAPER));
    }

    private void open(GuiGraphics g, int first, float mx, float my, long now, boolean still) {
        for (int i = 0; i < (single ? 1 : 2); i++) {
            Page p = pages.get(first + i);
            int x = COVER + i * (Page.W + FOLD);
            g.pose().pushMatrix();
            g.pose().translate(x, COVER);
            p.surface(g, !single && i == 0);
            if (album.career != null) {
                if (still) p.arrived(now);
                p.paint(g, mx - x, my - COVER, now);
            } else if (i == 0) {
                String text = waiting ? "Looking for the album..." : trouble;
                Type.paragraph(g, Type.body(text), 24, 90, Page.W - 48, Ink.solid(Ink.CREAM), Ink.shadowOn(p.paper()), 2);
            }
            g.pose().popMatrix();
        }
        if (!single) g.fill(COVER + Page.W, COVER, COVER + Page.W + FOLD, COVER + Page.H, Ink.solid(0x0A1126));
    }

    // ---- turning ----

    private int step() {
        return single ? 1 : 2;
    }

    private int anchor(Divider d) {
        return single ? d.single : d.spread;
    }

    private int divider() {
        int at = 0;
        for (int i = 0; i < DIVIDERS.size(); i++) if (page >= anchor(DIVIDERS.get(i))) at = i;
        return at;
    }

    private static int dividerY(int i) {
        return 14 + i * 27;
    }

    private int dividerAt(float mx, float my) {
        for (int i = 0; i < DIVIDERS.size(); i++) if (Page.in(mx, my, bookW, dividerY(i), 24, 24)) return i;
        return -1;
    }

    private void dividers(GuiGraphics g, float mx, float my) {
        int over = dividerAt(mx, my), now = divider();
        for (int i = 0; i < DIVIDERS.size(); i++) {
            int out = i == now ? 24 : i == over ? 22 : 20, y = dividerY(i), x = bookW - 8;
            if (i == now) Kit.plate(g, x, y, out + 8, 24, 1f, Kit.TR | Kit.BR, -1f);
            else Kit.panel(g, x, y, out + 8, 24, i == over ? Ink.BRIGHT : Ink.ROYAL, 1f, 4, Kit.TR | Kit.BR, false);
            Icon.large(g, DIVIDERS.get(i).icon, bookW + (i == now ? 4 : i == over ? 3 : 2), y + 4, 1f);
            if (news(i)) Kit.diamond(g, bookW + out - 6, y - 2, 9, 1f);
        }
    }

    /** New stickers wait on a page of this part that is not open. */
    private boolean news(int divider) {
        int first = anchor(DIVIDERS.get(divider)), last = divider + 1 < DIVIDERS.size() ? anchor(DIVIDERS.get(divider + 1)) : pages.size();
        for (int i = first; i < last; i++) if ((i < page || i >= page + step()) && pages.get(i).news()) return true;
        return false;
    }

    private static final int ARROW_Y = (BOOK_H - 16) / 2;

    private int arrowAt(float mx, float my) {
        if (Page.in(mx, my, -24, ARROW_Y - 6, 24, 28) && page > 0) return -1;
        return Page.in(mx, my, bookW, ARROW_Y - 6, 24, 28) && page + step() < pages.size() ? 1 : 0;
    }

    private void arrows(GuiGraphics g, float mx, float my) {
        int over = arrowAt(mx, my);
        if (page > 0) arrow(g, "previous", -20 - (over < 0 ? 1 : 0));
        if (page + step() < pages.size()) arrow(g, "next", bookW + 4 + (over > 0 ? 1 : 0));
    }

    private static void arrow(GuiGraphics g, String way, int x) {
        Art.crisp(g, "island_interface/generic/sticker_" + way, x, ARROW_Y, 16, 16, Ink.solid(Ink.WHITE));
    }

    private void turnTo(int target) {
        target = Math.max(0, Math.min(target, pages.size() - step()));
        if (target == page) return;
        from = page;
        page = target;
        turnedAt = Motion.now();
        tip = null;
        minecraft.getNarrator().saySystemNow(pages.get(page).title() + (single ? "" : ", " + pages.get(page + 1).title()));
        Sfx.play("ui_open");
    }

    // ---- the card at the mouse ----

    private void card(GuiGraphics g, int mouseX, int mouseY, long now) {
        Tip found = turning(now) < 1f ? null : tipAt(toBookX(mouseX), toBookY(mouseY));
        if (found == null) {
            tip = null;
            return;
        }
        if (!found.equals(tip)) {
            tip = found;
            tipAt = now;
        }
        g.pose().pushMatrix();
        g.pose().translate(bookX, bookY);
        g.pose().scale(scale, scale);
        card(g, found, Motion.out(Motion.progress(now, tipAt, 80, 200)));
        g.pose().popMatrix();
    }

    private Tip tipAt(float mx, float my) {
        int d = dividerAt(mx, my);
        if (d >= 0) return Tip.of(DIVIDERS.get(d).label, news(d) ? "New stickers are waiting here" : "",
                new Tip.Spot(bookW, dividerY(d), 24, 24, false));
        if (album.career == null) return null;
        for (int i = 0; i < step(); i++) {
            Tip t = pages.get(page + i).tip(mx - COVER - i * (Page.W + FOLD), my - COVER);
            if (t != null) return t.moved(COVER + i * (Page.W + FOLD), COVER);
        }
        return null;
    }

    private void card(GuiGraphics g, Tip t, float alpha) {
        if (alpha < 0.03f) return;
        var title = Type.title(t.title());
        var text = Type.body(t.text());
        int wide = t.text().isEmpty() ? 0 : Math.min(TIP_W, Type.width(text));
        int w = Math.max(Math.max(Type.width(title), wide), t.need() > 0 ? 100 : 0) + 16;
        int lines = t.text().isEmpty() ? 0 : Type.font().split(text, TIP_W).size();
        int h = 20 + lines * 10 + (t.need() > 0 ? 13 : 0);
        Tip.Spot s = t.spot();
        float x0 = -bookX / scale + 3, x1 = (width - bookX) / scale - 3 - w, y0 = -bookY / scale + 3, y1 = (height - bookY) / scale - 3 - h;
        float wantX = !s.beside() ? s.x() + (s.w() - w) / 2f : s.x() - w - 4 >= x0 ? s.x() - w - 4 : s.x() + s.w() + 4;
        float wantY = s.beside() ? s.y() - 2 : s.y() - h - 3 >= y0 ? s.y() - h - 3 : s.y() + s.h() + 3;
        if (!s.beside() && s.x() < bookW - COVER) {
            // It stays on its own page, so it hides as little as it can.
            int page = COVER + (s.x() < COVER + Page.W ? 0 : Page.W + FOLD);
            x0 = Math.max(x0, page);
            x1 = Math.min(x1, page + Page.W - w);
        }
        int x = Math.round(Math.max(x0, Math.min(wantX, x1))), y = Math.round(Math.max(y0, Math.min(wantY, y1)));
        g.pose().pushMatrix();
        g.pose().translate(0f, (1f - alpha) * 4f);
        Kit.panel(g, x, y, w, h, Ink.NIGHT, alpha, 4, Kit.DIAGONAL, true);
        Type.on(g, title, x + 8, y + 6, Ink.a(alpha, Ink.GOLD), Ink.NIGHT, Type.LEFT);
        Type.paragraph(g, text, x + 8, y + 18, TIP_W, Ink.a(alpha, Ink.CREAM), Ink.shadowOn(Ink.NIGHT), 1);
        if (t.need() > 0) {
            var score = Type.title(Type.number(t.have()) + " of " + Type.number(t.need()));
            int gy = y + 20 + lines * 10, gw = w - 22 - Type.width(score);
            Kit.gauge(g, x + 8, gy, gw, 6, t.have() / (float) t.need(), Ink.GOLD, Ink.NIGHT, alpha);
            Type.on(g, score, x + w - 8, gy - 1, Ink.a(alpha, Ink.CREAM), Ink.NIGHT, Type.RIGHT);
        }
        g.pose().popMatrix();
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        setFocused(null);
        float mx = toBookX(event.x()), my = toBookY(event.y());
        int d = dividerAt(mx, my), way = arrowAt(mx, my);
        if (event.button() != 0 || d < 0 && way == 0) return false;
        turnTo(d >= 0 ? anchor(DIVIDERS.get(d)) : page + way * step());
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && turning(Motion.now()) >= 1f) turnTo(page + (scrollY < 0 ? step() : -step()));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean typing = search != null && search.isFocused();
        if (typing && event.isConfirmation()) {
            find(search.getValue().trim());
            return true;
        }
        if (!typing && (event.isLeft() || event.isRight())) {
            turnTo(page + (event.isRight() ? step() : -step()));
            return true;
        }
        return super.keyPressed(event);
    }

    /** Opens the player whose name starts like this; waits for the list of players when it is not here yet. */
    private void find(String text) {
        if (text.isEmpty() || searching) return;
        searching = true;
        Archive.leaderboard().exceptionally(offline -> List.of()).thenAcceptAsync(players -> {
            searching = false;
            if (minecraft.screen != this) return;
            PlayerProfile best = match(players, text.toLowerCase(Locale.ROOT));
            minecraft.setScreen(new AlbumScreen(this, best == null ? null : best.uuid(), best == null ? text : best.name()));
        }, minecraft);
    }

    /** The exact name, else the best ranked one that starts with it, else null. */
    private static PlayerProfile match(List<PlayerProfile> players, String text) {
        PlayerProfile best = null;
        for (PlayerProfile p : players) {
            String name = p.name().toLowerCase(Locale.ROOT);
            if (name.equals(text)) return p;
            if (best == null && name.startsWith(text)) best = p;
        }
        return best;
    }
}
