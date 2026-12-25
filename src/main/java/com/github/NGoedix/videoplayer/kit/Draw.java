package com.github.NGoedix.videoplayer.kit;

import com.github.NGoedix.videoplayer.mixin.GuiGraphicsAccessor;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/**
 * Primitives under the Crown kit: any four-cornered shape with a colour per corner, convex polygons, slanted lines,
 * float-placed textures. Everything honours {@code g.pose()}, so whole widgets can glide on sub-pixel transforms.
 * Clip with {@link #clip}/{@link #unclip} (not {@code g.enableScissor}) or these shapes will not be clipped.
 */
public final class Draw {

    private static final Deque<ScreenRectangle> CLIPS = new ArrayDeque<>();
    private static @Nullable Shape group;
    private static int groups;

    private Draw() {}

    // ---- clipping ----

    /** Each edge goes to its nearest GUI pixel; {@code g.enableScissor} would floor the size and cut a scaled HUD short. */
    public static void clip(GuiGraphics g, int x, int y, int w, int h) {
        Vector2f from = g.pose().transformPosition(x, y, new Vector2f());
        Vector2f to = g.pose().transformPosition(x + Math.max(0, w), y + Math.max(0, h), new Vector2f());
        int left = Math.round(from.x), upper = Math.round(from.y);
        ScreenRectangle r = new ScreenRectangle(left, upper, Math.round(to.x) - left, Math.round(to.y) - upper);
        ScreenRectangle top = CLIPS.peekLast();
        if (top != null) {
            ScreenRectangle both = top.intersection(r);
            r = both == null ? ScreenRectangle.empty() : both;
        }
        CLIPS.addLast(r);
        g.pose().pushMatrix();
        g.pose().identity();
        g.enableScissor(r.left(), r.top(), r.right(), r.bottom());
        g.pose().popMatrix();
    }

    public static void unclip(GuiGraphics g) {
        if (!CLIPS.isEmpty()) CLIPS.removeLast();
        g.disableScissor();
    }

    /** What is being clipped to right now, or null. */
    static @Nullable ScreenRectangle clipped() {
        return CLIPS.peekLast();
    }

    /** Called once per frame so a clip leaked by an exception can never stick. */
    public static void resetClips() {
        CLIPS.clear();
        group = null;
        groups = 0;
    }

    // ---- many quads as one shape ----

    /**
     * Until {@link #end}, everything drawn with this class's coloured shapes is collected into one GUI element. The game
     * finds a layer for every element by comparing it with all others and sorts them each frame, so a diamond of twenty
     * loose rectangles costs twenty times that. No text, textures or clipping in between: those would land underneath.
     */
    public static void begin() {
        if (groups++ == 0) group = new Shape(CLIPS.peekLast());
    }

    public static void end(GuiGraphics g) {
        if (groups == 0 || --groups > 0) return;
        Shape s = group;
        group = null;
        if (s != null) s.submit(g);
    }

