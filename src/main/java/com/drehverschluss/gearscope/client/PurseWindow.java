package com.drehverschluss.gearscope.client;

import com.drehverschluss.gearscope.client.style.StyleColor;
import com.drehverschluss.gearscope.core.CoinPurse;
import com.drehverschluss.gearscope.core.GearscopeLayout;
import com.drehverschluss.gearscope.core.GearscopeServices;
import com.drehverschluss.gearscope.network.PurseActionPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The coin purse of Numismatic Overhaul on the Gearscope screen: the button at the top right of the niche and the small
 * window to choose how many coins to take out. Drawn by Gearscope in the colors of the active style; only the bag and
 * coin icons are the installed mod's textures. The window lies over accessory places, {@link GearscopeScreen} keeps the
 * mouse away from everything below it. All coordinates are relative to the top-left corner of the screen panel.
 */
final class PurseWindow {
    private static final int WIDTH = 56;
    private static final int HEIGHT = 69;
    // Distance to the button, filled by the pointer.
    private static final int GAP = 4;

    private static final int ROW_Y = 4;
    private static final int ROW_STEP = 16;
    private static final int COIN_X = 4;
    private static final int COIN_SIZE = 16;
    private static final int FIELD_X = 22;
    private static final int FIELD_WIDTH = 17;
    private static final int FIELD_HEIGHT = 13;
    private static final int ARROW_X = 41;
    private static final int ARROW_WIDTH = 11;
    // Both arrow boxes share the frame line between them.
    private static final int ARROW_HEIGHT = 7;
    private static final int ARROW_STEP = 6;
    private static final int EXTRACT_X = 4;
    private static final int EXTRACT_Y = 53;
    private static final int EXTRACT_WIDTH = 48;
    private static final int EXTRACT_HEIGHT = 12;
    private static final int MAX_COUNT = 99;

    // The bag inside money_bag.png (16x16).
    private static final ResourceLocation BAG = texture("money_bag");
    private static final int BAG_U = 2;
    private static final int BAG_V = 1;
    private static final int BAG_WIDTH = 11;
    private static final int BAG_HEIGHT = 14;
    // Rows from top to bottom.
    private static final ResourceLocation[] COINS = {texture("gold_coin"), texture("silver_coin"), texture("bronze_coin")};
    private static final long[] COIN_VALUES = {CoinPurse.GOLD, CoinPurse.SILVER, CoinPurse.BRONZE};

    private final GearscopeLayout layout;
    private final int x;
    private final int y;
    // Usually the window hangs below the button; if there is no room, it stands above it.
    private final boolean above;
    private final int[] counts = new int[COINS.length];
    private boolean open;

    /** @param previous the window of the Gearscope screen this one replaces: it stays open with the same numbers */
    PurseWindow(GearscopeLayout layout, @Nullable PurseWindow previous) {
        this.layout = layout;
        int below = layout.purseButtonY + layout.purseButtonSize + GAP;
        this.above = below + HEIGHT > layout.screenHeight;
        this.x = Mth.clamp(layout.purseButtonX + layout.purseButtonSize - WIDTH, 0, Math.max(0, layout.screenWidth - WIDTH));
        this.y = this.above ? Math.max(0, layout.purseButtonY - GAP - HEIGHT) : below;
        if (previous != null) {
            this.open = previous.open;
            System.arraycopy(previous.counts, 0, this.counts, 0, this.counts.length);
        }
    }

    private static ResourceLocation texture(String item) {
        return ResourceLocation.fromNamespaceAndPath("numismaticoverhaul", "textures/item/" + item + ".png");
    }

    // --- State ---

    /** Whether there is a purse button: a supported port is installed and the server knows Gearscope's purse payload. */
    boolean available() {
        CoinPurse purse = GearscopeServices.coinPurse();
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        return purse != null && connection != null && connection.hasChannel(PurseActionPayload.TYPE) && purse.buttonEnabled();
    }

    boolean isOpen() {
        return this.open && this.available();
    }

    /** Whether the point lies on the open window (frame included). */
    boolean contains(double mouseX, double mouseY) {
        return isInside(mouseX, mouseY, this.x, this.y, WIDTH, HEIGHT) && this.isOpen();
    }

