package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.mixin.GuiGraphicsAccessor;
import com.github.NGoedix.videoplayer.state.GameData;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3x2f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One build of the gallery as a miniature: the real blocks with their real models, seen from the south-east like the
 * plots themselves. Blocks that are placed are drawn solid, the rest as pale glass, so the build is its own progress
 * bar. A miniature is one element for the renderer, however many blocks it has.
 */
final class BuildMartModel {

    /** Blocks along each side of a plot; layer 0 is the floor, which is always there. */
    static final int SIZE = 7;
    /** What the cells of a layout are written with: '.' is air, the others are places in the palette. */
    static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz!#$%*+,-:;?@^_|~";

    /** Half the width of a block, half the depth of its top and its height, in GUI pixels (whole ones at scale 2 and 4). */
    private static final float HALF = 3f, DEPTH = 1.5f, TALL = 3.5f;
    private static final long FALL_MS = 260;
    /** A missing block: a pane of pale mint, like the lines of a blueprint on the game's green. */
    private static final int GLASS = 0xE2FFF4;

    private static final Map<String, BuildMartModel> CACHE = new HashMap<>();
    private static Object models;
    private static BuildMartModel plain, plainGold;

    /**
     * @param glass    its colour while the block is missing: a clear pane, or 0 for shapes such as flowers that only
     *                 their own texture gives an outline
     * @param hiddenBy the cell whose full block would cover this face, or -1
     */
    private record Face(float[] xy, float[] uv, int rgb, int glass, int cell, int hiddenBy, float order) {}

    private final Face[] faces;
    /** Number of each cell among the blocks to place, or -1 for air and floor. */
    private final int[] slot;
    private final int blocks;

    private BuildMartModel(BlockState[] cells) {
        slot = new int[cells.length];
        int n = 0;
        for (int i = 0; i < cells.length; i++) slot[i] = i >= SIZE * SIZE && cells[i] != null ? n++ : -1;
        blocks = n;
        List<Face> all = new ArrayList<>();
        for (int i = 0; i < cells.length; i++) if (cells[i] != null) block(all, cells, i);
        all.sort(Comparator.comparingDouble(Face::order));
        faces = all.toArray(Face[]::new);
    }

