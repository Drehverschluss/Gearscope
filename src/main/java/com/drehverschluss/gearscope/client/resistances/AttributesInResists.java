package com.drehverschluss.gearscope.client.resistances;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

/** Where attributes that are resistance sources (resistances.json "attribute_sources") are shown. */
public enum AttributesInResists implements TranslatableEnum {
    /** Only in the resistance display, hidden in the attribute list. */
    MOVE,
    /** In both places. */
    COPY,
    /** Only in the attribute list; the resistance tooltips sum them up in one line. */
    OFF;

    @Override
    public Component getTranslatedName() {
        return Component.translatable("gearscope.configuration.attributesInResists." + this.name().toLowerCase(Locale.ROOT));
    }
}