    private static boolean isInside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static long balance() {
        CoinPurse purse = GearscopeServices.coinPurse();
        Minecraft minecraft = Minecraft.getInstance();
        return purse == null || minecraft.player == null ? 0 : purse.balance(minecraft.player);
    }

    private long selected() {
        long selected = 0;
        for (int i = 0; i < this.counts.length; i++) {
            selected += this.counts[i] * COIN_VALUES[i];
        }
        return selected;
    }

    /** The balance only ever comes from the server; when it went down, less can be selected. */
    private void limitToBalance(long balance) {
        long left = Math.max(0, balance);
        for (int i = 0; i < this.counts.length; i++) {
            this.counts[i] = (int) Math.min(this.counts[i], left / COIN_VALUES[i]);
            left -= this.counts[i] * COIN_VALUES[i];
        }
    }

    /** By how much the count of a row can change into this direction, at most {@code step}. */
    private int possibleChange(int row, boolean up, int step) {
        if (!up) {
            return Math.min(step, this.counts[row]);
        }
        long affordable = Math.max(0, balance() - this.selected()) / COIN_VALUES[row];
        return (int) Math.min(Math.min(step, MAX_COUNT - this.counts[row]), affordable);
    }

    private static boolean extractsAll() {
        return Screen.hasControlDown() && Screen.hasShiftDown();
    }

    private boolean canExtract() {
        return extractsAll() ? balance() > 0 : this.selected() > 0;
    }

    // --- Input ---

    /** Click on the button: opens or closes the window, with Shift all coins go into the purse. */
    void clickButton() {
        playClick();
        if (Screen.hasShiftDown()) {
            PacketDistributor.sendToServer(new PurseActionPayload(PurseActionPayload.Action.STORE_ALL, 0));
        } else {
            this.open = !this.open;
        }
    }

    /** Left click somewhere on the open window. */
    void click(double mouseX, double mouseY) {
        this.limitToBalance(balance());
        if (this.isOverExtract(mouseX, mouseY)) {
            if (this.canExtract()) {
                playClick();
                PacketDistributor.sendToServer(extractsAll()
                        ? new PurseActionPayload(PurseActionPayload.Action.EXTRACT_ALL, 0)
                        : new PurseActionPayload(PurseActionPayload.Action.EXTRACT, this.selected()));
                Arrays.fill(this.counts, 0);
            }
            return;
        }
        for (int row = 0; row < COINS.length; row++) {
            for (boolean up : new boolean[] {true, false}) {
                if (this.isOverArrow(mouseX, mouseY, row, up)) {
                    int change = this.possibleChange(row, up, Screen.hasShiftDown() ? 10 : 1);
                    if (change > 0) {
                        playClick();
                        this.counts[row] += up ? change : -change;
                    }
                    return;
                }
            }
        }
    }

    private static void playClick() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private boolean isOverExtract(double mouseX, double mouseY) {
        return isInside(mouseX, mouseY, this.x + EXTRACT_X, this.y + EXTRACT_Y, EXTRACT_WIDTH, EXTRACT_HEIGHT);
    }

    private int arrowY(int row, boolean up) {
        return this.y + ROW_Y + row * ROW_STEP + 1 + (up ? 0 : ARROW_STEP);
    }

    private boolean isOverArrow(double mouseX, double mouseY, int row, boolean up) {
        // The shared frame line belongs to the upper arrow.
        int top = this.arrowY(row, up) + (up ? 0 : 1);
        return isInside(mouseX, mouseY, this.x + ARROW_X, top, ARROW_WIDTH, up ? ARROW_HEIGHT : ARROW_HEIGHT - 1);
    }

    // --- Rendering ---

    /** The bag inside the button area, in its own aspect ratio. */
    static void renderBag(GuiGraphics guiGraphics, int x, int y, int size) {
        int width = Math.max(1, Math.round(size * (float) BAG_WIDTH / BAG_HEIGHT));
        RenderSystem.enableBlend();
        guiGraphics.blit(BAG, x + (size - width) / 2, y, width, size, BAG_U, BAG_V, BAG_WIDTH, BAG_HEIGHT, 16, 16);
        RenderSystem.disableBlend();
    }

