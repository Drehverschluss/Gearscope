package com.drehverschluss.gearscope.client;

import com.drehverschluss.gearscope.client.style.GearscopeStyles;
import com.drehverschluss.gearscope.client.style.StyleColor;

/**
 * Shortcut to the colors of the active style (see {@link GearscopeStyles}) and the colors that are the same in
 * every style.
 */
public final class GearscopeStyle {
    // Size of the effect tile frame texture (and the default slot size); slot textures are pixel art, drawn 1:1 without
    // filtering, centered on the item area (see StyleDefinition#slotFrame).
    public static final int SLOT_TEXTURE_SIZE = 18;

    // Tooltips (dark background in every style; the attribute colors of a style are made for its background).
    public static final int TOOLTIP_BETTER = 0xFF55FF55;
    public static final int TOOLTIP_WORSE = 0xFFFF5555;
    public static final int TOOLTIP_SEPARATOR = 0xFF3A2A5A;

    private GearscopeStyle() {
    }

    /** A color of the active style. */
    public static int color(StyleColor color) {
        return GearscopeStyles.color(color);
    }
}