    /** {@code g.fill} that can be part of a {@link #begin group}. */
    public static void fill(GuiGraphics g, int x0, int y0, int x1, int y1, int argb) {
        rect(g, Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0), argb, argb);
    }

    // ---- shapes ----

    /** Any quad; corners in order around the shape (either direction), one ARGB per corner. */
    public static void quad(GuiGraphics g, float x0, float y0, int c0, float x1, float y1, int c1,
                            float x2, float y2, int c2, float x3, float y3, int c3) {
        if (((c0 | c1 | c2 | c3) >>> 24) == 0) return;
        Shape s = group != null ? group : new Shape(CLIPS.peekLast());
        // The GUI pipeline culls: keep vanilla's winding (counter-clockwise with y down).
        float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0) + (x2 - x0) * (y3 - y0) - (x3 - x0) * (y2 - y0);
        if (area <= 0f) s.add(g.pose(), x0, y0, c0, x1, y1, c1, x2, y2, c2, x3, y3, c3);
        else s.add(g.pose(), x0, y0, c0, x3, y3, c3, x2, y2, c2, x1, y1, c1);
        if (group == null) s.submit(g);
    }

    public static void quad(GuiGraphics g, int argb, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        quad(g, x0, y0, argb, x1, y1, argb, x2, y2, argb, x3, y3, argb);
    }

    /** Convex polygon in one colour, points as x,y pairs around the outline. */
    public static void poly(GuiGraphics g, int argb, float... xy) {
        int n = xy.length / 2;
        if (n < 3 || (argb >>> 24) == 0) return;
        for (int i = 1; i < n - 1; i += 2) {
            int j = Math.min(i + 2, n - 1);
            quad(g, argb, xy[0], xy[1], xy[i * 2], xy[i * 2 + 1], xy[(i + 1) * 2], xy[(i + 1) * 2 + 1], xy[j * 2], xy[j * 2 + 1]);
        }
    }

    /** Float rectangle with a vertical gradient. */
    public static void rect(GuiGraphics g, float x, float y, float w, float h, int top, int bottom) {
        if (w <= 0f || h <= 0f) return;
        quad(g, x, y, top, x, y + h, bottom, x + w, y + h, bottom, x + w, y, top);
    }

    public static void rect(GuiGraphics g, float x, float y, float w, float h, int argb) {
        rect(g, x, y, w, h, argb, argb);
    }

    /** Float rectangle with a horizontal gradient. */
    public static void rectH(GuiGraphics g, float x, float y, float w, float h, int left, int right) {
        if (w <= 0f || h <= 0f) return;
        quad(g, x, y, left, x, y + h, left, x + w, y + h, right, x + w, y, right);
    }

    /** Straight line of the given thickness between two points. */
    public static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float width, int argb) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.001f) return;
        float nx = -dy / len * width / 2f, ny = dx / len * width / 2f;
        quad(g, argb, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny);
    }

    /** Coloured quads in screen space; later ones cover earlier ones. */
    private static final class Shape implements GuiElementRenderState {
        /** Shapes grow in here one at a time and take away only what they need: hundreds of them are made every second. */
        private static float[] roomXy = new float[4096];
        private static int[] roomCol = new int[2048];

        private final @Nullable ScreenRectangle clip;
        private float[] xy = roomXy;
        private int[] col = roomCol;
        private int n;
        private int left = Integer.MAX_VALUE, top = Integer.MAX_VALUE, right = Integer.MIN_VALUE, bottom = Integer.MIN_VALUE;
        private @Nullable ScreenRectangle bounds;

        Shape(@Nullable ScreenRectangle clip) {
            this.clip = clip;
        }

        void add(Matrix3x2fc pose, float x0, float y0, int c0, float x1, float y1, int c1,
                 float x2, float y2, int c2, float x3, float y3, int c3) {
            if (n == col.length) {
                xy = roomXy = Arrays.copyOf(xy, xy.length * 2);
                col = roomCol = Arrays.copyOf(col, col.length * 2);
            }
            int first = n;
            corner(pose, x0, y0, c0);
            corner(pose, x1, y1, c1);
            corner(pose, x2, y2, c2);
            corner(pose, x3, y3, c3);
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            for (int i = first; i < n; i++) {
                minX = Math.min(minX, xy[i * 2]);
                minY = Math.min(minY, xy[i * 2 + 1]);
                maxX = Math.max(maxX, xy[i * 2]);
                maxY = Math.max(maxY, xy[i * 2 + 1]);
            }
            int l = (int) Math.floor(minX), t = (int) Math.floor(minY);
            int r = Math.max(l + 1, (int) Math.ceil(maxX)), b = Math.max(t + 1, (int) Math.ceil(maxY));
            if (clip != null) {
                l = Math.max(l, clip.left());
                t = Math.max(t, clip.top());
                r = Math.min(r, clip.right());
                b = Math.min(b, clip.bottom());
                if (l >= r || t >= b) {
                    n = first;
                    return;
                }
            }
            left = Math.min(left, l);
            top = Math.min(top, t);
            right = Math.max(right, r);
            bottom = Math.max(bottom, b);
        }

        private void corner(Matrix3x2fc pose, float x, float y, int argb) {
            xy[n * 2] = pose.m00() * x + pose.m10() * y + pose.m20();
            xy[n * 2 + 1] = pose.m01() * x + pose.m11() * y + pose.m21();
            col[n++] = argb;
        }

        void submit(GuiGraphics g) {
            if (n == 0) return;
            xy = Arrays.copyOf(xy, n * 2);
            col = Arrays.copyOf(col, n);
            bounds = new ScreenRectangle(left, top, right - left, bottom - top);
            ((GuiGraphicsAccessor) g).crown$renderState().submitGuiElement(this);
        }

        @Override
        public void buildVertices(VertexConsumer vc) {
            for (int i = 0; i < n; i++) vc.addVertex(xy[i * 2], xy[i * 2 + 1], 0f).setColor(col[i]);
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public @Nullable ScreenRectangle scissorArea() {
            return clip;
        }

        @Override
        public @Nullable ScreenRectangle bounds() {
            return bounds;
        }
    }

    // ---- textures ----

    /** A whole texture at its own size, tinted. */
    public static void image(GuiGraphics g, Identifier texture, float x, float y, int w, int h, int argb) {
        image(g, texture, x, y, w, h, 0, 0, w, h, w, h, argb);
    }

    /** Part of a texture ({@code u,v,uw,vh} in texels) into a float-placed box. */
    public static void image(GuiGraphics g, Identifier texture, float x, float y, float w, float h,
                             int u, int v, int uw, int vh, int texW, int texH, int argb) {
        if ((argb >>> 24) == 0 || w <= 0f || h <= 0f) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(w / uw, h / vh);
        g.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, u, v, uw, vh, uw, vh, texW, texH, argb);
        g.pose().popMatrix();
    }

    /** Repeats a seamless texture over an area at 1:1, scrolled by {@code ox,oy} pixels; the edge tiles are cut to fit. */
    public static void tile(GuiGraphics g, Identifier texture, int texW, int texH, int x, int y, int w, int h,
                            float ox, float oy, int argb) {
        tile(g, texture, texW, texH, 1, x, y, w, h, ox, oy, argb);
    }

    /** The same with the first of {@code frames} pictures standing on top of each other in the texture. */
    public static void tile(GuiGraphics g, Identifier texture, int texW, int texH, int frames, int x, int y, int w, int h,
                            float ox, float oy, int argb) {
        if ((argb >>> 24) == 0) return;
        AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(texture);
        Tiles tiles = new Tiles(TextureSetup.singleTexture(t.getTextureView(), t.getSampler()), new Matrix3x2f(g.pose()), argb, CLIPS.peekLast());
        float sx = x - mod(ox, texW), sy = y - mod(oy, texH);
        for (float ty = sy; ty < y + h; ty += texH) {
            for (float tx = sx; tx < x + w; tx += texW) {
                float x0 = Math.max(tx, x), y0 = Math.max(ty, y), x1 = Math.min(tx + texW, x + w), y1 = Math.min(ty + texH, y + h);
                if (x1 <= x0 || y1 <= y0) continue;
                tiles.add(x0, y0, x1, y1, (x0 - tx) / texW, (x1 - tx) / texW, (y0 - ty) / texH / frames, (y1 - ty) / texH / frames);
            }
        }
        tiles.submit(g, x, y, w, h);
    }

    /** Pieces of one texture as one GUI element, for the same reason as {@link #begin}. */
    private static final class Tiles implements GuiElementRenderState {
        private final TextureSetup texture;
        private final Matrix3x2f pose;
        private final int argb;
        private final @Nullable ScreenRectangle clip;
        /** x0, y0, x1, y1, u0, u1, v0, v1 of each. */
        private float[] parts = new float[8];
        private int n;
        private @Nullable ScreenRectangle bounds;

        Tiles(TextureSetup texture, Matrix3x2f pose, int argb, @Nullable ScreenRectangle clip) {
            this.texture = texture;
            this.pose = pose;
            this.argb = argb;
            this.clip = clip;
        }

        void add(float x0, float y0, float x1, float y1, float u0, float u1, float v0, float v1) {
            if (n == parts.length) parts = Arrays.copyOf(parts, n * 2);
            parts[n++] = x0;
            parts[n++] = y0;
            parts[n++] = x1;
            parts[n++] = y1;
            parts[n++] = u0;
            parts[n++] = u1;
            parts[n++] = v0;
            parts[n++] = v1;
        }

        void submit(GuiGraphics g, int x, int y, int w, int h) {
            if (n == 0) return;
            bounds = new ScreenRectangle(x, y, w, h).transformMaxBounds(pose);
            if (clip != null) bounds = clip.intersection(bounds);
            if (bounds != null) ((GuiGraphicsAccessor) g).crown$renderState().submitGuiElement(this);
        }

        @Override
        public void buildVertices(VertexConsumer vc) {
            for (int i = 0; i < n; i += 8) {
                float x0 = parts[i], y0 = parts[i + 1], x1 = parts[i + 2], y1 = parts[i + 3];
                float u0 = parts[i + 4], u1 = parts[i + 5], v0 = parts[i + 6], v1 = parts[i + 7];
                corner(vc, x0, y0, u0, v0);
                corner(vc, x0, y1, u0, v1);
                corner(vc, x1, y1, u1, v1);
                corner(vc, x1, y0, u1, v0);
            }
        }

        private void corner(VertexConsumer vc, float x, float y, float u, float v) {
            vc.addVertex(pose.m00() * x + pose.m10() * y + pose.m20(), pose.m01() * x + pose.m11() * y + pose.m21(), 0f).setUv(u, v).setColor(argb);
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI_TEXTURED;
        }

        @Override
        public TextureSetup textureSetup() {
            return texture;
        }

        @Override
        public @Nullable ScreenRectangle scissorArea() {
            return clip;
        }

        @Override
        public @Nullable ScreenRectangle bounds() {
            return bounds;
        }
    }

    /** A GUI sprite ({@code textures/gui/sprites/...}) at a float position. */
    public static void sprite(GuiGraphics g, Identifier sprite, float x, float y, int w, int h, int argb) {
        if ((argb >>> 24) == 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, 0, 0, w, h, argb);
        g.pose().popMatrix();
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("crown", path);
    }

    private static float mod(float v, float m) {
        float r = v % m;
        return r < 0 ? r + m : r;
    }
}
