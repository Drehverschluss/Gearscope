package com.drehverschluss.gearscope.client.style;

import com.drehverschluss.gearscope.core.GearscopeLayout;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * One style, read from assets/&lt;namespace&gt;/gearscope/styles/&lt;name&gt;.json (format in docs/styles.md).
 *
 * @param id          namespace:name of the file
 * @param name        shown name (translation key or plain text)
 * @param description shown below the name, or null
 * @param order       position in the selection (lower first; equal orders sort by name)
 * @param background  background texture, or null to use the "background" section of layout.json
 * @param linearFilter whether the background is drawn with linear filtering (painted images) or nearest (pixel art)
 * @param slot        slot texture of every place without a group texture
 * @param slotCosmetic slot texture of cosmetic places
 * @param slotGroups  texture per slot group; an empty Optional means "none" (the background draws the slots)
 * @param colors      ARGB per {@link StyleColor}, indexed by ordinal
 */
public record StyleDefinition(ResourceLocation id, Component name, @Nullable Component description, int order,
                              @Nullable Background background, boolean linearFilter,
                              ResourceLocation slot, ResourceLocation slotCosmetic,
                              Map<SlotGroup, Optional<ResourceLocation>> slotGroups, int[] colors) {
    public record Background(ResourceLocation texture, int width, int height) {
    }

    public int color(StyleColor color) {
        return this.colors[color.ordinal()];
    }

    /** The slot texture of a group, or null if the style draws none for it. */
    @Nullable
    public ResourceLocation slotTexture(SlotGroup group) {
        Optional<ResourceLocation> texture = this.slotGroups.get(group);
        return texture != null ? texture.orElse(null) : this.slot;
    }

    /** The background to draw: the style's own, or the one from layout.json. */
    public Background background(GearscopeLayout layout) {
        return this.background != null ? this.background
                : new Background(layout.backgroundTexture, layout.backgroundTextureWidth, layout.backgroundTextureHeight);
    }
}