    /**
     * The miniature for a layout from the server, made once. An unknown or broken layout gives a plain stack of planks,
     * which still shows how far the build is; a golden one whose looks are a secret gives a stack of gold.
     */
    static BuildMartModel of(String id, GameData.Bag layout) {
        // New block models mean a new texture atlas: every stored texture coordinate is stale.
        Object now = Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState());
        if (now != models) {
            models = now;
            plain = null;
            plainGold = null;
            CACHE.clear();
        }
        String cells = layout.s("c", "");
        if (cells.isEmpty()) return layout.b("au", false) ? plainGold() : plain();
        if (CACHE.size() > 200) CACHE.clear();
        return CACHE.computeIfAbsent(id + ' ' + cells, k -> read(layout.strings("p"), cells));
    }

    private static BuildMartModel plain() {
        if (plain == null) plain = stack(Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState());
        return plain;
    }

    private static BuildMartModel plainGold() {
        if (plainGold == null) plainGold = stack(Blocks.QUARTZ_BLOCK.defaultBlockState(), Blocks.GOLD_BLOCK.defaultBlockState());
        return plainGold;
    }

    private static BuildMartModel stack(BlockState floor, BlockState block) {
        BlockState[] cells = new BlockState[SIZE * SIZE * SIZE];
        Arrays.fill(cells, 0, SIZE * SIZE, floor);
        for (int y = 1; y <= 4; y++) for (int z = 1; z <= 5; z++) for (int x = 1; x <= 5; x++) cells[index(x, y, z)] = block;
        return new BuildMartModel(cells);
    }

    static int index(int x, int y, int z) {
        return (y * SIZE + z) * SIZE + x;
    }

    /** Runs such as {@code 12.3A}, bottom layer first, each layer row by row from the north-west. */
    private static BuildMartModel read(List<String> palette, String text) {
        BlockState[] states = new BlockState[palette.size()];
        for (int i = 0; i < states.length; i++) states[i] = state(palette.get(i));
        BlockState[] cells = new BlockState[SIZE * SIZE * SIZE];
        int at = 0, run = 0;
        for (int i = 0; i < text.length() && at < cells.length; i++) {
            char ch = text.charAt(i);
            if (ch >= '0' && ch <= '9') {
                run = Math.min(cells.length, run * 10 + ch - '0');
                continue;
            }
            int letter = LETTERS.indexOf(ch);
            BlockState state = letter >= 0 && letter < states.length ? states[letter] : null;
            for (int k = Math.max(1, run); k > 0 && at < cells.length; k--) cells[at++] = state;
            run = 0;
        }
        return new BuildMartModel(cells);
    }

    private static BlockState state(String text) {
        try {
            BlockState s = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, text, false).blockState();
            return s.isAir() ? null : s;
        } catch (CommandSyntaxException e) {
            return Blocks.STONE.defaultBlockState();
        }
    }

    /** How many blocks have to be placed. */
    int blocks() {
        return blocks;
    }

    // ---- making the faces ----

    private static void block(List<Face> out, BlockState[] cells, int cell) {
        BlockState state = cells[cell];
        int before = out.size();
        for (BlockModelPart part : Minecraft.getInstance().getBlockRenderer().getBlockModel(state).collectParts(RandomSource.create(cell))) {
            for (BakedQuad q : part.getQuads(null)) quad(out, q, state, cell, -1);
            for (Direction side : Direction.values()) {
                int next = neighbour(cell, side);
                boolean covered = next >= 0 && cells[next] != null && cells[next].isSolidRender();
                for (BakedQuad q : part.getQuads(side)) quad(out, q, state, cell, covered ? next : -1);
            }
        }
        // Chests, signs, heads and the like have no block model: their outline has to do.
        if (out.size() == before) box(out, state, cell);
    }

    private static int neighbour(int cell, Direction side) {
        int x = cell % SIZE + side.getStepX(), z = cell / SIZE % SIZE + side.getStepZ(), y = cell / SIZE / SIZE + side.getStepY();
        return x < 0 || y < 0 || z < 0 || x >= SIZE || y >= SIZE || z >= SIZE ? -1 : index(x, y, z);
    }

    private static void quad(List<Face> out, BakedQuad q, BlockState state, int cell, int hiddenBy) {
        float[] p = new float[12], uv = new float[8];
        for (int i = 0; i < 4; i++) {
            Vector3fc v = q.position(i);
            p[i * 3] = v.x();
            p[i * 3 + 1] = v.y();
            p[i * 3 + 2] = v.z();
            uv[i * 2] = UVPair.unpackU(q.packedUV(i));
            uv[i * 2 + 1] = UVPair.unpackV(q.packedUV(i));
        }
        int tint = Ink.WHITE;
        if (q.isTinted()) {
            int c = Minecraft.getInstance().getBlockColors().getColor(state, null, null, q.tintIndex());
            if (c != -1) tint = c & 0xFFFFFF;
        }
        face(out, p, uv, tint, state.canOcclude() || state.is(BlockTags.LEAVES), cell, hiddenBy);
    }

    private static void box(List<Face> out, BlockState state, int cell) {
        var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        AABB b = shape.isEmpty() ? new AABB(0.25, 0, 0.25, 0.75, 0.5, 0.75) : shape.bounds();
        TextureAtlasSprite s = Minecraft.getInstance().getBlockRenderer().getBlockModel(state).particleIcon();
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        float[] uv = {u0, v0, u0, v1, u1, v1, u1, v0};
        float x0 = (float) b.minX, y0 = (float) b.minY, z0 = (float) b.minZ;
        float x1 = (float) b.maxX, y1 = (float) b.maxY, z1 = (float) b.maxZ;
        face(out, new float[]{x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0}, uv, Ink.WHITE, true, cell, -1);
        face(out, new float[]{x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1}, uv, Ink.WHITE, true, cell, -1);
        face(out, new float[]{x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0}, uv, Ink.WHITE, true, cell, -1);
    }

    /** Projects one face of a block, or drops it when it looks away. */
    private static void face(List<Face> out, float[] p, float[] uv, int tint, boolean pane, int cell, int hiddenBy) {
        float ax = p[3] - p[0], ay = p[4] - p[1], az = p[5] - p[2];
        float bx = p[6] - p[0], by = p[7] - p[1], bz = p[8] - p[2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-5f || (nx + ny * 0.82f + nz) / len < 0.01f) return;

        int x = cell % SIZE, z = cell / SIZE % SIZE, y = cell / SIZE / SIZE;
        float[] xy = new float[8];
        float middle = 0f;
        for (int i = 0; i < 4; i++) {
            float px = x + p[i * 3], py = y + p[i * 3 + 1], pz = z + p[i * 3 + 2];
            xy[i * 2] = (px - pz) * HALF;
            xy[i * 2 + 1] = (px + pz) * DEPTH - py * TALL;
            middle += px + py + pz;
        }
        float area = (xy[2] - xy[0]) * (xy[5] - xy[1]) - (xy[4] - xy[0]) * (xy[3] - xy[1]);
        if (area > 0f) {
            swap(xy);
            swap(uv = uv.clone());
        }
        // The game's own light: tops full, the south side a little darker, the east side darkest.
        float light = (ny * ny + 0.78f * nz * nz + 0.6f * nx * nx) / (len * len);
        // Whole blocks from back to front, then the faces inside each block.
        float order = (x + y + z) * 100f + middle / 4f - (x + y + z);
        out.add(new Face(xy, uv, Ink.mix(0, tint, light), pane ? Ink.mix(0, GLASS, light) : 0, cell, hiddenBy, order));
    }

    /** Turns the winding round by exchanging the second and the last corner. */
    private static void swap(float[] v) {
        for (int i = 0; i < 2; i++) {
            float keep = v[2 + i];
            v[2 + i] = v[6 + i];
            v[6 + i] = keep;
        }
    }

    // ---- drawing ----

    /**
     * Draws the miniature with the middle of its floor's back corner at {@code x,y}: the floor reaches 21 px to both
     * sides and 21 px down, the tallest build 25 px up.
     *
     * @param placedAt when each block was placed, 0 while it is missing
     */
    void draw(GuiGraphics g, float x, float y, float alpha, long[] placedAt, long now, boolean still) {
        if (alpha <= 0.02f) return;
        // One number per block: 2 missing, otherwise how far it still is above its place, 0..1.
        float[] above = new float[blocks];
        for (int i = 0; i < blocks; i++) {
            long at = i < placedAt.length ? placedAt[i] : 0;
            float t = still ? 1f : Ink.clamp01((now - at) / (float) FALL_MS);
            above[i] = at == 0 ? 2f : 1f - t * t;
        }
        Matrix3x2f pose = new Matrix3x2f(g.pose()).translate(x, y);
        ScreenRectangle bounds = new ScreenRectangle(-22, -34, 44, 57).transformMaxBounds(pose);
        AbstractTexture atlas = Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
        TextureSetup texture = TextureSetup.singleTexture(atlas.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true));
        TextureAtlasSprite white = Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.WHITE_CONCRETE.defaultBlockState()).particleIcon();
        ((GuiGraphicsAccessor) g).crown$renderState().submitGuiElement(new Picture(this, pose, texture, above, alpha, white.getU(0.5f), white.getV(0.5f), bounds));
    }

    private record Picture(BuildMartModel model, Matrix3x2f pose, TextureSetup textureSetup, float[] above, float alpha,
                           float whiteU, float whiteV, ScreenRectangle bounds) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            for (Face f : model.faces) {
                float up = above(f.cell);
                float cover = f.hiddenBy < 0 ? 3f : above(f.hiddenBy);
                boolean missing = up > 1f;
                if (missing ? cover <= 2f : cover == 0f) continue;
                boolean pane = missing && f.glass != 0;
                int argb = pane ? Ink.a(alpha * 0.22f, f.glass) : Ink.a(alpha * (missing ? 0.4f : 1f - up * 0.6f), f.rgb);
                float lift = missing ? 0f : up * 9f;
                for (int i = 0; i < 8; i += 2) {
                    vc.addVertexWith2DPose(pose, f.xy[i], f.xy[i + 1] - lift).setUv(pane ? whiteU : f.uv[i], pane ? whiteV : f.uv[i + 1]).setColor(argb);
                }
            }
        }

        private float above(int cell) {
            int n = model.slot[cell];
            return n < 0 ? 0f : above[n];
        }

        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI_TEXTURED;
        }

        @Override
        public ScreenRectangle scissorArea() {
            return null;
        }
    }
}
