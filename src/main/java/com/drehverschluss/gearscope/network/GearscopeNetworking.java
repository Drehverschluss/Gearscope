package com.drehverschluss.gearscope.network;

import com.drehverschluss.gearscope.menu.GearscopeMenu;
import com.drehverschluss.gearscope.menu.GearscopeMenuOpener;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Payload registration and handling.
 */
public final class GearscopeNetworking {
    private static final String PROTOCOL_VERSION = "3";

    // Set by the client, so this class never refers to client classes.
    private static volatile Consumer<DamageReductionResponsePayload> damageReductionReceiver = payload -> {
    };

    private GearscopeNetworking() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);
        registrar.playToServer(OpenGearscopePayload.TYPE, OpenGearscopePayload.STREAM_CODEC,
                GearscopeNetworking::handleOpenGearscope);
        registrar.playToServer(AccessoryQuickMoveOrderPayload.TYPE, AccessoryQuickMoveOrderPayload.STREAM_CODEC,
                GearscopeNetworking::handleAccessoryQuickMoveOrder);
        registrar.playToServer(DamageReductionRequestPayload.TYPE, DamageReductionRequestPayload.STREAM_CODEC,
                GearscopeNetworking::handleDamageReductionRequest);
        registrar.playToClient(DamageReductionResponsePayload.TYPE, DamageReductionResponsePayload.STREAM_CODEC,
                (payload, context) -> damageReductionReceiver.accept(payload));
        // Since 0.6.0, optional: older versions with the same protocol can still connect. The client only offers the
        // purse when the server knows this payload.
        registrar.optional().playToServer(PurseActionPayload.TYPE, PurseActionPayload.STREAM_CODEC,
                GearscopeNetworking::handlePurseAction);
    }

    public static void setDamageReductionReceiver(Consumer<DamageReductionResponsePayload> receiver) {
        damageReductionReceiver = receiver;
    }

    private static void handleDamageReductionRequest(DamageReductionRequestPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer serverPlayer) {
            DamageReductionResponder.handle(payload, serverPlayer);
        }
    }

    private static void handlePurseAction(PurseActionPayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer serverPlayer) {
            PurseActionHandler.handle(payload, serverPlayer);
        }
    }

    private static void handleOpenGearscope(OpenGearscopePayload payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer serverPlayer) {
            GearscopeMenuOpener.open(serverPlayer);
        }
    }

    private static void handleAccessoryQuickMoveOrder(AccessoryQuickMoveOrderPayload payload, IPayloadContext context) {
        if (context.player().containerMenu instanceof GearscopeMenu menu && menu.containerId == payload.containerId()) {
            menu.setAccessoryQuickMoveOrder(payload.slotOrder());
        }
    }
}
