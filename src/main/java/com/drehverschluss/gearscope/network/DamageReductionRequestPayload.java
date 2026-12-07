package com.drehverschluss.gearscope.network;

import com.drehverschluss.gearscope.Gearscope;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client to server, while the resistance display is visible: what the client cannot compute itself (protection
 * enchantments, the server's armor formula, attributes that are not synced).
 *
 * @param id         repeated in the answer
 * @param queries    one per damage type
 * @param attributes attributes of the player to send back
 */
public record DamageReductionRequestPayload(int id, List<Query> queries, List<ResourceLocation> attributes) implements CustomPacketPayload {
    public static final int MAX_QUERIES = 128;
    public static final int MAX_HITS = 5;
    public static final int MAX_ATTRIBUTES = 16;

    /** @param hits damage as it arrives at the armor, i.e. after everything that reduces it before */
    public record Query(ResourceLocation damageType, List<Float> hits) {
        static final StreamCodec<RegistryFriendlyByteBuf, Query> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Query::damageType,
                ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list(MAX_HITS)), Query::hits,
                Query::new);
    }

    public static final Type<DamageReductionRequestPayload> TYPE = new Type<>(Gearscope.id("damage_reduction_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DamageReductionRequestPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DamageReductionRequestPayload::id,
            Query.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_QUERIES)), DamageReductionRequestPayload::queries,
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_ATTRIBUTES)), DamageReductionRequestPayload::attributes,
            DamageReductionRequestPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
