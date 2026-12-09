package com.drehverschluss.gearscope.client.style;

import com.drehverschluss.gearscope.Gearscope;
import com.drehverschluss.gearscope.client.GearscopeClientConfig;
import com.drehverschluss.gearscope.client.GearscopeModButtons;
import com.drehverschluss.gearscope.client.GearscopeScreen;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * First button of the mod button row on the Gearscope screen: opens the settings screen with the style selection.
 * Hidden with client config [style] showStyleButton = false.
 */
public final class StyleButton implements GearscopeModButtons.ModButton {
    private static final ResourceLocation ICON = Gearscope.id("textures/gui/style_button.png");
    private static final int ICON_SIZE = 32;

    @Override
    public boolean visible() {
        return GearscopeClientConfig.SHOW_STYLE_BUTTON.get();
    }

    @Override
    public void renderIcon(GuiGraphics guiGraphics, int x, int y, int size) {
        RenderSystem.enableBlend();
        guiGraphics.blit(ICON, x, y, size, size, 0, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE, ICON_SIZE);
        RenderSystem.disableBlend();
    }

    @Override
    public Component tooltip() {
        return Component.translatable("gearscope.style_button.tooltip", GearscopeStyles.active().name());
    }

    @Override
    public List<Component> tooltipLines() {
        return List.of(this.tooltip(), Component.translatable("gearscope.style_button.hint").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void onClick(GearscopeScreen screen) {
        screen.openChildScreen(new GearscopeConfigScreen(screen));
    }
}
