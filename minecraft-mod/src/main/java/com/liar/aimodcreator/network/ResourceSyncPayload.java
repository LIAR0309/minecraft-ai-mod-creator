package com.liar.aimodcreator.network;

import com.liar.aimodcreator.item.GeneratedItems;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ResourceSyncPayload(String itemId, boolean remove, byte[] texture)
        implements CustomPacketPayload {
    public static final Type<ResourceSyncPayload> TYPE =
            new Type<>(GeneratedItems.id("resource_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ResourceSyncPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.stringUtf8(48), ResourceSyncPayload::itemId,
                    ByteBufCodecs.BOOL, ResourceSyncPayload::remove,
                    ByteBufCodecs.byteArray(1_048_576), ResourceSyncPayload::texture,
                    ResourceSyncPayload::new
            );

    @Override
    public Type<ResourceSyncPayload> type() {
        return TYPE;
    }
}
