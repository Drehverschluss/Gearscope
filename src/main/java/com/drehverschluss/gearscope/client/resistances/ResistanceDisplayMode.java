package com.drehverschluss.gearscope.client.resistances;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

/** Where the Gearscope screen shows the damage reductions (client config [resistances] display). */
public enum ResistanceDisplayMode implements TranslatableEnum {
    /** A "Resists" tab at the top of the attribute scroll. */
    SCROLL_TAB,
    /** A "Resistances" group at the top of the attribute scroll. */
    SCROLL_GROUP,
    /** No resistance display. */
    OFF;

    @Override
    public Component getTranslatedName() {
        return Component.translatable("gearscope.configuration.resistanceDisplay." + this.name().toLowerCase(Locale.ROOT));
    }
}
