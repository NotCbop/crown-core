package com.github.NGoedix.videoplayer.cutscene;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.nio.charset.StandardCharsets;

/**
 * {@code crown:cutscene}, server to client only: one JSON object as plain UTF-8, sent by {@code cutscenes/editor.sk}.
 * The client announcing this channel is also how the script knows that the player has the mod's editor.
 */
public record CutsceneMessage(String json) implements CustomPacketPayload {

    public static final Type<CutsceneMessage> TYPE = new Type<>(Identifier.fromNamespaceAndPath("crown", "cutscene"));

    public static void register() {
        PayloadTypeRegistry.playS2C().register(TYPE, StreamCodec.of(
                (FriendlyByteBuf buf, CutsceneMessage msg) -> buf.writeBytes(msg.json.getBytes(StandardCharsets.UTF_8)),
                buf -> {
                    byte[] bytes = new byte[buf.readableBytes()];
                    buf.readBytes(bytes);
                    return new CutsceneMessage(new String(bytes, StandardCharsets.UTF_8));
                }));
    }

    @Override
    public Type<CutsceneMessage> type() {
        return TYPE;
    }
}
