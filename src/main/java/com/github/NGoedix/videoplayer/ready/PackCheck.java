package com.github.NGoedix.videoplayer.ready;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.packlog.PackFailureReporter;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Is the event's resource pack in use, and does another pack cover its files? Minecraft puts a server's pack on top,
 * but mods that sort packs or force their own can get above it, and then icons turn into boxes.
 */
final class PackCheck {

    enum State { LOADED, LOADING, NOT_DOWNLOADED, NOT_LOADED, MISSING }

    /** What looks wrong when another pack wins, the worst first. */
    enum Area {
        LETTERING("Team icons and game titles will look wrong."),
        PICTURES("Some of the event's pictures will look wrong."),
        INTERFACE("Parts of the hotbar and the menus will look wrong."),
        EFFECTS("Outlines and special effects will look wrong.");

        final String effect;

        Area(String effect) {
            this.effect = effect;
        }

        /** Without its lettering the event cannot be read; the rest is only ugly. */
        boolean serious() {
            return this == LETTERING || this == PICTURES;
        }
    }

    record Cover(String pack, Area area) {}

    record Result(State state, List<Cover> covers) {
        static Result of(State state) {
            return new Result(state, List.of());
        }
    }

    private record Watched(String namespace, String folder, Area area) {}

    private static final List<Watched> WATCHED = List.of(
            new Watched("mcc", "font", Area.LETTERING), new Watched("trident", "font", Area.LETTERING),
            new Watched("mcc", "textures/_fonts", Area.PICTURES), new Watched("trident", "textures", Area.PICTURES),
            new Watched("minecraft", "textures/gui", Area.INTERFACE), new Watched("minecraft", "shaders", Area.EFFECTS));

    private static final Identifier ICONS = Identifier.fromNamespaceAndPath("mcc", "font/icon.json");

    private PackCheck() {}

    /** Reads only the lists of files of packs that are already loaded. Slow enough to belong on a worker. */
    static Result run(ResourceManager manager) {
        try {
            PackResources event = eventPack(manager);
            if (event == null) return Result.of(missing());
            return new Result(State.LOADED, covers(manager, event));
        } catch (RuntimeException e) {
            // The packs were reloaded under our feet; the reload asks for a new check anyway.
            Reference.LOGGER.debug("The pack check was interrupted", e);
            return Result.of(State.LOADING);
        }
    }

    /** The server's pack if it has Crown's lettering, or a copy the player installed. */
    private static PackResources eventPack(ResourceManager manager) {
        PackResources copy = null;
        for (Resource r : manager.getResourceStack(ICONS)) {
            if (r.source().location().source() == PackSource.SERVER) return r.source();
            copy = r.source();
        }
        return copy;
    }

    private static State missing() {
        ServerboundResourcePackPacket.Action last = PackFailureReporter.lastStatus();
        if (last == null) return State.MISSING;
        return switch (last) {
            case ACCEPTED, DOWNLOADED -> State.LOADING;
            case FAILED_DOWNLOAD, INVALID_URL -> State.NOT_DOWNLOADED;
            case FAILED_RELOAD -> State.NOT_LOADED;
            default -> State.MISSING;
        };
    }

    private static List<Cover> covers(ResourceManager manager, PackResources event) {
        Map<String, Area> worst = new LinkedHashMap<>();
        for (Watched w : WATCHED) {
            event.listResources(PackType.CLIENT_RESOURCES, w.namespace(), w.folder(), (id, stream) -> manager.getResource(id).ifPresent(top -> {
                if (top.source() == event || top.source().location().source() == PackSource.SERVER) return;
                worst.merge(top.source().location().title().getString(), w.area(), (a, b) -> a.compareTo(b) <= 0 ? a : b);
            }));
        }
        List<Cover> out = new ArrayList<>();
        worst.forEach((pack, area) -> out.add(new Cover(pack, area)));
        return out;
    }
}