    void render(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY) {
        this.limitToBalance(balance());
        int right = this.x + WIDTH;
        int bottom = this.y + HEIGHT;
        int fill = GearscopeStyle.color(StyleColor.POPUP_FILL);
        int light = GearscopeStyle.color(StyleColor.POPUP_LIGHT);
        int dark = GearscopeStyle.color(StyleColor.POPUP_DARK);
        guiGraphics.fill(this.x + 1, this.y + 1, right - 1, bottom - 1, fill);
        guiGraphics.renderOutline(this.x, this.y, WIDTH, HEIGHT, GearscopeStyle.color(StyleColor.POPUP_BORDER));
        guiGraphics.fill(this.x + 1, this.y + 1, right - 2, this.y + 2, light);
        guiGraphics.fill(this.x + 1, this.y + 2, this.x + 2, bottom - 2, light);
        guiGraphics.fill(right - 2, this.y + 1, right - 1, bottom - 1, dark);
        guiGraphics.fill(this.x + 1, bottom - 2, right - 2, bottom - 1, dark);
        this.renderPointer(guiGraphics, fill);

        for (int row = 0; row < COINS.length; row++) {
            int rowY = this.y + ROW_Y + row * ROW_STEP;
            // Drawn as a texture: a rendered item would lie in front of the item on the cursor.
            RenderSystem.enableBlend();
            guiGraphics.blit(COINS[row], this.x + COIN_X, rowY, 0, 0, COIN_SIZE, COIN_SIZE, COIN_SIZE, COIN_SIZE);
            RenderSystem.disableBlend();
            this.renderField(guiGraphics, font, this.x + FIELD_X, rowY + 1, this.counts[row]);
            // The arrow under the mouse last, so its frame also covers the shared line.
            boolean upHovered = this.isOverArrow(mouseX, mouseY, row, true);
            this.renderArrow(guiGraphics, mouseX, mouseY, row, !upHovered);
            this.renderArrow(guiGraphics, mouseX, mouseY, row, upHovered);
        }
        this.renderExtract(guiGraphics, this.canExtract(), this.isOverExtract(mouseX, mouseY));
    }

    /** Small pointer from the window to the middle of the button, open towards the window. */
    private void renderPointer(GuiGraphics guiGraphics, int fill) {
        int border = GearscopeStyle.color(StyleColor.POPUP_BORDER);
        int centerX = Mth.clamp(this.layout.purseButtonX + this.layout.purseButtonSize / 2, this.x + GAP + 1, this.x + WIDTH - GAP - 2);
        for (int i = 0; i < GAP; i++) {
            int rowY = this.above ? this.y + HEIGHT + GAP - 1 - i : this.y - GAP + i;
            guiGraphics.fill(centerX - i, rowY, centerX + i + 1, rowY + 1, border);
            if (i > 0) {
                guiGraphics.fill(centerX - i + 1, rowY, centerX + i, rowY + 1, fill);
            }
        }
        // Frame and bevel line of the window behind the pointer.
        int openY = this.above ? this.y + HEIGHT - 2 : this.y;
        guiGraphics.fill(centerX - GAP + 1, openY, centerX + GAP, openY + 2, fill);
    }

    private void renderField(GuiGraphics guiGraphics, Font font, int fieldX, int fieldY, int count) {
        int right = fieldX + FIELD_WIDTH;
        int bottom = fieldY + FIELD_HEIGHT;
        int dark = GearscopeStyle.color(StyleColor.POPUP_FIELD_DARK);
        int light = GearscopeStyle.color(StyleColor.POPUP_FIELD_LIGHT);
        guiGraphics.fill(fieldX + 1, fieldY + 1, right - 1, bottom - 1, GearscopeStyle.color(StyleColor.POPUP_FIELD));
        guiGraphics.fill(fieldX, fieldY, right, fieldY + 1, dark);
        guiGraphics.fill(fieldX, fieldY + 1, fieldX + 1, bottom, dark);
        guiGraphics.fill(right - 1, fieldY + 1, right, bottom, light);
        guiGraphics.fill(fieldX + 1, bottom - 1, right - 1, bottom, light);
        String text = Integer.toString(count);
        guiGraphics.drawString(font, text, right - 2 - font.width(text), fieldY + 3, GearscopeStyle.color(StyleColor.POPUP_TEXT), true);
    }

