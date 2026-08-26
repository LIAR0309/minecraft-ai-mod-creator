package com.liar.aimodcreator.network;

import com.liar.aimodcreator.item.GeneratedItems;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record GeneratedTexturePayload(String requestId, String itemId, byte[] texture)
        implements CustomPacketPayload {
    public static final Type<GeneratedTexturePayload> TYPE =
            new Type<>(GeneratedItems.id("generated_texture"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GeneratedTexturePayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(80), GeneratedTexturePayload::requestId,
                    ByteBufCodecs.stringUtf8(48), GeneratedTexturePayload::itemId,
                    ByteBufCodecs.byteArray(1_048_576), GeneratedTexturePayload::texture,
                    GeneratedTexturePayload::new
            );

    @Override
    public Type<GeneratedTexturePayload> type() {
        return TYPE;
    }
}
