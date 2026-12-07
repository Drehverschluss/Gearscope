package com.drehverschluss.gearscope.network;

import com.drehverschluss.gearscope.Gearscope;
import com.drehverschluss.gearscope.menu.GearscopeMenu;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server side of the resistance display: protection points and armor per damage type, computed with a test damage
 * source without an attacker. Uses the vanilla methods, so formulas replaced by mods (Apothic Attributes, including
 * the server's config) and protection points added by mods (Apotheosis) count. Only answers players with the
 * Gearscope menu open, about themselves, at most every few ticks; only used on the server thread.
 */
public final class DamageReductionResponder {
    private static final int MIN_INTERVAL_TICKS = 4;
    private static final float MAX_HIT = 1_000_000.0F;
    private static final float FACTOR_EPSILON = 1.0E-5F;
    // Players answered within the last few ticks, with their newest request since then.
    private static final Map<UUID, Recent> RECENT = new HashMap<>();
    private static boolean errorLogged;

    private static final class Recent {
        private int tick;
        @Nullable
        private DamageReductionRequestPayload waiting;

        private Recent(int tick) {
            this.tick = tick;
        }
    }

    private DamageReductionResponder() {
    }

    static void handle(DamageReductionRequestPayload request, ServerPlayer player) {
        if (!(player.containerMenu instanceof GearscopeMenu)) {
            return;
        }
        Recent recent = RECENT.get(player.getUUID());
        if (recent != null) {
            recent.waiting = request;
            return;
        }
        RECENT.put(player.getUUID(), new Recent(player.server.getTickCount()));
        answer(request, player);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (RECENT.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        int now = server.getTickCount();
        for (Iterator<Map.Entry<UUID, Recent>> iterator = RECENT.entrySet().iterator(); iterator.hasNext();) {
            Map.Entry<UUID, Recent> entry = iterator.next();
            Recent recent = entry.getValue();
            // now < tick: left over from the previous world (integrated server).
            if (now >= recent.tick && now - recent.tick < MIN_INTERVAL_TICKS) {
                continue;
            }
            ServerPlayer player = recent.waiting != null ? server.getPlayerList().getPlayer(entry.getKey()) : null;
            if (player == null || !(player.containerMenu instanceof GearscopeMenu)) {
                iterator.remove();
                continue;
            }
            DamageReductionRequestPayload request = recent.waiting;
            recent.tick = now;
            recent.waiting = null;
            answer(request, player);
        }
    }

    private static void answer(DamageReductionRequestPayload request, ServerPlayer player) {
        List<DamageReductionResponsePayload.Answer> answers = new ArrayList<>();
        for (DamageReductionRequestPayload.Query query : request.queries()) {
            Optional<Holder.Reference<DamageType>> damageType = player.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolder(ResourceKey.create(Registries.DAMAGE_TYPE, query.damageType()));
            if (damageType.isEmpty()) {
                continue;
            }
            try {
                answers.add(answer(query, new DamageSource(damageType.get()), player));
            } catch (RuntimeException | LinkageError e) {
                // An enchantment or formula of another mod failed; the display must not take the server down.
                if (!errorLogged) {
                    errorLogged = true;
                    Gearscope.LOGGER.error("Gearscope: computing the damage reduction against {} failed, it is not shown", query.damageType(), e);
                }
            }
        }
        List<DamageReductionResponsePayload.AttributeValue> attributes = new ArrayList<>();
        for (ResourceLocation id : request.attributes()) {
            Optional<Holder.Reference<Attribute>> attribute = BuiltInRegistries.ATTRIBUTE.getHolder(id);
            AttributeInstance instance = attribute.isPresent() ? player.getAttribute(attribute.get()) : null;
            if (instance != null) {
                attributes.add(new DamageReductionResponsePayload.AttributeValue(id, instance.getValue()));
            }
        }
        PacketDistributor.sendToPlayer(player, new DamageReductionResponsePayload(request.id(), answers, attributes));
    }

    private static DamageReductionResponsePayload.Answer answer(DamageReductionRequestPayload.Query query, DamageSource source, ServerPlayer player) {
        // Same conditions as LivingEntity.getDamageAfterMagicAbsorb / getDamageAfterArmorAbsorb.
        boolean protects = !source.is(DamageTypeTags.BYPASSES_EFFECTS) && !source.is(DamageTypeTags.BYPASSES_ENCHANTMENTS);
        float points = protects ? EnchantmentHelper.getDamageProtection(player.serverLevel(), player, source) : 0.0F;
        float protectionFactor = 1.0F;
        int maxPoints = 0;
        if (points > 0.0F) {
            protectionFactor = protectionFactor(points);
            maxPoints = maxPoints(points, protectionFactor);
        } else {
            points = 0.0F;
        }

        boolean armored = !source.is(DamageTypeTags.BYPASSES_ARMOR);
        float armor = player.getArmorValue();
        float toughness = (float) player.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        List<Float> armorFactors = new ArrayList<>();
        for (float hit : query.hits()) {
            boolean valid = armored && hit > 0.0F && hit <= MAX_HIT;
            armorFactors.add(valid ? CombatRules.getDamageAfterAbsorb(player, hit, source, armor, toughness) / hit : 1.0F);
        }
        return new DamageReductionResponsePayload.Answer(query.damageType(), points, maxPoints, protectionFactor, armorFactors);
    }

    private static float protectionFactor(float points) {
        return CombatRules.getDamageAfterMagicAbsorb(1.0F, points);
    }

    /** The cap of the active protection formula (vanilla 20, Apothic Attributes 34) if {@code points} is above it, otherwise 0. */
    private static int maxPoints(float points, float factor) {
        if (protectionFactor(points + 1.0F) < factor - FACTOR_EPSILON) {
            return 0;
        }
        // Smallest number of points with the same factor.
        int low = 0;
        int high = Mth.ceil(points);
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (protectionFactor(middle) <= factor + FACTOR_EPSILON) {
                high = middle;
            } else {
                low = middle + 1;
            }
        }
        return low < points ? low : 0;
    }
}
