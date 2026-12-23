package com.drehverschluss.gearscope.client.style;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;

/**
 * Every color Gearscope draws onto its background, with the key used in style files ("colors") and the value of
 * the original style. A style file that leaves a key out gets the original value. Tooltip colors are not part of
 * a style (tooltips always have the same dark background).
 */
public enum StyleColor {
    // Group tabs (bookmarks left of the inventory).
    TAB_FILL("tab_fill", 0xF0261A10),
    TAB_BORDER("tab_border", 0xFF82643E),
    TAB_SELECTED_FILL("tab_selected_fill", 0xFF5C3E22),
    TAB_SELECTED_BORDER("tab_selected_border", 0xFFEBC373),
    TAB_HOVER_FILL("tab_hover_fill", 0xF03A2818),

    // Small arrows (tab/page scrolling, crafting).
    ARROW("arrow", 0xFFDCBE78),
    ARROW_HOVER("arrow_hover", 0xFFF5DCA0),
    ARROW_DISABLED("arrow_disabled", 0xFF5A4A36),

    // Cosmetic toggle.
    COSMETIC_FILL("cosmetic_fill", 0xFF28120C),
    COSMETIC_BORDER("cosmetic_border", 0xFFCDA55A),
    COSMETIC_ACTIVE_FILL("cosmetic_active_fill", 0xFF3C2418),
    COSMETIC_ACTIVE_BORDER("cosmetic_active_border", 0xFFB48CDC),

    // Buttons of other mods (and the style button) next to the cosmetic toggle.
    MOD_BUTTON_FILL("mod_button_fill", 0xFF28120C),
    MOD_BUTTON_BORDER("mod_button_border", 0xFFCDA55A),
    MOD_BUTTON_HOVER_FILL("mod_button_hover_fill", 0xFF3C2418),
    MOD_BUTTON_HOVER_BORDER("mod_button_hover_border", 0xFFF5DCA0),

    // Small windows Gearscope draws itself (the coin purse): surface, frame, inner bevel, recessed number fields.
    POPUP_FILL("popup_fill", 0xFF2A1A10),
    POPUP_BORDER("popup_border", 0xFFCDA55A),
    POPUP_LIGHT("popup_light", 0xFF4A3018),
    POPUP_DARK("popup_dark", 0xFF180D07),
    POPUP_FIELD("popup_field", 0xFF120A06),
    POPUP_FIELD_DARK("popup_field_dark", 0xFF0A0503),
    POPUP_FIELD_LIGHT("popup_field_light", 0xFF82643E),
    POPUP_TEXT("popup_text", 0xFFF0E0BC),

    // Attribute list on the scroll.
    ATTR_TEXT("attr_text", 0xFF3A2414),
    ATTR_HEADER("attr_header", 0xFF6E1C18),
    ATTR_BETTER("attr_better", 0xFF1E641E),
    ATTR_WORSE("attr_worse", 0xFFA01E1E),
    ATTR_ROW_HOVER("attr_row_hover", 0x18000000),
    ATTR_SCROLLBAR_TRACK("attr_scrollbar_track", 0xFFD8C8A4),
    ATTR_SCROLLBAR_THUMB("attr_scrollbar_thumb", 0xFF6E4A2A),
    // Optional bevel of the scrollbar thumb (top/left and bottom/right edge); fully transparent = no bevel.
    ATTR_SCROLLBAR_THUMB_LIGHT("attr_scrollbar_thumb_light", 0x00000000),
    ATTR_SCROLLBAR_THUMB_DARK("attr_scrollbar_thumb_dark", 0x00000000),
    ATTR_CHECKBOX("attr_checkbox", 0xFF6E1C18),

    // Attributes/Resists/Effects tabs on the scroll and the effect count badge.
    TAB_ACTIVE_FILL("scroll_tab_active_fill", 0x30FFFFFF),
    TAB_ACTIVE_BORDER("scroll_tab_active_border", 0xFF6E1C18),
    TAB_ACTIVE_TEXT("scroll_tab_active_text", 0xFF6E1C18),
    TAB_INACTIVE_FILL("scroll_tab_inactive_fill", 0x14000000),
    TAB_INACTIVE_BORDER("scroll_tab_inactive_border", 0xFF9A8466),
    TAB_INACTIVE_TEXT("scroll_tab_inactive_text", 0xFF6E5A44),
    BADGE_FILL("badge_fill", 0xFF7A1E18),
    BADGE_TEXT("badge_text", 0xFFFFFFFF),

    // Effects: tiles above the frame (effect display TOP) and the ambient (beacon) marking.
    EFFECT_TILE_BENEFICIAL("effect_tile_beneficial", 0xFF8CE08C),
    EFFECT_TILE_HARMFUL("effect_tile_harmful", 0xFFFF7A6E),
    EFFECT_TILE_NEUTRAL("effect_tile_neutral", 0xFFE6DCC8),
    EFFECT_AMBIENT("effect_ambient", 0xFF5FB4DC),
    EFFECT_AMBIENT_BACKGROUND("effect_ambient_background", 0x605FB4DC);

    private static final Map<String, StyleColor> BY_KEY = new HashMap<>();

    static {
        for (StyleColor color : values()) {
            BY_KEY.put(color.key, color);
        }
    }

    private final String key;
    private final int original;

    StyleColor(String key, int original) {
        this.key = key;
        this.original = original;
    }

    /** The key in a style file's "colors" object. */
    public String key() {
        return this.key;
    }

    /** The value in the original style (ARGB). */
    public int original() {
        return this.original;
    }

    @Nullable
    public static StyleColor byKey(String key) {
        return BY_KEY.get(key);
    }

    /** The original values of all colors, indexed by ordinal. */
    static int[] originals() {
        int[] colors = new int[values().length];
        for (StyleColor color : values()) {
            colors[color.ordinal()] = color.original;
        }
        return colors;
    }
}
