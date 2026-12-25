package com.github.NGoedix.videoplayer.replay.record;

import com.github.NGoedix.videoplayer.killfeed.KillEntry;
import com.github.NGoedix.videoplayer.killfeed.KillFeed;
import com.github.NGoedix.videoplayer.killfeed.PlayerRef;
import com.github.NGoedix.videoplayer.replay.format.Gear;
import com.github.NGoedix.videoplayer.replay.format.Replay;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Mark;
import com.github.NGoedix.videoplayer.replay.format.Track;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** One game while it is being recorded: what this client sees, once per tick. Client thread only. */
final class Recording {

    private static final int MAX_MARKS = 4000;
    /** The kill feed, the chat and the server's state may all report one death; within this many ticks it is the same one. */
    private static final int SAME_DEATH = 60;

    private static final class Actor {
        final int index;
        final UUID id;
        final String name;
        final Track track;
        final ItemStack[] items = new ItemStack[EntityRecorder.SLOTS.length];
        String team = "";
        int rgb = 0xFFFFFF;
        String skin = "", signature = "";
        int seen = -1, hurt, swing, lastKill = -SAME_DEATH;
        boolean swinging;

        Actor(int index, UUID id, String name, Track track) {
            this.index = index;
            this.id = id;
            this.name = name;
            this.track = track;
            Arrays.fill(items, ItemStack.EMPTY);
        }
    }

    final String game;
    /** Started by hand: only a hand (or leaving) stops it. */
    final boolean manual;
    /** The game itself has begun, so a change of world from here on is part of it. */
    boolean live;
    /** The world the game is in right now; every round may have its own copy of the map. */
    private ResourceKey<Level> dimension;
    private int tick;
    private boolean away;
    private final ReplayHeader header = new ReplayHeader();
    private final List<Actor> actors = new ArrayList<>();
    private final Map<UUID, Actor> byId = new HashMap<>();
    private final ArenaRecorder arena;
    private final EntityRecorder entities;
    private List<PlayerRef> knownKills;

    Recording(Minecraft mc, String gameId, boolean manual, int radius, long maxBytes) {
        ClientLevel level = mc.level;
        this.game = gameId;
        this.manual = manual;
        dimension = level.dimension();
        header.game = gameId;
        header.gameName = Games.name(gameId).isEmpty() ? "Recording" : Games.name(gameId);
        header.startedAt = System.currentTimeMillis();
        header.originX = mc.player.getX();
        header.originY = mc.player.getY();
        header.originZ = mc.player.getZ();
        header.dimension = dimension.identifier().toString();
        header.minY = level.getMinY();
        header.height = level.getHeight();
        header.self = mc.player.getUUID();
        header.dataVersion = SharedConstants.getCurrentVersion().dataVersion().version();
        header.modVersion = FabricLoader.getInstance().getModContainer("videoplayer")
                .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("");
        arena = new ArenaRecorder(radius, maxBytes);
        entities = new EntityRecorder(header.originX, header.originY, header.originZ, this::indexOf);
        knownKills = KillFeed.entries().stream().map(k -> k.victim).toList();
        describe();
    }

    /**
     * Resource keys are one object per name, also across worlds that were left and entered again. Rounds are played in
     * numbered copies of one map (skb1, skb2, skb3): the same arena, put back in order for the next round.
     */
    boolean in(ClientLevel level) {
        ResourceKey<Level> here = level.dimension();
        if (here == dimension) return true;
        if (!map(here).equals(map(dimension))) return false;
        dimension = here;
        return true;
    }

    private static String map(ResourceKey<Level> world) {
        String name = world.identifier().toString();
        int end = name.length();
        while (Character.isDigit(name.charAt(end - 1))) end--;
        return name.substring(0, end);
    }

    int ticks() {
        return tick;
    }

    void block(ClientLevel level, BlockPos pos, BlockState was, BlockState now) {
        if (in(level)) arena.block(pos, was, now);
    }

    void chunk(ClientLevel level, ChunkPos pos) {
        if (in(level)) arena.chunk(pos);
    }