    private void renderArrow(GuiGraphics guiGraphics, int mouseX, int mouseY, int row, boolean up) {
        int boxX = this.x + ARROW_X;
        int boxY = this.arrowY(row, up);
        boolean enabled = this.possibleChange(row, up, 1) > 0;
        boolean hovered = enabled && this.isOverArrow(mouseX, mouseY, row, up);
        renderBox(guiGraphics, boxX, boxY, ARROW_WIDTH, ARROW_HEIGHT, hovered);
        int color = arrowColor(enabled, hovered);
        int centerX = boxX + ARROW_WIDTH / 2;
        for (int i = 0; i < 3; i++) {
            int half = up ? i : 2 - i;
            guiGraphics.fill(centerX - half, boxY + 2 + i, centerX + half + 1, boxY + 3 + i, color);
        }
    }

    private void renderExtract(GuiGraphics guiGraphics, boolean enabled, boolean mouseOver) {
        int boxX = this.x + EXTRACT_X;
        int boxY = this.y + EXTRACT_Y;
        boolean hovered = enabled && mouseOver;
        renderBox(guiGraphics, boxX, boxY, EXTRACT_WIDTH, EXTRACT_HEIGHT, hovered);
        int color = arrowColor(enabled, hovered);
        int centerX = boxX + EXTRACT_WIDTH / 2;
        guiGraphics.fill(centerX - 1, boxY + 2, centerX + 2, boxY + 5, color);
        for (int i = 0; i < 4; i++) {
            guiGraphics.fill(centerX - (3 - i), boxY + 5 + i, centerX + (3 - i) + 1, boxY + 6 + i, color);
        }
    }

    /** Same look as the buttons of other mods. */
    static void renderBox(GuiGraphics guiGraphics, int x, int y, int width, int height, boolean hovered) {
        guiGraphics.fill(x, y, x + width, y + height, GearscopeStyle.color(hovered ? StyleColor.MOD_BUTTON_HOVER_FILL : StyleColor.MOD_BUTTON_FILL));
        guiGraphics.renderOutline(x, y, width, height, GearscopeStyle.color(hovered ? StyleColor.MOD_BUTTON_HOVER_BORDER : StyleColor.MOD_BUTTON_BORDER));
    }

    private static int arrowColor(boolean enabled, boolean hovered) {
        return GearscopeStyle.color(!enabled ? StyleColor.ARROW_DISABLED : hovered ? StyleColor.ARROW_HOVER : StyleColor.ARROW);
    }

    // --- Tooltips (at the absolute mouse position) ---

    void renderButtonTooltip(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY) {
        CoinPurse purse = GearscopeServices.coinPurse();
        if (purse == null) {
            return;
        }
        Component title = Component.translatable("gui.numismaticoverhaul.purse_title").withColor(purse.goldColor());
        Component hint = Component.translatable("gearscope.purse.store_hint").withStyle(ChatFormatting.GRAY);
        guiGraphics.renderTooltip(font, List.of(title, hint), Optional.of(purse.tooltip(balance())), mouseX, mouseY);
    }

    /** Tooltip of the part of the open window at {@code relX/relY}, if it has one. */
    void renderTooltip(GuiGraphics guiGraphics, Font font, double relX, double relY, int mouseX, int mouseY) {
        if (this.isOverExtract(relX, relY)) {
            guiGraphics.renderComponentTooltip(font, List.of(Component.translatable("gearscope.purse.withdraw"),
                    Component.translatable("gearscope.purse.withdraw_all_hint").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
            return;
        }
        for (int row = 0; row < COINS.length; row++) {
            if (this.isOverArrow(relX, relY, row, true) || this.isOverArrow(relX, relY, row, false)) {
                guiGraphics.renderTooltip(font, Component.translatable("gearscope.purse.step_hint").withStyle(ChatFormatting.GRAY), mouseX, mouseY);
                return;
            }
        }
    }
}
