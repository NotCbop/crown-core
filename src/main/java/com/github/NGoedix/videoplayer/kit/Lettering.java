package com.github.NGoedix.videoplayer.kit;

import com.github.NGoedix.videoplayer.mixin.GuiGraphicsAccessor;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Letters with a hard outline as one GUI element. Drawn as twelve texts on top of each other they would take twelve
 * layers, and Minecraft lays every one of them out again each frame.
 */
final class Lettering implements GuiElementRenderState {

    private static final int LIGHT = 15728880;

    private final List<TextRenderable> edge = new ArrayList<>(), face = new ArrayList<>();
    private final TextRenderable first;
    private final Matrix3x2f pose;
    private final float line;
    private final @Nullable ScreenRectangle clip, bounds;

    private Lettering(TextRenderable first, Matrix3x2f pose, float line, @Nullable ScreenRectangle clip, @Nullable ScreenRectangle bounds) {
        this.first = first;
        this.pose = pose;
        this.line = line;
        this.clip = clip;
        this.bounds = bounds;
    }

    /** @param line width of the outline; the lower lip is twice that */
    static void outlined(GuiGraphics g, Font.PreparedText edge, Font.PreparedText face, float line) {
        ScreenRectangle box = face.bounds();
        if (box == null) return;
        Matrix3x2f pose = new Matrix3x2f(g.pose());
        ScreenRectangle clip = Draw.clipped();
        // The letters' box is in whole pixels; two more hold the outline at any scale.
        ScreenRectangle around = new ScreenRectangle(box.left() - 2, box.top() - 2, box.width() + 4, box.height() + 5).transformMaxBounds(pose);
        if (clip != null) around = clip.intersection(around);
        if (around == null) return;
        // Letters may lie on different font pages, and one element can only use one of them.
        List<Lettering> pages = new ArrayList<>(1);
        ScreenRectangle bounds = around;
        edge.visit(collect(r -> page(pages, r, pose, line, clip, bounds).edge.add(r)));
        face.visit(collect(r -> page(pages, r, pose, line, clip, bounds).face.add(r)));
        for (Lettering l : pages) ((GuiGraphicsAccessor) g).crown$renderState().submitGuiElement(l);
    }

    private static Font.GlyphVisitor collect(java.util.function.Consumer<TextRenderable> to) {
        return new Font.GlyphVisitor() {
            @Override
            public void acceptGlyph(TextRenderable.Styled glyph) {
                to.accept(glyph);
            }

            @Override
            public void acceptEffect(TextRenderable effect) {
                to.accept(effect);
            }
        };
    }

    private static Lettering page(List<Lettering> pages, TextRenderable r, Matrix3x2f pose, float line,
                                  @Nullable ScreenRectangle clip, ScreenRectangle bounds) {
        for (Lettering l : pages) {
            if (l.first.textureView() == r.textureView() && l.first.guiPipeline() == r.guiPipeline()) return l;
        }
        Lettering l = new Lettering(r, pose, line, clip, bounds);
        pages.add(l);
        return l;
    }

    @Override
    public void buildVertices(VertexConsumer vc) {
        for (int dy = -1; dy <= 2; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx != 0 || dy != 0) letters(edge, vc, dx * line, dy * line);
            }
        }
        letters(face, vc, 0f, 0f);
    }

    private void letters(List<TextRenderable> letters, VertexConsumer vc, float dx, float dy) {
        Matrix4f at = new Matrix4f().mul(new Matrix3x2f(pose).translate(dx, dy));
        for (TextRenderable r : letters) r.render(at, vc, LIGHT, true);
    }

    @Override
    public RenderPipeline pipeline() {
        return first.guiPipeline();
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.singleTextureWithLightmap(first.textureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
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
