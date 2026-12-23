package com.drehverschluss.gearscope.compat.numismatic;

import com.drehverschluss.gearscope.core.CoinPurse;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import org.joml.Matrix4f;

/** Client side of {@link NumismaticCompat}: draws {@link CoinTooltip}, looking like the coin tooltip of both ports. */
public final class NumismaticClientCompat {
    private NumismaticClientCompat() {
    }

    public static void initClient(IEventBus modEventBus) {
        modEventBus.addListener((RegisterClientTooltipComponentFactoriesEvent event) -> event.register(CoinTooltip.class, CoinLines::new));
    }

    private static final class CoinLines implements ClientTooltipComponent {
        private static final int LINE_HEIGHT = 10;

        private final List<ItemStack> coins = new ArrayList<>();
        private final List<Component> counts = new ArrayList<>();

        private CoinLines(CoinTooltip tooltip) {
            long balance = Math.max(0, tooltip.balance());
            this.add("gold_coin", balance / CoinPurse.GOLD);
            this.add("silver_coin", balance % CoinPurse.GOLD / CoinPurse.SILVER);
            this.add("bronze_coin", balance % CoinPurse.SILVER);
        }

        private void add(String coin, long count) {
            if (count > 0) {
                this.coins.add(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(NumismaticCompat.MOD_ID, coin))));
                // The spaces leave room for the icon.
                this.counts.add(Component.literal("   " + count + " ").withStyle(ChatFormatting.GRAY));
            }
        }

        @Override
        public int getHeight() {
            return LINE_HEIGHT * this.counts.size();
        }

        @Override
        public int getWidth(Font font) {
            return this.counts.stream().mapToInt(font::width).max().orElse(0);
        }

        @Override
        public void renderText(Font font, int x, int y, Matrix4f matrix, MultiBufferSource.BufferSource bufferSource) {
            for (int i = 0; i < this.counts.size(); i++) {
                font.drawInBatch(this.counts.get(i), x, y + i * LINE_HEIGHT, -1, true, matrix, bufferSource, Font.DisplayMode.NORMAL, 0, 15728880);
            }
        }

        @Override
        public void renderImage(Font font, int x, int y, GuiGraphics guiGraphics) {
            for (int i = 0; i < this.coins.size(); i++) {
                guiGraphics.renderItem(this.coins.get(i), x - 4, y - 5 + i * LINE_HEIGHT);
            }
        }
    }
}