    void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (!in(level)) {
            // Elsewhere for a moment (a lobby, a dome). The clock runs on; the arena waits.
            if (!away) entities.close(tick);
            away = true;
            for (Actor a : actors) a.track.gone(tick);
        } else {
            away = false;
            HolderLookup.Provider registries = level.registryAccess();
            for (AbstractClientPlayer p : level.players()) sample(mc, p, registries);
            for (Actor a : actors) if (a.seen != tick) a.track.gone(tick);
            entities.tick(level, tick);
            arena.tick(level, tick, mc.player.chunkPosition().x, mc.player.chunkPosition().z, !ReplayPlayer.active());
        }
        kills();
        if (tick % 20 == 0) describe();
        tick++;
    }

    // ---- players ----

    private void sample(Minecraft mc, AbstractClientPlayer p, HolderLookup.Provider registries) {
        // Version 2 ids are the server's puppets, negative entity ids are ghosts of our own.
        if (p.getUUID().version() == 2 || p.getId() < 0) return;
        Actor a = byId.get(p.getUUID());
        if (a == null) {
            if (p.isSpectator() && CrownState.player(p.getUUID()) == null && p != mc.player) return;
            a = add(p.getUUID(), p.getGameProfile().name());
            dress(mc, a);
        }
        int flags = 0;
        if (p.isCrouching()) flags |= Track.SNEAK;
        if (p.isSprinting()) flags |= Track.SPRINT;
        if (p.isVisuallySwimming()) flags |= Track.SWIM;
        if (p.isFallFlying()) flags |= Track.GLIDE;
        if (p.onGround()) flags |= Track.ON_GROUND;
        if (p.isInvisible()) flags |= Track.INVISIBLE;
        if (p.isOnFire()) flags |= Track.ON_FIRE;
        if (p.isDeadOrDying()) flags |= Track.DEAD;
        if (p.isPassenger()) flags |= Track.RIDING;
        if (p.isSpectator()) flags |= Track.SPECTATOR;
        if (p.isCurrentlyGlowing()) flags |= Track.GLOWING;
        if (p.hurtTime > a.hurt) flags |= Track.HURT;
        if (p.isUsingItem()) flags |= p.getUsedItemHand() == InteractionHand.OFF_HAND ? Track.USING | Track.OFFHAND : Track.USING;
        // A new swing starts the count over, also in the middle of the last one.
        if (p.swinging && (!a.swinging || p.swingTime < a.swing)) flags |= Track.SWING;
        if (p.swinging && p.swingingArm == InteractionHand.OFF_HAND) flags |= Track.OFFHAND;
        a.hurt = p.hurtTime;
        a.swinging = p.swinging;
        a.swing = p.swingTime;
        a.seen = tick;
        a.track.add(tick, p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.yBodyRot, p.yHeadRot, p.getHealth(), flags);
        for (int i = 0; i < a.items.length; i++) {
            ItemStack now = p.getItemBySlot(EntityRecorder.SLOTS[i]);
            if (Gear.looksSame(a.items[i], now)) continue;
            a.items[i] = now.copy();
            a.track.gear(tick, i, Gear.of(now, registries));
        }
    }

    private Actor add(UUID id, String name) {
        Actor a = new Actor(actors.size(), id, name, new Track(header.originX, header.originY, header.originZ));
        actors.add(a);
        byId.put(id, a);
        return a;
    }

    /** Team, colour and skin; asked again now and then because they may arrive after the player does. */
    private static void dress(Minecraft mc, Actor a) {
        CrownState.Player known = CrownState.player(a.id);
        CrownState.Team team = known == null ? null : known.teamInfo();
        PlayerInfo info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(a.id);
        if (team != null) {
            a.team = team.id();
            a.rgb = team.rgb();
        } else if (a.team.isEmpty() && info != null) {
            PlayerTeam t = info.getTeam();
            ChatFormatting color = t == null ? null : t.getColor();
            if (color != null && color.getColor() != null) a.rgb = color.getColor();
        }
        if (!a.skin.isEmpty()) return;
        GameProfile profile = info != null ? info.getProfile()
                : mc.player != null && mc.player.getUUID().equals(a.id) ? mc.player.getGameProfile() : null;
        if (profile == null) return;
        for (Property p : profile.properties().get("textures")) {
            a.skin = p.value();
            a.signature = p.signature() == null ? "" : p.signature();
        }
    }

    private int indexOf(Entity e) {
        return e instanceof Player ? index(e.getUUID()) : -1;
    }

    private int index(UUID id) {
        Actor a = byId.get(id);
        return a == null ? -1 : a.index;
    }

    private Actor named(String name) {
        for (Actor a : actors) if (a.name.equalsIgnoreCase(name)) return a;
        return null;
    }

    // ---- what happened ----

    void mark(String kind, int actor, int other, String text) {
        if (header.marks.size() < MAX_MARKS) header.marks.add(new Mark(tick, kind, actor, other, text));
    }

    void moment(UUID player, String text) {
        mark(Mark.MOMENT, player == null ? -1 : index(player), -1, text);
    }

    /** The feed has no listeners, so its list is looked at every tick; an entry keeps its victim object for life. */
    private void kills() {
        List<KillEntry> now = KillFeed.entries();
        if (now.isEmpty() && knownKills.isEmpty()) return;
        List<PlayerRef> victims = new ArrayList<>(now.size());
        for (KillEntry k : now) {
            victims.add(k.victim);
            boolean known = false;
            for (PlayerRef v : knownKills) known |= v == k.victim;
            if (known) continue;
            Actor killer = k.attacker == null ? null : named(k.attacker.name);
            kill(named(k.victim.name), killer, k.method.name().toLowerCase(Locale.ROOT));
        }
        knownKills = victims;
    }

    private void kill(Actor victim, Actor killer, String how) {
        if (victim == null || tick - victim.lastKill < SAME_DEATH) return;
        victim.lastKill = tick;
        mark(Mark.KILL, victim.index, killer == null ? -1 : killer.index, how);
    }

    /** Who is out, and kills the feed did not show (it may be switched off). */
    void players(Map<UUID, CrownState.Player> was, Map<UUID, CrownState.Player> now) {
        Actor victim = null, killer = null;
        int victims = 0, killers = 0;
        for (CrownState.Player p : now.values()) {
            CrownState.Player before = was.get(p.id());
            if (before == null) continue;
            Actor a = byId.get(p.id());
            if (a == null) continue;
            if (p.deaths() > before.deaths()) {
                victim = a;
                victims++;
            }
            if (p.kills() > before.kills()) {
                killer = a;
                killers++;
            }
            if (before.status() == CrownState.Status.ALIVE && p.status() == CrownState.Status.OUT) mark(Mark.OUT, a.index, -1, "");
        }
        if (victims == 1 && killers == 1) kill(victim, killer, "");
    }

    // ---- the header ----

    /** Kept fresh while recording: by the time it ends the server may already have cleared its state. */
    void describe() {
        Minecraft mc = Minecraft.getInstance();
        for (Actor a : actors) dress(mc, a);
        CrownState.Event e = CrownState.event();
        if (!e.phase().inGame() || !(manual && game.isEmpty()) && !Recorder.gameOf(e).equals(game)) return;
        header.event = e.name();
        header.number = e.num();
        header.of = e.of();
        if (!e.map().isEmpty()) header.map = e.map();
        List<ReplayHeader.TeamInfo> teams = new ArrayList<>();
        for (CrownState.Team t : CrownState.teamsByGame()) {
            teams.add(new ReplayHeader.TeamInfo(t.id(), t.name(), t.rgb(), e.hold() ? 0 : t.game(), e.hold() ? 0 : t.gamePlace()));
        }
        if (!teams.isEmpty()) header.teams = teams;
        CrownState.Team mine = CrownState.myTeam();
        boolean scored = CrownState.teams().stream().anyMatch(t -> t.game() > 0);
        if (mine != null) header.myPlace = e.hold() || !scored ? 0 : mine.gamePlace();
    }

    /** The server's own word on the result beats what was worked out from coins. */
    void place(int place) {
        header.myPlace = place;
    }

    // ---- the end ----

    CompletableFuture<Replay> finish() {
        entities.close(tick);
        header.ticks = tick;
        header.marks.add(new Mark(tick - 1, Mark.END, -1, -1, ""));
        header.actors.clear();
        List<Track> tracks = new ArrayList<>();
        for (Actor a : actors) {
            header.actors.add(new ReplayHeader.Actor(a.index, a.id, a.name, a.team, a.rgb, a.skin, a.signature));
            tracks.add(a.track);
        }
        return arena.finish(tick - 1)
                .thenApply(r -> new Replay(header, tracks, r.palette(), r.blocks(), r.snapshot(), entities.tracks()));
    }

    void discard() {
        arena.discard();
    }
}
