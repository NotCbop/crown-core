package com.github.NGoedix.videoplayer.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** crown:arrows_v1. Client sends only a correlation number, never position or hit data. */
public record ArrowMessage(int sequence, int entityId, int soundX, int soundY, int soundZ)
        implements CustomPacketPayload {
    public static final Type<ArrowMessage> TYPE = new Type<>(Identifier.fromNamespaceAndPath("crown", "arrows_v1"));

    public static ArrowMessage release(int sequence) {
        return new ArrowMessage(sequence, 0, 0, 0, 0);
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(TYPE, StreamCodec.of(
                (FriendlyByteBuf buf, ArrowMessage msg) -> buf.writeInt(msg.sequence),
                buf -> release(buf.readInt())));
        PayloadTypeRegistry.playS2C().register(TYPE, StreamCodec.of(
                (FriendlyByteBuf buf, ArrowMessage msg) -> buf.writeInt(msg.sequence).writeInt(msg.entityId)
                        .writeInt(msg.soundX).writeInt(msg.soundY).writeInt(msg.soundZ),
                buf -> new ArrowMessage(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt())));
    }

    @Override public Type<ArrowMessage> type() { return TYPE; }
}
