package com.drehverschluss.gearscope.client.style;

import com.drehverschluss.gearscope.Gearscope;
import com.drehverschluss.gearscope.client.GearscopeClientConfig;
import com.drehverschluss.gearscope.client.ActiveLayout;
import com.drehverschluss.gearscope.client.GearscopeScreen;
import com.drehverschluss.gearscope.core.GearscopeLayout;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;

/**
 * Gearscope's settings screen (Mods -> Gearscope -> Config, or the style button on the Gearscope screen): the style
 * selection as cards with a small preview, the style button switch, and a button to NeoForge's screen with all other
 * client settings. A click on a card applies and saves the style right away.
 * <p>
 * Opened from the Gearscope screen, that screen is the parent: the menu stays open meanwhile (like JEI's recipe
 * screen), and "Done" shows the same Gearscope screen again.
 */
public final class GearscopeConfigScreen extends Screen {
    private static final int LIST_TOP = 34;
    private static final int FOOTER_HEIGHT = 56;
    private static final int PREVIEW_WIDTH = 96;
    private static final int CARD_HEIGHT = 60;
    private static final int MAX_ROW_WIDTH = 340;
    private static final int TOGGLE_WIDTH = 210;
    private static final int ALL_SETTINGS_WIDTH = 100;
    private static final int BUTTON_GAP = 4;

    private final Screen parent;
    @Nullable
    private StyleList list;

    public GearscopeConfigScreen(Screen parent) {
        super(Component.translatable("gearscope.config.title"));
        this.parent = parent;
    }

    /** For NeoForge's mod list ({@code IConfigScreenFactory}). */
    public static Screen create(ModContainer container, Screen parent) {
        return new GearscopeConfigScreen(parent);
    }

    @Override
    protected void init() {
        double scroll = this.list != null ? this.list.getScrollAmount() : -1;
        this.list = this.addRenderableWidget(new StyleList(this.minecraft, this.width, this.height - LIST_TOP - FOOTER_HEIGHT, LIST_TOP));
        if (scroll >= 0) {
            this.list.setScrollAmount(scroll);
        }

        int rowY = this.height - FOOTER_HEIGHT + 6;
        Component toggleLabel = Component.translatable("gearscope.config.show_style_button");
        Component allSettings = Component.translatable("gearscope.config.all_settings");
        // Wide enough for "label: ON" (the check mark is about as wide as "ON"), within the screen width.
        int allSettingsWidth = Math.max(ALL_SETTINGS_WIDTH, this.font.width(allSettings) + 16);
        int toggleWidth = Mth.clamp(this.font.width(toggleLabel) + this.font.width(": ") + this.font.width(CommonComponents.OPTION_ON) + 24,
                TOGGLE_WIDTH, Math.max(TOGGLE_WIDTH, this.width - 16 - BUTTON_GAP - allSettingsWidth));
        int rowLeft = (this.width - toggleWidth - BUTTON_GAP - allSettingsWidth) / 2;
        this.addRenderableWidget(CycleButton.onOffBuilder(GearscopeClientConfig.SHOW_STYLE_BUTTON.get())
                .create(rowLeft, rowY, toggleWidth, 20, toggleLabel, (button, value) -> GearscopeClientConfig.setShowStyleButton(value)));
        this.addRenderableWidget(Button.builder(allSettings, button -> this.openAllSettings())
                .bounds(rowLeft + toggleWidth + BUTTON_GAP, rowY, allSettingsWidth, 20).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                .bounds(this.width / 2 - 100, this.height - 28, 200, 20).build());
    }

