package com.drehverschluss.gearscope.client.resistances;

import com.drehverschluss.gearscope.network.DamageReductionRequestPayload;
import com.drehverschluss.gearscope.network.DamageReductionResponsePayload;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The part of the resistance display only the server can compute (protection points, armor, attributes that are not
 * synced): when it is asked for and the last answer. A request belongs to the signature (see {@link Resistances}) it
 * was made for; until it is answered the display keeps its old values, at most {@link #MAX_WAIT_TICKS}.
 */
final class ServerReductions {
    private static final int MIN_INTERVAL_TICKS = 5;
    // Protection can depend on anything (enchantment conditions such as place or health), so ask again regularly.
    private static final int REFRESH_TICKS = 20;
    private static final int MAX_WAIT_TICKS = 20;

    private static Map<ResourceLocation, DamageReductionResponsePayload.Answer> answers = Map.of();
    private static Map<ResourceLocation, Double> attributes = Map.of();
    private static boolean answered;
    private static long answeredSignature;
    // Bumped when an answer differs from the one before.
    private static int version;
    private static int requestId;
    private static long requestedSignature;
    private static int ticksSinceRequest = REFRESH_TICKS;
    private static int waitTicks;

    private ServerReductions() {
    }

    static void reset() {
        answers = Map.of();
        attributes = Map.of();
        answered = false;
        version++;
        // Answers still on their way are ignored.
        requestId++;
        ticksSinceRequest = REFRESH_TICKS;
        waitTicks = 0;
    }

    /** Once per tick while the display is visible. */
    static void tick(long signature, IntFunction<DamageReductionRequestPayload> request) {
        ticksSinceRequest++;
        waitTicks = isCurrent(signature) ? 0 : Math.min(waitTicks + 1, MAX_WAIT_TICKS);
        boolean changed = signature != requestedSignature;
        if (ticksSinceRequest >= (changed ? MIN_INTERVAL_TICKS : REFRESH_TICKS)) {
            ticksSinceRequest = 0;
            requestedSignature = signature;
            PacketDistributor.sendToServer(request.apply(++requestId));
        }
    }

    static void receive(DamageReductionResponsePayload payload) {
        if (payload.id() != requestId) {
            return;
        }
        Map<ResourceLocation, DamageReductionResponsePayload.Answer> newAnswers = new HashMap<>();
        payload.answers().forEach(answer -> newAnswers.put(answer.damageType(), answer));
        Map<ResourceLocation, Double> newAttributes = new HashMap<>();
        payload.attributes().forEach(attribute -> newAttributes.put(attribute.attribute(), attribute.value()));
        if (!answered || !newAnswers.equals(answers) || !newAttributes.equals(attributes)) {
            answers = newAnswers;
            attributes = newAttributes;
            version++;
        }
        answered = true;
        answeredSignature = requestedSignature;
    }

    /** Whether the last answer was made for this signature. */
    private static boolean isCurrent(long signature) {
        return answered && signature == answeredSignature;
    }

    /** Whether the display should wait for the answer to this signature instead of showing values that are about to change. */
    static boolean isWaiting(long signature) {
        return !isCurrent(signature) && waitTicks < MAX_WAIT_TICKS;
    }

    static boolean hasAnswer() {
        return answered;
    }

    static int version() {
        return version;
    }

    @Nullable
    static DamageReductionResponsePayload.Answer answer(ResourceLocation damageType) {
        return answers.get(damageType);
    }

    /** Value of an attribute the server does not sync; null if not known (yet). */
    @Nullable
    static Double attribute(ResourceLocation attribute) {
        return attributes.get(attribute);
    }
}
