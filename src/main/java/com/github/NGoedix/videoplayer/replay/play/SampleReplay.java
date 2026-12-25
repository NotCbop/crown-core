package com.github.NGoedix.videoplayer.replay.play;

import com.github.NGoedix.videoplayer.replay.format.BlockPalette;
import com.github.NGoedix.videoplayer.replay.format.BlockTimeline;
import com.github.NGoedix.videoplayer.replay.format.EntityTrack;
import com.github.NGoedix.videoplayer.replay.format.Gear;
import com.github.NGoedix.videoplayer.replay.format.Replay;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Mark;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.TeamInfo;
import com.github.NGoedix.videoplayer.replay.format.Snapshot;
import com.github.NGoedix.videoplayer.replay.format.Track;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A made-up two-minute Sky Battle on a small island: eight players on two rings, one bridging, one gliding, one
 * swimming, a few fights, a wall that is built and blown up. Lets staff look at the replay player without a recording.
 */
final class SampleReplay {

    private static final int TICKS = 2400, RADIUS = 26;
    private static final String[] NAMES = {"Mapleleaf", "Tinfoil", "Quillfish", "Bramble", "Osprey", "Pancake", "Nightjar", "Saltbox"};
    private static final String[][] TEAMS = {{"red", "Red Rabbits"}, {"blue", "Blue Bats"}, {"lime", "Lime Llamas"}, {"yellow", "Yellow Yaks"}};
    private static final int[] RGB = {0xFF4B45, 0x4A7DFF, 0x94DB2F, 0xFFCE2E};
    private static final Block[] WOOL = {Blocks.RED_CONCRETE, Blocks.BLUE_CONCRETE, Blocks.LIME_CONCRETE, Blocks.YELLOW_CONCRETE};

    private final int cx, cy, cz;
    private final BlockPalette palette = new BlockPalette();
    private final Snapshot snapshot = new Snapshot(palette);
    private final BlockTimeline blocks = new BlockTimeline(palette);
    private final Map<Long, char[]> sections = new HashMap<>();
    private final ReplayHeader header = new ReplayHeader();
    private final List<EntityTrack> entities = new ArrayList<>();

    private SampleReplay(int x, int y, int z) {
        cx = x;
        cy = y;
        cz = z;
    }

    static Replay create() {
        return create(100, 80, -40);
    }

    /** @param y the ground the players walk on */
    static Replay create(int x, int y, int z) {
        return new SampleReplay(x, y, z).build();
    }

