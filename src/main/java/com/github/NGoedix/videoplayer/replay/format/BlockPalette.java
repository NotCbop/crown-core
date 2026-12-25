package com.github.NGoedix.videoplayer.replay.format;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The block states a replay uses, by small numbers of its own. In the file they are written out
 * ("minecraft:oak_stairs[facing=north,...]"), because the game's own numbers change with every version. Id 0 is air.
 */
public final class BlockPalette {

    /** Ids are kept in 16 bits. The game itself has fewer states than this. */
    static final int MAX = 0xFFFF;

    private final List<BlockState> states = new ArrayList<>();
    private final Map<BlockState, Integer> ids = new IdentityHashMap<>();

    public BlockPalette() {
        id(Blocks.AIR.defaultBlockState());
    }

    public int size() {
        return states.size();
    }

    public int id(BlockState state) {
        Integer id = ids.get(state);
        if (id != null) return id;
        if (states.size() >= MAX) return 0;
        ids.put(state, states.size());
        states.add(state);
        return states.size() - 1;
    }

    public BlockState state(int id) {
        return states.get(id);
    }

    void write(Bytes out) {
        out.varint(states.size());
        for (BlockState s : states) out.text(BlockStateParser.serialize(s));
    }

    /** Keeps the file's numbering even when two old states are the same one today. */
    static BlockPalette read(Bytes in) throws IOException {
        BlockPalette p = new BlockPalette();
        p.states.clear();
        p.ids.clear();
        int n = in.count(1);
        if (n > MAX) throw new IOException("Broken block list in replay");
        for (int i = 0; i < n; i++) {
            BlockState s = parse(in.text());
            p.states.add(s);
            p.ids.putIfAbsent(s, i);
        }
        return p;
    }

    /** A state another version wrote: its block without the unknown details, or air when the block is gone. */
    static BlockState parse(String text) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, text, false).blockState();
        } catch (CommandSyntaxException e) {
            int bracket = text.indexOf('[');
            Identifier id = Identifier.tryParse(bracket < 0 ? text : text.substring(0, bracket));
            return (id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.getOptional(id).orElse(Blocks.AIR)).defaultBlockState();
        }
    }

    int check(int id) throws IOException {
        if (id < 0 || id >= states.size()) throw new IOException("Broken block in replay");
        return id;
    }
}
