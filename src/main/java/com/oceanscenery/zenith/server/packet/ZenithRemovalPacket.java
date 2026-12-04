package com.oceanscenery.zenith.server.packet;

import com.oceanscenery.zenith.TheZenithMod;
import com.oceanscenery.zenith.client.ZenithClientPacketHandler;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

public record ZenithRemovalPacket(int id, UUID uuid) implements CustomPacketPayload {
    public static final ResourceLocation ID = TheZenithMod.loc("zenith_removal");
    public static final Type<ZenithRemovalPacket> TYPE = new Type<>(ID);
    public static final StreamCodec<ByteBuf, ZenithRemovalPacket> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.INT, ZenithRemovalPacket::id,
        UUIDUtil.STREAM_CODEC, ZenithRemovalPacket::uuid,
        ZenithRemovalPacket::new
    );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(final ZenithRemovalPacket packet, final IPayloadContext context) {
        ZenithClientPacketHandler.performRemoval(packet, context);
    }
}
