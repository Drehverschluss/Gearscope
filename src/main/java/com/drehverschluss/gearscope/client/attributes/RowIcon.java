package com.drehverschluss.gearscope.client.attributes;

import javax.annotation.Nullable;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Resolved icon of a resistance row or source, drawn the same way in the list and in the tooltip: exactly one of
 * texture, glyph (from an icon pack's attribute name) or item.
 */
public record RowIcon(@Nullable ResourceLocation texture, @Nullable FormattedText glyph, @Nullable ItemStack item) {
    /**
     * @param glyphY     top of the text line a glyph is drawn on
     * @param glyphColor only used for glyphs without a color of their own
     */
    public void draw(GuiGraphics guiGraphics, Font font, int x, int y, int size, int glyphY, int glyphColor) {
        if (this.texture != null) {
            guiGraphics.blit(this.texture, x, y, size, size, 0, 0, 1, 1, 1, 1);
        } else if (this.glyph != null) {
            guiGraphics.drawString(font, Language.getInstance().getVisualOrder(this.glyph), x, glyphY, glyphColor, false);
        } else if (this.item != null) {
            drawItem(guiGraphics, this.item, x, y, size);
        }
    }

    /**
     * Draws a display-only item. Uses renderItem, not renderFakeItem, and no item decorations: mods such as RarityCore
     * hook renderFakeItem / renderItemDecorations to draw a rarity background, which belongs to real slots only.
     */
    public static void drawItem(GuiGraphics guiGraphics, ItemStack stack, float x, float y, int size) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(x, y, 0.0F);
        guiGraphics.pose().scale(size / 16.0F, size / 16.0F, 1.0F);
        guiGraphics.renderItem(stack, 0, 0);
        guiGraphics.pose().popPose();
    }
}
