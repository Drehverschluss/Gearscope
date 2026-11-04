package com.drehverschluss.gearscope.client.resistances;

import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Damage reductions that live on items (Apotheosis affixes and gems). Installed by the Apotheosis compat when the
 * mod is present.
 */
public interface ItemResistanceProvider {
    ItemResistanceProvider NONE = (stack, source, entity, out) -> {
    };

    /**
     * Reports every damage reduction on {@code stack} that applies to {@code source}.
     *
     * @param out receives the source's name and its damage factor (1 - reduction)
     */
    void collect(ItemStack stack, DamageSource source, LivingEntity entity, Output out);

    interface Output {
        void accept(Component name, double factor);
    }
}
