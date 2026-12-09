package com.drehverschluss.gearscope.client.style;

import com.drehverschluss.gearscope.core.GearscopeLayout;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * One style, read from assets/&lt;namespace&gt;/gearscope/styles/&lt;name&gt;.json (format in docs/styles.md).
 *
 * @param id               namespace:name of the file
 * @param name             shown name (translation key or plain text)
 * @param description      shown below the name, or null
 * @param order            position in the selection (lower first; equal orders sort by name)
 * @param background       background texture, or null to use the "background" section of layout.json
 * @param linearFilter     whether the background is drawn with linear filtering (painted images) or nearest (pixel art)
 * @param slot             slot texture of every place without a group texture
 * @param slotCosmetic     slot texture of cosmetic places
 * @param slotGroups       texture per slot group; an empty Optional means "none" (the background draws the slots)
 * @param colors           ARGB per {@link StyleColor}, indexed by ordinal
 * @param slotSize         edge length of the slot textures (even, 18 to 32), drawn centered on the 16x16 item area
 * @param slotCosmeticTray 18x18 texture of cosmetic places whose group is "none", or null to use slotCosmetic
 * @param layout           positions applied on top of layout.json (checked, without "screen" and "background"), or null
 */
public record StyleDefinition(ResourceLocation id, Component name, @Nullable Component description, int order,
                              @Nullable Background background, boolean linearFilter,
                              ResourceLocation slot, ResourceLocation slotCosmetic,
                              Map<SlotGroup, Optional<ResourceLocation>> slotGroups, int[] colors,
                              int slotSize, @Nullable ResourceLocation slotCosmeticTray, @Nullable JsonObject layout) {
    /** Size of the item area of a slot. */
    public static final int ITEM_SIZE = 16;
    /** Default and smallest slot texture size; also the size of slot_cosmetic_tray and of the effect tile frame. */
    public static final int CELL_SIZE = 18;
    public static final int MAX_SLOT_SIZE = 32;

    public record Background(ResourceLocation texture, int width, int height) {
    }

    public int color(StyleColor color) {
        return this.colors[color.ordinal()];
    }

    /** The slot texture of a group, or null if the style draws none for it. "strips" falls back to "places". */
    @Nullable
    public ResourceLocation slotTexture(SlotGroup group) {
        Optional<ResourceLocation> texture = this.slotGroups.get(group);
        if (texture == null && group == SlotGroup.STRIPS) {
            texture = this.slotGroups.get(SlotGroup.PLACES);
        }
        return texture != null ? texture.orElse(null) : this.slot;
    }

    /**
     * What to draw under a slot of {@code group}: its texture and size (drawn centered on the item area), or null for
     * nothing. Cosmetic slots get slot_cosmetic, or slot_cosmetic_tray (18x18) where the group is "none".
     */
    @Nullable
    public SlotFrame slotFrame(SlotGroup group, boolean cosmetic) {
        ResourceLocation groupTexture = this.slotTexture(group);
        if (!cosmetic) {
            return groupTexture != null ? new SlotFrame(groupTexture, this.slotSize) : null;
        }
        if (groupTexture == null && this.slotCosmeticTray != null) {
            return new SlotFrame(this.slotCosmeticTray, CELL_SIZE);
        }
        return new SlotFrame(this.slotCosmetic, this.slotSize);
    }

    /** The background to draw: the style's own, or the one from layout.json. */
    public Background background(GearscopeLayout layout) {
        return this.background != null ? this.background
                : new Background(layout.backgroundTexture, layout.backgroundTextureWidth, layout.backgroundTextureHeight);
    }

    /** A slot texture and its edge length; {@link #offset()} is how far it reaches left of / above the item area. */
    public record SlotFrame(ResourceLocation texture, int size) {
        public int offset() {
            return (this.size - ITEM_SIZE) / 2;
        }
    }
}
