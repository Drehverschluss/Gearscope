package com.drehverschluss.gearscope.network;

import com.drehverschluss.gearscope.Gearscope;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server to client: the answer to a {@link DamageReductionRequestPayload}; unknown damage types and attributes are left out. */
public record DamageReductionResponsePayload(int id, List<Answer> answers, List<AttributeValue> attributes) implements CustomPacketPayload {
    /**
     * @param points           protection points against this damage type (enchantments, plus what mods add); 0 if it ignores them
     * @param maxPoints        points from which on more have no effect, if {@code points} is above that; otherwise 0
     * @param protectionFactor damage factor of the points
     * @param armorFactors     damage factor of the armor per requested hit; 1 if the damage type bypasses armor
     */
    public record Answer(ResourceLocation damageType, float points, int maxPoints, float protectionFactor, List<Float> armorFactors) {
        static final StreamCodec<RegistryFriendlyByteBuf, Answer> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Answer::damageType,
                ByteBufCodecs.FLOAT, Answer::points,
                ByteBufCodecs.VAR_INT, Answer::maxPoints,
                ByteBufCodecs.FLOAT, Answer::protectionFactor,
                ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list(DamageReductionRequestPayload.MAX_HITS)), Answer::armorFactors,
                Answer::new);
    }

    public record AttributeValue(ResourceLocation attribute, double value) {
        static final StreamCodec<RegistryFriendlyByteBuf, AttributeValue> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, AttributeValue::attribute,
                ByteBufCodecs.DOUBLE, AttributeValue::value,
                AttributeValue::new);
    }

    public static final Type<DamageReductionResponsePayload> TYPE = new Type<>(Gearscope.id("damage_reduction_response"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DamageReductionResponsePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DamageReductionResponsePayload::id,
            Answer.STREAM_CODEC.apply(ByteBufCodecs.list(DamageReductionRequestPayload.MAX_QUERIES)), DamageReductionResponsePayload::answers,
            AttributeValue.STREAM_CODEC.apply(ByteBufCodecs.list(DamageReductionRequestPayload.MAX_ATTRIBUTES)),
            DamageReductionResponsePayload::attributes,
            DamageReductionResponsePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
