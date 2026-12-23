package com.drehverschluss.gearscope.network;

import com.drehverschluss.gearscope.Gearscope;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/**
 * Client to server: use the coin purse of Numismatic Overhaul while the Gearscope menu is open (the mod's own packet only
 * works with the vanilla inventory open). Registered as optional, so versions without it still connect.
 *
 * @param amount in bronze, only used by {@link Action#EXTRACT}
 */
public record PurseActionPayload(Action action, long amount) implements CustomPacketPayload {
    public enum Action {
        /** Put all coins and money bags from the inventory into the purse. */
        STORE_ALL,
        /** Take {@code amount} out as coins. */
        EXTRACT,
        /** Take everything out. */
        EXTRACT_ALL
    }

    public static final Type<PurseActionPayload> TYPE = new Type<>(Gearscope.id("purse_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PurseActionPayload> STREAM_CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(Action.class), PurseActionPayload::action,
            ByteBufCodecs.VAR_LONG, PurseActionPayload::amount,
            PurseActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
