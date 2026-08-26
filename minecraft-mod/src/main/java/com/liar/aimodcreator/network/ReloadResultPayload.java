package com.liar.aimodcreator.network;

import com.liar.aimodcreator.item.GeneratedItems;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ReloadResultPayload(String requestId, boolean success, String message)
        implements CustomPacketPayload {
    public static final Type<ReloadResultPayload> TYPE =
            new Type<>(GeneratedItems.id("reload_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ReloadResultPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(80), ReloadResultPayload::requestId,
                    ByteBufCodecs.BOOL, ReloadResultPayload::success,
                    ByteBufCodecs.stringUtf8(300), ReloadResultPayload::message,
                    ReloadResultPayload::new
            );

    @Override
    public Type<ReloadResultPayload> type() {
        return TYPE;
    }
}
