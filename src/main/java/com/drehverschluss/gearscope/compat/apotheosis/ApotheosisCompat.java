package com.drehverschluss.gearscope.compat.apotheosis;

import com.drehverschluss.gearscope.Gearscope;
import com.drehverschluss.gearscope.client.resistances.ItemResistanceProvider;
import com.drehverschluss.gearscope.client.resistances.Resistances;
import dev.shadowsoffire.apotheosis.affix.AffixHelper;
import dev.shadowsoffire.apotheosis.affix.AffixInstance;
import dev.shadowsoffire.apotheosis.affix.effect.DamageReductionAffix;
import dev.shadowsoffire.apotheosis.socket.SocketHelper;
import dev.shadowsoffire.apotheosis.socket.gem.GemInstance;
import dev.shadowsoffire.apotheosis.socket.gem.bonus.DamageReductionBonus;
import dev.shadowsoffire.apotheosis.socket.gem.bonus.GemBonus;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Client entry point of the Apotheosis integration: damage_reduction affixes and gem bonuses as resistance
 * sources. Only called when Apotheosis is loaded, so no other part of Gearscope ever loads an Apotheosis class.
 * <p>
 * Asks the affix / bonus itself: their public onHurt is pure (it only checks the damage source's tags) and
 * returns amount * (1 - reduction), or the unchanged amount if the damage type does not match or the source
 * bypasses invulnerability / enchantments. Called with amount 1, the result is the factor Apotheosis applies.
 * Only DamageReductionAffix and DamageReductionBonus are asked; other onHurt implementations may have side effects.
 */
public final class ApotheosisCompat implements ItemResistanceProvider {
    public static final String MOD_ID = "apotheosis";

    private boolean failed;

    private ApotheosisCompat() {
    }

    public static void initClient() {
        Resistances.setItemProvider(new ApotheosisCompat());
    }

    @Override
    public void collect(ItemStack stack, DamageSource source, LivingEntity entity, Output out) {
        if (this.failed) {
            return;
        }
        try {
            // Same order as AdventureEvents.onDamage: gems first, then affixes.
            for (GemInstance gem : SocketHelper.getGems(stack)) {
                if (!gem.isValid()) {
                    continue;
                }
                GemBonus bonus = gem.getBonus().orElse(null);
                if (bonus instanceof DamageReductionBonus reduction) {
                    float factor = reduction.onHurt(gem, source, entity, 1.0F);
                    if (factor != 1.0F) {
                        out.accept(gem.gemStack().getHoverName(), factor);
                    }
                }
            }
            for (AffixInstance affix : AffixHelper.getAffixes(stack).values()) {
                if (affix.isValid() && affix.getAffix() instanceof DamageReductionAffix reduction) {
                    float factor = reduction.onHurt(affix, source, entity, 1.0F);
                    if (factor != 1.0F) {
                        out.accept(affix.getName(true), factor);
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            this.failed = true;
            Gearscope.LOGGER.error("Gearscope: reading Apotheosis damage reductions failed, they are no longer shown", e);
        }
    }
}
