package com.drehverschluss.gearscope.client;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

/** How the tabs at the top of the attribute scroll are drawn (client config [layout] tabStyle). */
public enum TabStyle implements TranslatableEnum {
    /** Text if all tabs fit as text; otherwise the active tab shows icon and name, the others only their icon. */
    AUTO,
    /** Always text (shortened with an ellipsis if needed). */
    TEXT,
    /** Always only icons (item icons from layout.json), spread evenly; the name is shown on hover. */
    ICONS;

    @Override
    public Component getTranslatedName() {
        return Component.translatable("gearscope.configuration.tabStyle." + this.name().toLowerCase(Locale.ROOT));
    }
}