    private Replay build() {
        header.game = "skb";
        header.gameName = "Sky Battle";
        header.event = "Crown Championship";
        header.number = 3;
        header.of = 8;
        header.map = "Sample Isle";
        header.startedAt = System.currentTimeMillis();
        header.ticks = TICKS;
        header.originX = cx + 0.5;
        header.originY = cy;
        header.originZ = cz + 0.5;
        header.dimension = "minecraft:overworld";
        header.minY = -64;
        header.height = 384;
        for (int i = 0; i < TEAMS.length; i++) header.teams.add(new TeamInfo(TEAMS[i][0], TEAMS[i][1], RGB[i], 900 - 120L * i, i + 1));
        island();
        sections.forEach((key, cells) -> snapshot.put(SectionPos.x(key), SectionPos.y(key),
                SectionPos.z(key), cells, 0));
        wall();
        List<Track> tracks = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) {
            UUID id = UUID.nameUUIDFromBytes(("crown sample " + i).getBytes(StandardCharsets.UTF_8));
            header.actors.add(new Actor(i, id, NAMES[i], TEAMS[i / 2][0], RGB[i / 2]));
            tracks.add(track(i));
        }
        header.self = header.actors.get(0).id();
        arrows();
        header.marks.add(new Mark(0, Mark.START, -1, -1, ""));
        header.marks.add(new Mark(600, Mark.KILL, 3, 0, "Bramble was slain by Mapleleaf"));
        header.marks.add(new Mark(1500, Mark.KILL, 5, 2, "Pancake was shot by Quillfish"));
        header.marks.add(new Mark(TICKS - 1, Mark.END, -1, -1, ""));
        return new Replay(header, tracks, palette, blocks, snapshot, entities);
    }

    // ---- the island --------------------------------------------------------------------------------------------

    private void set(int x, int y, int z, BlockState state) {
        long key = SectionPos.asLong(x >> 4, y >> 4, z >> 4);
        sections.computeIfAbsent(key, k -> new char[4096])[Snapshot.index(x, y, z)] = (char) palette.id(state);
    }

    private void island() {
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > RADIUS) continue;
                int depth = (int) ((RADIUS - d) * 0.45) + 1;
                for (int y = 1; y <= depth; y++) set(cx + dx, cy - y, cz + dz, (y == 1 ? Blocks.GRASS_BLOCK : y < 4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState());
                if (d < 5) {
                    set(cx + dx, cy - 1, cz + dz, Blocks.WATER.defaultBlockState());
                    set(cx + dx, cy - 2, cz + dz, Blocks.WATER.defaultBlockState());
                    set(cx + dx, cy - 3, cz + dz, Blocks.PRISMARINE.defaultBlockState());
                }
            }
        }
        for (int team = 0; team < 4; team++) {
            double a = Math.PI / 2 * team + Math.PI / 4;
            int bx = cx + (int) (Math.cos(a) * 21), bz = cz + (int) (Math.sin(a) * 21);
            for (int h = 0; h < 6; h++) set(bx, cy + h, bz, Blocks.OAK_LOG.defaultBlockState());
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) set(bx + x, cy + 6, bz + z, WOOL[team].defaultBlockState());
            set(bx, cy + 7, bz, Blocks.GLOWSTONE.defaultBlockState());
            set(bx + 1, cy, bz, Blocks.CHEST.defaultBlockState());
        }
    }

    private void wall() {
        int stone = palette.id(Blocks.PURPLE_TERRACOTTA.defaultBlockState());
        for (int i = 0; i < 40; i++) blocks.add(200 + i * 8, cx - 5 + i % 10, cy + i / 10, cz - 9, 0, stone);
        for (int i = 0; i < 40; i++) if ((i * 7 + i / 10) % 10 < 7) blocks.add(1000, cx - 5 + i % 10, cy + i / 10, cz - 9, stone, 0);
    }

    // ---- the players -------------------------------------------------------------------------------------------

    private Track track(int i) {
        Track track = new Track(header.originX, header.originY, header.originZ);
        String[] armour = {"boots", "leggings", "chestplate", "helmet"};
        for (int s = 0; s < 4; s++) track.gear(0, 2 + s, new Gear("minecraft:" + (i % 2 == 0 ? "iron_" : "diamond_") + armour[s], false, ""));
        track.gear(0, 0, new Gear(i == 2 ? "minecraft:bow" : i == 6 ? "minecraft:lime_concrete" : "minecraft:iron_sword", i == 0, ""));
        if (i == 4) track.gear(0, 4, new Gear("minecraft:elytra", false, ""));
        double ring = i % 2 == 0 ? 9 : 15, pace = (i % 2 == 0 ? 0.24 : -0.26) / ring;
        float health = 20;
        for (int t = 0; t < TICKS; t++) {
            if (i == 3 && t > 640 && t < 760) {
                if (t == 641) track.gone(t);
                continue;
            }
            double a = Math.PI / 4 * i + t * pace, x = Math.cos(a) * ring, z = Math.sin(a) * ring, y = 0;
            int flags = Track.ON_GROUND | Track.SPRINT;
            boolean resting = (t + i * 90) % 400 > 340 && i != 4 && i != 7;
            if (i == 4) {
                double height = 14 + 6 * Math.sin(t * 0.03);
                x = Math.cos(a * 1.8) * 22;
                z = Math.sin(a * 1.8) * 22;
                y = height;
                flags = Track.GLIDE;
            } else if (i == 7) {
                x = Math.cos(a) * 3.2;
                z = Math.sin(a) * 3.2;
                y = -1.4;
                flags = Track.SWIM | Track.SPRINT;
            } else if (resting) {
                flags = Track.ON_GROUND | Track.SNEAK;
            } else if (t % 60 < 11 && i != 6) {
                double hop = t % 60 / 11.0;
                y = 4.6 * hop * (1 - hop);
                if (y > 0) flags &= ~Track.ON_GROUND;
            }
            float yaw = (float) Math.toDegrees(Math.atan2(z, x)) + (pace > 0 ? 0 : 180);
            float pitch = i == 4 ? (float) (-20 * Math.cos(t * 0.03)) : (float) (8 * Math.sin(t * 0.05 + i));
            float look = i == 4 || i == 7 ? 0 : (float) (25 * Math.sin(t * 0.04 + i * 2));
            if (i != 7 && t % 34 < 18 && t % 6 == 0) flags |= Track.SWING;
            if (i == 2 && t % 90 > 50) flags |= Track.USING;
            if ((t + i * 37) % 230 == 0) {
                flags |= Track.HURT;
                health = Math.max(4, health - 5);
            }
            if (t % 80 == 0) health = Math.min(20, health + 1);
            if (i == 5 && t % 500 > 420) flags |= Track.ON_FIRE;
            boolean dead = i == 3 && t >= 600 && t <= 640 || i == 5 && t >= 1500;
            if (dead) {
                flags = Track.DEAD | (t == 600 || t == 1500 ? Track.HURT : 0) | Track.ON_GROUND;
                health = 0;
                double stop = Math.PI / 4 * i + (i == 3 ? 600 : 1500) * pace;
                x = Math.cos(stop) * ring;
                z = Math.sin(stop) * ring;
                y = 0;
            } else if (health == 0) {
                health = 20;
            }
            track.add(t, header.originX + x, cy + y, header.originZ + z, Mth.wrapDegrees(yaw + look), pitch, Mth.wrapDegrees(yaw),
                    Mth.wrapDegrees(yaw + look), health, flags);
        }
        return track;
    }

    private void arrows() {
        for (int shot = 0; shot < 26; shot++) {
            int start = 91 + shot * 90;
            EntityTrack arrow = entity("minecraft:arrow", start);
            arrow.owner = 2;
            double a = shot * 0.9;
            for (int t = 0; t < 40; t++) {
                double along = Math.min(t, 22) * 0.9, up = 1.5 + Math.min(t, 22) * 0.34 - 0.0165 * Math.min(t, 22) * Math.min(t, 22);
                arrow.add(start + t, header.originX + Math.cos(a) * (along - 9), cy + Math.max(0.1, up), header.originZ + Math.sin(a) * (along - 9),
                        (float) Math.toDegrees(Math.atan2(Math.cos(a), Math.sin(a))), (float) (18 - Math.min(t, 22) * 1.8), 0, 0);
            }
            arrow.removeTick = start + 40;
        }
        EntityTrack tnt = entity("minecraft:tnt", 920);
        for (int t = 0; t < 80; t++) tnt.add(920 + t, header.originX, cy, header.originZ - 7, 0, 0, 0, Track.ON_GROUND);
        tnt.removeTick = 1000;
        EntityTrack drop = entity("minecraft:item", 0);
        drop.gear(0, 0, new Gear("minecraft:golden_apple", false, ""));
        drop.add(0, header.originX + 7, cy + 0.2, header.originZ, 0, 0, 0, Track.ON_GROUND);
        EntityTrack crown = entity("minecraft:item_display", 0);
        crown.gear(0, 0, new Gear("minecraft:gold_block", false, ""));
        crown.itemContext = "fixed";
        crown.add(0, header.originX, cy + 4, header.originZ, 0, 0, 0, 0);
        for (int t = 0; t < TICKS; t += 2) {
            float half = t * 0.02f;
            crown.transform(t, new float[]{0, 0, 0, 0, Mth.sin(half), 0, Mth.cos(half), 1.5f, 1.5f, 1.5f, 0, 0, 0, 1});
        }
    }

    private EntityTrack entity(String type, int tick) {
        EntityTrack track = new EntityTrack(type, tick, header.originX, header.originY, header.originZ);
        entities.add(track);
        return track;
    }
}