    private void openAllSettings() {
        ModContainer container = ModList.get().getModContainerById(Gearscope.MODID).orElse(null);
        if (container != null) {
            this.minecraft.setScreen(new ConfigurationScreen(container, this));
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 9, 0xFFFFFF);
        guiGraphics.drawCenteredString(this.font, Component.translatable("gearscope.config.style").withStyle(ChatFormatting.GRAY),
                this.width / 2, 20, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        // Back to the Gearscope screen only while its menu is still the open one; otherwise (the server closed or
        // replaced it meanwhile) back to the game.
        if (this.parent instanceof AbstractContainerScreen<?> containerScreen
                && (this.minecraft.player == null || this.minecraft.player.containerMenu != containerScreen.getMenu())) {
            this.minecraft.setScreen(null);
            return;
        }
        this.minecraft.setScreen(this.parent);
    }

    /**
     * Draws a style's preview at {@code x, y}, {@code width} wide: its background scaled down, with the slot textures
     * at the places of its layout (one cosmetic place, like the screen in cosmetic mode would show it).
     */
    static void renderPreview(GuiGraphics guiGraphics, StyleDefinition style, GearscopeLayout layout, int x, int y, int width) {
        float scale = width / (float) layout.screenWidth;
        StyleDefinition.Background background = style.background(layout);
        TextureManager textures = Minecraft.getInstance().getTextureManager();
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(x, y, 0.0F);
        guiGraphics.pose().scale(scale, scale, 1.0F);
        // Linear filtering for the small picture; the Gearscope screen sets its own filters again when it draws.
        textures.getTexture(background.texture()).setFilter(true, false);
        guiGraphics.blit(background.texture(), 0, 0, layout.screenWidth, layout.screenHeight, 0, 0,
                background.width(), background.height(), background.width(), background.height());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        boolean cosmeticShown = false;
        for (GearscopeLayout.Place place : layout.places) {
            SlotGroup group = place.name().startsWith(GearscopeScreen.STRIP_PREFIX) ? SlotGroup.STRIPS : SlotGroup.PLACES;
            drawPreviewSlot(guiGraphics, textures, style.slotFrame(group, !cosmeticShown), place.x(), place.y());
            cosmeticShown = true;
        }
        for (int i = 0; i < layout.armorY.length; i++) {
            drawPreviewSlot(guiGraphics, textures, style.slotFrame(SlotGroup.ARMOR, false), layout.armorX, layout.armorY[i]);
        }
        drawPreviewSlot(guiGraphics, textures, style.slotFrame(SlotGroup.OFFHAND, false), layout.offhandX, layout.offhandY);
        for (int row = 0; row < layout.tabSlotRows; row++) {
            for (int tabX : layout.tabSlotX) {
                drawPreviewSlot(guiGraphics, textures, style.slotFrame(SlotGroup.TAB_SLOTS, false), tabX, layout.tabSlotY + row * layout.tabSlotStep);
            }
        }
        for (int column = 0; column < 9; column++) {
            int slotX = layout.inventoryX + column * layout.slotStep;
            for (int rowY : layout.inventoryRowY) {
                drawPreviewSlot(guiGraphics, textures, style.slotFrame(SlotGroup.INVENTORY, false), slotX, rowY);
            }
            drawPreviewSlot(guiGraphics, textures, style.slotFrame(SlotGroup.HOTBAR, false), slotX, layout.hotbarY);
        }
        for (int craftX : layout.craftX) {
            for (int craftY : layout.craftY) {
                drawPreviewSlot(guiGraphics, textures, style.slotFrame(SlotGroup.CRAFTING, false), craftX, craftY);
            }
        }
        drawPreviewSlot(guiGraphics, textures, style.slotFrame(SlotGroup.RESULT, false), layout.resultX, layout.resultY);
        RenderSystem.disableBlend();
        guiGraphics.pose().popPose();
    }

    private static void drawPreviewSlot(GuiGraphics guiGraphics, TextureManager textures, @Nullable StyleDefinition.SlotFrame frame,
                                        int itemX, int itemY) {
        if (frame == null) {
            return;
        }
        // Pixel art is drawn unfiltered everywhere else; only the downscaled preview filters it.
        ResourceLocation texture = frame.texture();
        int size = frame.size();
        textures.getTexture(texture).setFilter(true, false);
        guiGraphics.blit(texture, itemX - frame.offset(), itemY - frame.offset(), 0, 0, size, size, size, size);
        textures.getTexture(texture).setFilter(false, false);
    }

    /** One card per style, the active one selected. */
    private final class StyleList extends ObjectSelectionList<StyleList.Card> {
        StyleList(Minecraft minecraft, int width, int height, int y) {
            super(minecraft, width, height, y, CARD_HEIGHT);
            ResourceLocation active = GearscopeStyles.active().id();
            for (StyleDefinition style : GearscopeStyles.all()) {
                Card card = new Card(style);
                this.addEntry(card);
                if (style.id().equals(active)) {
                    this.setSelected(card);
                }
            }
            if (this.getSelected() != null) {
                this.centerScrollOn(this.getSelected());
            }
        }

        @Override
        public int getRowWidth() {
            return Math.min(MAX_ROW_WIDTH, this.width - 24);
        }

        // The active style is always marked white, focused or not.
        @Override
        protected void renderSelection(GuiGraphics guiGraphics, int top, int width, int height, int outerColor, int innerColor) {
            super.renderSelection(guiGraphics, top, width, height, 0xFFFFFFFF, innerColor);
        }

        final class Card extends ObjectSelectionList.Entry<Card> {
            private final StyleDefinition style;

            Card(StyleDefinition style) {
                this.style = style;
            }

            @Override
            public void render(GuiGraphics guiGraphics, int index, int top, int left, int width, int height, int mouseX, int mouseY,
                               boolean hovering, float partialTick) {
                GearscopeLayout layout = ActiveLayout.forStyle(this.style);
                int previewHeight = Math.round(PREVIEW_WIDTH * layout.screenHeight / (float) layout.screenWidth);
                int previewY = top + (height - previewHeight) / 2;
                renderPreview(guiGraphics, this.style, layout, left + 1, previewY, PREVIEW_WIDTH);
                guiGraphics.renderOutline(left, previewY - 1, PREVIEW_WIDTH + 2, previewHeight + 2, 0xFF000000);

                int textX = left + PREVIEW_WIDTH + 8;
                int textWidth = width - (textX - left) - 4;
                var font = GearscopeConfigScreen.this.font;
                guiGraphics.drawString(font, this.style.name(), textX, top + 4, 0xFFFFFF);
                if (this.style.description() != null) {
                    List<FormattedCharSequence> lines = font.split(this.style.description(), textWidth);
                    int lineY = top + 16;
                    for (int i = 0; i < Math.min(3, lines.size()); i++) {
                        guiGraphics.drawString(font, lines.get(i), textX, lineY, 0xA0A0A0);
                        lineY += 10;
                    }
                }
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if (button != 0) {
                    return false;
                }
                StyleList.this.setSelected(this);
                GearscopeStyles.select(this.style.id());
                return true;
            }

            @Override
            public Component getNarration() {
                return Component.translatable("narrator.select", this.style.name());
            }
        }
    }
}
