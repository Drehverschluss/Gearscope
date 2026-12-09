package com.drehverschluss.gearscope.client.style;

import javax.annotation.Nullable;

/**
 * Groups of places that a style can give their own slot texture ("slot_groups"), or none at all when its
 * background already draws them (e.g. one recessed field for the whole inventory).
 */
public enum SlotGroup {
    /** The four armor slots (and the cosmetic armor slots in their place). */
    ARMOR("armor"),
    OFFHAND("offhand"),
    /** Accessory slots with a fixed place around the figure (the side strips too, unless "strips" is set). */
    PLACES("places"),
    /** Accessory slots at the places named strip_... (the two side strips); falls back to "places" when not set. */
    STRIPS("strips"),
    /** Accessory slots in the group tabs below the figure. */
    TAB_SLOTS("tab_slots"),
    /** The 9 x 3 inventory. */
    INVENTORY("inventory"),
    HOTBAR("hotbar"),
    /** The 2 x 2 crafting grid. */
    CRAFTING("crafting"),
    /** The crafting result. */
    RESULT("result"),
    /** Frame of the effect tiles above the screen (effect display TOP), stretched to the tile size. */
    EFFECTS("effects");

    private final String key;

    SlotGroup(String key) {
        this.key = key;
    }

    public String key() {
        return this.key;
    }

    @Nullable
    public static SlotGroup byKey(String key) {
        for (SlotGroup group : values()) {
            if (group.key.equals(key)) {
                return group;
            }
        }
        return null;
    }
}
