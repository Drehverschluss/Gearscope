package com.drehverschluss.gearscope.client;

import com.drehverschluss.gearscope.Gearscope;
import com.drehverschluss.gearscope.client.attributes.AttributeListPanel;
import com.drehverschluss.gearscope.client.style.GearscopeStyles;
import com.drehverschluss.gearscope.client.style.SlotGroup;
import com.drehverschluss.gearscope.client.style.StyleColor;
import com.drehverschluss.gearscope.client.style.StyleDefinition;
import com.drehverschluss.gearscope.core.AccessoryPlacement;
import com.drehverschluss.gearscope.core.AccessorySlotSpec;
import com.drehverschluss.gearscope.core.GearscopeLayout;
import com.drehverschluss.gearscope.core.GearscopeServices;
import com.drehverschluss.gearscope.core.RenderToggleSlot;
import com.drehverschluss.gearscope.core.ToggleableSlot;
import com.drehverschluss.gearscope.menu.GearscopeMenu;
import com.drehverschluss.gearscope.network.AccessoryQuickMoveOrderPayload;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;
import yalter.mousetweaks.api.MouseTweaksDisableWheelTweak;

/**
 * Gearscope screen: the background texture, a frame around every visible slot, the real player figure on
 * the pedestal, the Accessories slots (body places, sidebars, group tabs, cosmetic toggle) and the attribute
 * list. All positions come from layout.json. Visibility of accessory slots is decided here, on the client only.
 * <p>
 * {@link MouseTweaksDisableWheelTweak}: Mouse Tweaks' wheel tweak does not get along with Accessories slots,
 * so it is switched off here (dragging tweaks stay on). The annotation type is compile-only; without Mouse
 * Tweaks the JVM simply ignores it when the class is loaded or reflected on.
 */
@MouseTweaksDisableWheelTweak
public class GearscopeScreen extends AbstractContainerScreen<GearscopeMenu> {
    private static final ResourceLocation COSMETIC_ICON =
            ResourceLocation.fromNamespaceAndPath("accessories", "textures/gui/theme/cosmetic_rainbow_icon.png");
    private static final ResourceLocation TAB_UNKNOWN_ICON = Gearscope.id("textures/gui/tab_unknown.png");
    // Accessories' own toggle texture; position and size as in its screens (top right of the slot).
    private static final ResourceLocation RENDER_TOGGLE_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("accessories", "textures/gui/theme/light/button_toggle_rounded.png");
    private static final int RENDER_TOGGLE_SIZE = 5;
    private static final int RENDER_TOGGLE_OFFSET_X = 13;
    private static final int RENDER_TOGGLE_OFFSET_Y = -2;
    // Above slot items and their count (z 150-200), below the item on the cursor (z 232).
    private static final float RENDER_TOGGLE_Z = 210.0F;
    // The purse window is drawn with depth test, so it needs the real depth: above the items in the slots (100 + 150) and
    // their counts (100 + 200), below the item on the cursor (232 + 150).
    private static final float PURSE_WINDOW_Z = 320.0F;
    // Places with this name prefix form the side strips (style slot group "strips").
    public static final String STRIP_PREFIX = "strip_";

    private enum Arrow { UP, DOWN, LEFT, RIGHT }

    // The layout this screen and its menu's slot positions were built with (the menu is created first, by the super
    // constructor, so this.menu is set here).
    private final GearscopeLayout layout = this.menu.layout();
    // Tabs (Accessories groups) that have at least one slot without a fixed place, in display order.
    private final List<String> tabs = new ArrayList<>();
    private final Map<String, Integer> tabSlotCounts = new HashMap<>();
    private final Map<String, ResourceLocation> tabIcons = new HashMap<>();
    // Style slot group of each accessory slot (by menu index): body places and strips, or group tabs.
    private final Map<Integer, SlotGroup> accessoryGroups = new HashMap<>();
    private final boolean hasAccessories;
    private final AttributeListPanel attributePanel = new AttributeListPanel(this.layout);
    private final EffectTiles effectTiles = new EffectTiles(this.layout);
    // When this screen directly replaces another Gearscope screen (slots changed, other layout), the window stays open.
    private final PurseWindow purse = new PurseWindow(this.layout,
            Minecraft.getInstance().screen instanceof GearscopeScreen previous ? previous.purse : null);

    private float xMouse;
    private float yMouse;
    // Set after a click on a render toggle: the following drag and release belong to that click, not to a slot.
    private boolean swallowUntilRelease;
    // Mouse buttons (bits) pressed on the purse window: their drag and release belong to the window.
    private int purseMouseButtons;
    // Whether the player closed the screen (Esc / keys); otherwise the server or another screen replaced it.
    private boolean closedByPlayer;
    // Set while a screen that returns to this one (the settings screen) is being opened.
    private boolean openingChildScreen;
    // After a child screen: the release of the click that closed it ("Done") arrives here; with an item on the cursor
    // and the mouse outside the frame, vanilla would drop the item. Cleared by the next click on this screen.
    private boolean swallowReleaseAfterChild;

    public GearscopeScreen(GearscopeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = this.layout.screenWidth;
        this.imageHeight = this.layout.screenHeight;
        this.hasAccessories = !menu.accessoryEntries().isEmpty();

        for (GearscopeMenu.AccessoryEntry entry : menu.accessoryEntries()) {
            AccessoryPlacement placement = entry.placement();
            this.accessoryGroups.put(entry.slot().index, placement.isInTab() ? SlotGroup.TAB_SLOTS
                    : placement.isPlaced() && placement.place().startsWith(STRIP_PREFIX) ? SlotGroup.STRIPS : SlotGroup.PLACES);
            if (!entry.meta().cosmetic() && placement.isInTab()) {
                if (!this.tabSlotCounts.containsKey(placement.tab())) {
                    this.tabs.add(placement.tab());
                }
                this.tabSlotCounts.merge(placement.tab(), 1, Integer::sum);
            }
            if (entry.slot() instanceof ToggleableSlot toggleable) {
                toggleable.gearscope$setVisibility(() -> this.isAccessoryVisible(entry));
            }
        }
        // Cosmetic armor replaces the vanilla armor slots at the same positions while cosmetic mode is on.
        if (!menu.cosmeticArmorSlots().isEmpty()) {
            for (Slot slot : menu.armorSlots()) {
                if (slot instanceof ToggleableSlot toggleable) {
                    toggleable.gearscope$setVisibility(() -> !GearscopeClientState.cosmeticMode);
                }
            }
            for (Slot slot : menu.cosmeticArmorSlots()) {
                if (slot instanceof ToggleableSlot toggleable) {
                    toggleable.gearscope$setVisibility(() -> GearscopeClientState.cosmeticMode);
                }
            }
        }
        GearscopeClientState.tabScroll = Mth.clamp(GearscopeClientState.tabScroll, 0, this.maxTabScroll());
        this.sendAccessoryQuickMoveOrder();
    }

    @Override
    protected void init() {
        // Lower the GUI scale while Gearscope is open if it would not fit (restored in removed()); the
        // window size may have changed, so always use the current GUI size from here on.
        GuiScaleOverride.apply(this.minecraft, this.imageWidth, this.imageHeight);
        this.width = this.minecraft.getWindow().getGuiScaledWidth();
        this.height = this.minecraft.getWindow().getGuiScaledHeight();
        super.init();
        // Back from the settings screen with another style: move the slots before the next frame is drawn.
        if (this.isLayoutOutdated()) {
            this.minecraft.tell(() -> {
                if (this.minecraft.screen == this && this.isLayoutOutdated()) {
                    this.rebuildWithCurrentLayout();
                }
            });
        }
    }

    // --- Layout changes (style switched, layout.json reloaded) ---

    /**
     * Whether the style or layout.json changed since this screen was built. Not while resource packs are being loaded:
     * the built-in original style stands in meanwhile, the real one follows when the reload is done.
     */
    private boolean isLayoutOutdated() {
        return GearscopeStyles.isLoaded() && this.minecraft.getOverlay() == null && GearscopeLayout.current() != this.layout;
    }

    /**
     * Moves the slots of the open menu to the current layout and shows a new screen for the same menu. Only the client
     * is involved: no item moves, the server keeps the same menu (same container id), and the new screen replaces this
     * one like the settings screen does, without closing the menu.
     */
    private void rebuildWithCurrentLayout() {
        if (this.minecraft.player == null) {
            return;
        }
        this.menu.applyLayout(GearscopeLayout.current());
        GearscopeScreen next = new GearscopeScreen(this.menu, this.minecraft.player.getInventory(), this.title);
        next.swallowReleaseAfterChild = this.swallowReleaseAfterChild;
        next.purseMouseButtons = this.purseMouseButtons;
        next.closedByPlayer = false;
        this.openingChildScreen = true;
        try {
            this.minecraft.setScreen(next);
        } finally {
            this.openingChildScreen = false;
        }
    }

    /**
     * Shows a screen that later returns to this one (like JEI's recipe screen): the menu stays open on the server and
     * on the client, so the carried item, the crafting grid and its result stay where they are.
     */
    public void openChildScreen(Screen child) {
        this.openingChildScreen = true;
        try {
            this.minecraft.setScreen(child);
        } finally {
            this.openingChildScreen = false;
        }
        this.swallowReleaseAfterChild = true;
    }

    @Override
    public void removed() {
        if (this.openingChildScreen) {
            // Not AbstractContainerScreen#removed: it would tell the menu it was closed (the client clears the crafting
            // result then, and the server would not send it again). Only the GUI scale goes back to normal.
            GuiScaleOverride.restore(this.minecraft);
            return;
        }
        super.removed();
        GuiScaleOverride.restore(this.minecraft);
        if (!this.closedByPlayer) {
            GearscopeReturn.gearscopeClosedBySomethingElse();
        }
    }

    @Override
    public void onClose() {
        // Esc, the inventory key or the Gearscope key: the player leaves Gearscope, nothing should return to it.
        this.closedByPlayer = true;
        super.onClose();
    }

    /** The layout this screen and its menu's slot positions were built with. */
    public GearscopeLayout layout() {
        return this.layout;
    }

    // --- Accessory slot visibility ---

    private boolean isAccessoryVisible(GearscopeMenu.AccessoryEntry entry) {
        if (entry.meta().cosmetic() != GearscopeClientState.cosmeticMode) {
            return false;
        }
        AccessoryPlacement placement = entry.placement();
        if (placement.isPlaced()) {
            return true;
        }
        if (placement.isInTab()) {
            return placement.tab().equals(this.currentTab())
                    && placement.tabPosition() / this.layout.tabSlotsPerPage == this.currentPage(placement.tab());
        }
        return false;
    }

    @Nullable
    private String currentTab() {
        String selected = GearscopeClientState.selectedTab;
        if (selected != null && this.tabSlotCounts.containsKey(selected)) {
            return selected;
        }
        return this.tabs.isEmpty() ? null : this.tabs.get(0);
    }

    private int pageCount(String tab) {
        int count = this.tabSlotCounts.getOrDefault(tab, 0);
        return Math.max(1, Mth.positiveCeilDiv(count, this.layout.tabSlotsPerPage));
    }

    private int currentPage(String tab) {
        return Mth.clamp(GearscopeClientState.TAB_PAGES.getOrDefault(tab, 0), 0, this.pageCount(tab) - 1);
    }

    private int maxTabScroll() {
        return Math.max(0, this.tabs.size() - this.layout.tabsVisible);
    }

    /**
     * Shift-click into accessories tries body places first, then the sidebars, then the tabs. Only the
     * client knows the layout, so it tells the server the order.
     */
    private void sendAccessoryQuickMoveOrder() {
        int[] order = this.menu.accessoryEntries().stream()
                .filter(entry -> !entry.meta().cosmetic())
                .sorted(Comparator.comparingLong(this::quickMovePriority))
                .mapToInt(entry -> entry.slot().index)
                .toArray();
        if (order.length == 0) {
            return;
        }
        this.menu.setAccessoryQuickMoveOrder(order);
        PacketDistributor.sendToServer(new AccessoryQuickMoveOrderPayload(this.menu.containerId, order));
    }

    private long quickMovePriority(GearscopeMenu.AccessoryEntry entry) {
        AccessoryPlacement placement = entry.placement();
        if (placement.isPlaced()) {
            return this.layout.places.indexOf(this.layout.place(placement.place()));
        }
        if (placement.isInTab()) {
            return 1_000_000L + this.tabs.indexOf(placement.tab()) * 100_000L + placement.tabPosition();
        }
        return Long.MAX_VALUE;
    }

    // --- Rendering ---

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // Title and "Inventory" labels are intentionally not drawn. Drawn here (relative to the panel) so the
        // render toggles sit above the slot items but below the item on the cursor.
        if (this.hasAccessories) {
            this.renderRenderToggles(guiGraphics, mouseX, mouseY);
        }
        if (this.purse.isOpen()) {
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(0.0F, 0.0F, PURSE_WINDOW_Z);
            this.purse.render(guiGraphics, this.font, mouseX - this.leftPos, mouseY - this.topPos);
            guiGraphics.pose().popPose();
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // Decided every frame, so a config change or more effects than fit above the frame apply right away.
        this.attributePanel.setEffectMode(this.effectMode());
        this.attributePanel.setResistanceMode(GearscopeClientConfig.RESISTANCE_DISPLAY.get());
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.xMouse = mouseX;
        this.yMouse = mouseY;
        if (this.isOverPurseWindow(mouseX, mouseY)) {
            // Nothing below the window may show a tooltip.
            if (this.menu.getCarried().isEmpty()) {
                this.purse.renderTooltip(guiGraphics, this.font, mouseX - this.leftPos, mouseY - this.topPos, mouseX, mouseY);
            }
            return;
        }
        Slot toggleSlot = this.menu.getCarried().isEmpty() ? this.renderToggleAt(mouseX, mouseY) : null;
        MobEffectInstance hoveredEffect = this.menu.getCarried().isEmpty() ? this.effectTileAt(mouseX, mouseY) : null;
        if (hoveredEffect != null) {
            guiGraphics.renderTooltip(this.font, ActiveEffects.tooltip(hoveredEffect, this.font), mouseX, mouseY);
        } else if (toggleSlot != null) {
            boolean shown = ((RenderToggleSlot) toggleSlot).gearscope$rendersOnCharacter();
            guiGraphics.renderTooltip(this.font, Component.translatable("accessories.display.toggle." + (shown ? "hide" : "show")), mouseX, mouseY);
        } else {
            this.renderTooltip(guiGraphics, mouseX, mouseY);
            this.renderWidgetTooltips(guiGraphics, mouseX, mouseY);
        }
        if (this.hoveredSlot == null && this.menu.getCarried().isEmpty()) {
            this.attributePanel.renderTooltip(guiGraphics, this.leftPos, this.topPos, mouseX, mouseY);
        }
    }

    @Override
    protected void containerTick() {
        // Style changed while Gearscope is open (style button, F3+T, an edited config file ...).
        if (this.isLayoutOutdated()) {
            this.rebuildWithCurrentLayout();
            return;
        }
        this.attributePanel.tick();
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int left = this.leftPos;
        int top = this.topPos;
        if (this.isOverPurseWindow(mouseX, mouseY)) {
            // Nothing below the window looks hovered.
            mouseX = Integer.MIN_VALUE / 2;
            mouseY = Integer.MIN_VALUE / 2;
        }

        // Background of the active style (3x resolution by default), scaled to the screen size; linear filtering suits a
        // painting, nearest suits pixel art. Read every frame, so a style change applies right away.
        StyleDefinition style = GearscopeStyles.active();
        StyleDefinition.Background background = style.background(this.layout);
        this.minecraft.getTextureManager().getTexture(background.texture()).setFilter(style.linearFilter(), false);
        guiGraphics.blit(background.texture(), left, top, this.imageWidth, this.imageHeight, 0, 0,
                background.width(), background.height(), background.width(), background.height());
        this.attributePanel.render(guiGraphics, left, top, mouseX, mouseY);
        this.renderCraftingArrow(guiGraphics);

        // Player figure standing on the pedestal; Accessories draws equipped (or cosmetic) accessories on it
        // through its own render layer.
        int boxX1 = left + this.layout.playerBoxX1();
        int boxY1 = top + this.layout.playerBoxY1();
        InventoryScreen.renderEntityInInventoryFollowsMouse(guiGraphics,
                boxX1, boxY1, boxX1 + this.layout.playerBoxWidth, boxY1 + this.layout.playerBoxHeight,
                this.layout.playerScale, this.layout.playerYOffset,
                this.xMouse, this.yMouse, this.minecraft.player);

        // Frame under every visible slot (none for empty places), from the style's texture for the slot's group (none
        // if the background draws that group), centered on the item area in the style's slot size; cosmetic slots use
        // the cosmetic texture, or the 18x18 tray cell where their group is drawn by the background.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (Slot slot : this.menu.slots) {
            if (slot.isActive()) {
                boolean cosmetic = slot instanceof ToggleableSlot toggleable && toggleable.gearscope$isCosmetic();
                StyleDefinition.SlotFrame frame = style.slotFrame(this.slotGroup(slot), cosmetic);
                if (frame != null) {
                    int size = frame.size();
                    guiGraphics.blit(frame.texture(), left + slot.x - frame.offset(), top + slot.y - frame.offset(), 0, 0, size, size, size, size);
                }
            }
        }
        RenderSystem.disableBlend();

        if (this.hasAccessories) {
            this.renderCosmeticButton(guiGraphics, mouseX, mouseY);
            this.renderTabs(guiGraphics, mouseX, mouseY);
        }
        this.renderModButtons(guiGraphics, mouseX, mouseY);
        this.renderPurseButton(guiGraphics, mouseX, mouseY);

        // Effect tiles above the frame (effect display TOP), drawn with the background so items stay on top.
        if (this.effectMode() == EffectDisplayMode.TOP) {
            List<MobEffectInstance> effects = ActiveEffects.visible(this.minecraft.player);
            this.effectTiles.render(guiGraphics, this.font, effects,
                    this.effectTiles.tileRects(effects.size(), left, top, this.imageWidth));
        }
    }

    /** The style slot group of a menu slot (see the slot order in GearscopeMenu). */
    private SlotGroup slotGroup(Slot slot) {
        int index = slot.index;
        if (index == GearscopeMenu.RESULT_SLOT) {
            return SlotGroup.RESULT;
        }
        if (index < GearscopeMenu.CRAFT_SLOT_END) {
            return SlotGroup.CRAFTING;
        }
        if (index < GearscopeMenu.ARMOR_SLOT_END) {
            return SlotGroup.ARMOR;
        }
        if (index == GearscopeMenu.OFFHAND_SLOT) {
            return SlotGroup.OFFHAND;
        }
        if (index < GearscopeMenu.INV_SLOT_END) {
            return SlotGroup.INVENTORY;
        }
        if (index < GearscopeMenu.HOTBAR_SLOT_END) {
            return SlotGroup.HOTBAR;
        }
        // Accessory slots; the cosmetic armor slots after them sit in the armor places.
        return this.accessoryGroups.getOrDefault(index, SlotGroup.ARMOR);
    }

    // --- Effects ---

    /**
     * The configured effect display; TOP becomes SCROLL_TAB when the tiles do not fit above the frame (checked after
     * the automatic GUI scaling, i.e. with the current screen position).
     */
    private EffectDisplayMode effectMode() {
        EffectDisplayMode mode = GearscopeClientConfig.EFFECT_DISPLAY.get();
        if (mode == EffectDisplayMode.TOP && this.minecraft.player != null
                && !this.effectTiles.fits(ActiveEffects.visible(this.minecraft.player).size(), this.imageWidth, this.topPos)) {
            return EffectDisplayMode.SCROLL_TAB;
        }
        return mode;
    }

    @Nullable
    private MobEffectInstance effectTileAt(double mouseX, double mouseY) {
        if (this.minecraft.player == null || this.effectMode() != EffectDisplayMode.TOP) {
            return null;
        }
        List<MobEffectInstance> effects = ActiveEffects.visible(this.minecraft.player);
        return EffectTiles.effectAt(effects, this.effectTiles.tileRects(effects.size(), this.leftPos, this.topPos, this.imageWidth),
                mouseX, mouseY);
    }

    /** Screen areas of the effect tile rows (effect display TOP), so JEI keeps its overlays off them. */
    public List<Rect2i> effectExclusionAreas() {
        if (this.minecraft == null || this.minecraft.player == null || this.effectMode() != EffectDisplayMode.TOP) {
            return List.of();
        }
        return this.effectTiles.rowAreas(ActiveEffects.visible(this.minecraft.player).size(), this.leftPos, this.topPos, this.imageWidth);
    }

    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int guiLeft, int guiTop, int mouseButton) {
        // A click on an effect tile must not drop the carried item like a click outside the screen.
        return super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop, mouseButton) && this.effectTileAt(mouseX, mouseY) == null
                && !this.isOverPurseWindow(mouseX, mouseY);
    }

    // --- Coin purse (Numismatic Overhaul) ---

    private boolean isOverPurseWindow(double mouseX, double mouseY) {
        return this.purse.contains(mouseX - this.leftPos, mouseY - this.topPos);
    }

    /**
     * The mouse belongs to the purse window over its whole area, so no slot below it is ever hovered. Vanilla and every mod
     * that asks for the slot under the mouse (getSlotUnderMouse, findSlot) end up here: no highlight, tooltip, click,
     * drag, number key, Q or F. The slots themselves stay as they are, so they work again as soon as the window is closed.
     */
    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return super.isHovering(x, y, width, height, mouseX, mouseY) && !this.isOverPurseWindow(mouseX, mouseY);
    }

    /** Same look as the mod buttons; stays highlighted while the window is open. */
    private void renderPurseButton(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (this.purse.available()) {
            int x = this.leftPos + this.layout.purseButtonX;
            int y = this.topPos + this.layout.purseButtonY;
            int size = this.layout.purseButtonSize;
            PurseWindow.renderBox(guiGraphics, x, y, size, size, this.purse.isOpen() || this.isOverPurseButton(mouseX, mouseY));
            PurseWindow.renderBag(guiGraphics, x + 1, y + 1, size - 2);
        }
    }

    private boolean isOverPurseButton(double mouseX, double mouseY) {
        return this.isOver(mouseX, mouseY, this.layout.purseButtonX, this.layout.purseButtonY, this.layout.purseButtonSize, this.layout.purseButtonSize)
                && this.purse.available();
    }

    /**
     * Mouse press on the open purse window. Like {@link #clickRenderToggle} called from an early listener, so neither
     * other mods nor the slots and buttons below the window see it, and again from mouseClicked as a fallback.
     */
    public boolean pressPurseWindow(double mouseX, double mouseY, int button) {
        this.purseMouseButtons &= ~(1 << button);
        if (!this.isOverPurseWindow(mouseX, mouseY)) {
            return false;
        }
        this.swallowReleaseAfterChild = false;
        this.purseMouseButtons |= 1 << button;
        if (button == 0) {
            this.purse.click(mouseX - this.leftPos, mouseY - this.topPos);
        }
        return true;
    }

    /** Whether this drag started on the purse window. */
    public boolean isPurseWindowDrag(int button) {
        return (this.purseMouseButtons & 1 << button) != 0;
    }

    /** Release of a press that started on the purse window, wherever the mouse is now (never drops the carried item). */
    public boolean releasePurseWindow(int button) {
        boolean pressed = this.isPurseWindowDrag(button);
        this.purseMouseButtons &= ~(1 << button);
        return pressed;
    }

    /** Whether the mouse wheel is over the purse window, which has no use for it. */
    public boolean blocksScroll(double mouseX, double mouseY) {
        return this.isOverPurseWindow(mouseX, mouseY);
    }

    // --- Render toggles (Accessories' per-slot "show on character" switch) ---

    /**
     * The 5x5 toggle at the top right of every visible accessory slot (functional and cosmetic, like Accessories'
     * own screen), drawn with Accessories' rounded toggle texture. Its light theme is used because its on/off
     * states are clearly different on the dark wood.
     */
    private void renderRenderToggles(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0F, 0.0F, RENDER_TOGGLE_Z);
        RenderSystem.enableBlend();
        for (GearscopeMenu.AccessoryEntry entry : this.menu.accessoryEntries()) {
            Slot slot = entry.slot();
            if (slot instanceof RenderToggleSlot toggle && slot.isActive()) {
                int x = slot.x + RENDER_TOGGLE_OFFSET_X;
                int y = slot.y + RENDER_TOGGLE_OFFSET_Y;
                boolean hovered = this.isOver(mouseX, mouseY, x, y, RENDER_TOGGLE_SIZE, RENDER_TOGGLE_SIZE);
                // Texture rows: shown, shown + hovered, hidden, hidden + hovered.
                int state = (toggle.gearscope$rendersOnCharacter() ? 0 : 2) + (hovered ? 1 : 0);
                drawNinePatch(guiGraphics, RENDER_TOGGLE_TEXTURE, x, y, RENDER_TOGGLE_SIZE, RENDER_TOGGLE_SIZE, state * 64);
            }
        }
        RenderSystem.disableBlend();
        guiGraphics.pose().popPose();
    }

    @Nullable
    private Slot renderToggleAt(double mouseX, double mouseY) {
        if (!this.hasAccessories) {
            return null;
        }
        for (GearscopeMenu.AccessoryEntry entry : this.menu.accessoryEntries()) {
            Slot slot = entry.slot();
            if (slot instanceof RenderToggleSlot && slot.isActive() && this.isOver(mouseX, mouseY,
                    slot.x + RENDER_TOGGLE_OFFSET_X, slot.y + RENDER_TOGGLE_OFFSET_Y, RENDER_TOGGLE_SIZE, RENDER_TOGGLE_SIZE)) {
                return slot;
            }
        }
        return null;
    }

    /**
     * Draws one 64x64 cell (at {@code v}) of a 64x256 nine-patch texture with 3 px corners at any size; for sizes
     * below 6 px the corners are cut to fit, like the nine-patch renderer Accessories uses.
     */
    private static void drawNinePatch(GuiGraphics guiGraphics, ResourceLocation texture, int x, int y, int width, int height, int v) {
        int[] xs = ninePatchSpans(width);
        int[] ys = ninePatchSpans(height);
        int[] us = {0, 3, 64 - xs[2]};
        int[] vs = {v, v + 3, v + 64 - ys[2]};
        int[] uSizes = {xs[0], 58, xs[2]};
        int[] vSizes = {ys[0], 58, ys[2]};
        int drawY = y;
        for (int row = 0; row < 3; row++) {
            int drawX = x;
            for (int column = 0; column < 3; column++) {
                if (xs[column] > 0 && ys[row] > 0) {
                    guiGraphics.blit(texture, drawX, drawY, xs[column], ys[row], us[column], vs[row],
                            uSizes[column], vSizes[row], 64, 256);
                }
                drawX += xs[column];
            }
            drawY += ys[row];
        }
    }

    /** Widths of the first corner, the stretched middle and the last corner for a 3 px corner nine-patch. */
    private static int[] ninePatchSpans(int size) {
        int first = Math.min(3, (size + 1) / 2);
        int last = Math.min(3, size / 2);
        return new int[] {first, size - first - last, last};
    }

    /** Small gold arrow from the 2x2 grid down to the result slot. */
    private void renderCraftingArrow(GuiGraphics guiGraphics) {
        int centerX = this.leftPos + this.layout.resultX + 8;
        int y = this.topPos + this.layout.craftArrowY;
        for (int row = 0; row < 4; row++) {
            guiGraphics.fill(centerX - 3 + row, y + row, centerX + 4 - row, y + row + 1, GearscopeStyle.color(StyleColor.ARROW));
        }
    }

    // --- Buttons of other mods ---

    /** Same look as the cosmetic button: dark fill, gold frame (lighter while hovered), icon inside. */
    private void renderModButtons(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        List<GearscopeModButtons.ModButton> buttons = GearscopeModButtons.visible();
        int size = this.layout.modButtonSize;
        for (int i = 0; i < buttons.size(); i++) {
            int x = this.leftPos + this.layout.modButtonsX + i * this.layout.modButtonStep;
            int y = this.topPos + this.layout.modButtonsY;
            boolean hovered = mouseX >= x && mouseX < x + size && mouseY >= y && mouseY < y + size;
            guiGraphics.fill(x, y, x + size, y + size, hovered ? GearscopeStyle.color(StyleColor.MOD_BUTTON_HOVER_FILL) : GearscopeStyle.color(StyleColor.MOD_BUTTON_FILL));
            guiGraphics.renderOutline(x, y, size, size, hovered ? GearscopeStyle.color(StyleColor.MOD_BUTTON_HOVER_BORDER) : GearscopeStyle.color(StyleColor.MOD_BUTTON_BORDER));
            buttons.get(i).renderIcon(guiGraphics, x + 1, y + 1, size - 2);
        }
    }

    @Nullable
    private GearscopeModButtons.ModButton modButtonAt(int mouseX, int mouseY) {
        List<GearscopeModButtons.ModButton> buttons = GearscopeModButtons.visible();
        int size = this.layout.modButtonSize;
        for (int i = 0; i < buttons.size(); i++) {
            if (this.isOver(mouseX, mouseY, this.layout.modButtonsX + i * this.layout.modButtonStep, this.layout.modButtonsY, size, size)) {
                return buttons.get(i);
            }
        }
        return null;
    }

    private void renderCosmeticButton(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int x = this.leftPos + this.layout.cosmeticButtonX;
        int y = this.topPos + this.layout.cosmeticButtonY;
        int size = this.layout.cosmeticButtonSize;
        boolean active = GearscopeClientState.cosmeticMode;
        guiGraphics.fill(x, y, x + size, y + size, active ? GearscopeStyle.color(StyleColor.COSMETIC_ACTIVE_FILL) : GearscopeStyle.color(StyleColor.COSMETIC_FILL));
        guiGraphics.renderOutline(x, y, size, size, active ? GearscopeStyle.color(StyleColor.COSMETIC_ACTIVE_BORDER) : GearscopeStyle.color(StyleColor.COSMETIC_BORDER));
        guiGraphics.blit(COSMETIC_ICON, x + 1, y + 1, size - 2, size - 2, 0, 0, 32, 32, 32, 32);
    }

    private void renderTabs(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        String currentTab = this.currentTab();
        if (currentTab == null) {
            return;
        }
        int scroll = GearscopeClientState.tabScroll;
        int visible = Math.min(this.layout.tabsVisible, this.tabs.size() - scroll);
        for (int i = 0; i < visible; i++) {
            String tab = this.tabs.get(scroll + i);
            int relY = this.layout.tabY + i * this.layout.tabStep;
            int x = this.leftPos + this.layout.tabX;
            int y = this.topPos + relY;
            boolean selected = tab.equals(currentTab);
            boolean hovered = this.isOver(mouseX, mouseY, this.layout.tabX, relY, this.layout.tabWidth, this.layout.tabHeight);
            int fill = selected ? GearscopeStyle.color(StyleColor.TAB_SELECTED_FILL) : hovered ? GearscopeStyle.color(StyleColor.TAB_HOVER_FILL) : GearscopeStyle.color(StyleColor.TAB_FILL);
            guiGraphics.fill(x, y, x + this.layout.tabWidth, y + this.layout.tabHeight, fill);
            guiGraphics.renderOutline(x, y, this.layout.tabWidth, this.layout.tabHeight,
                    selected ? GearscopeStyle.color(StyleColor.TAB_SELECTED_BORDER) : GearscopeStyle.color(StyleColor.TAB_BORDER));
            // Group icons are plain textures (assets/<ns>/textures/<icon>.png), drawn whole into 8x8
            // regardless of their actual size.
            guiGraphics.blit(this.tabIconTexture(tab), x + 1, y + 2, 8, 8, 0, 0, 1, 1, 1, 1);
        }

        if (this.tabs.size() > this.layout.tabsVisible) {
            this.renderArrow(guiGraphics, mouseX, mouseY, this.layout.tabX, this.layout.tabScrollUpY, Arrow.UP, scroll > 0);
            this.renderArrow(guiGraphics, mouseX, mouseY, this.layout.tabX, this.layout.tabScrollDownY, Arrow.DOWN, scroll < this.maxTabScroll());
        }

        int pages = this.pageCount(currentTab);
        if (pages > 1) {
            int page = this.currentPage(currentTab);
            this.renderArrow(guiGraphics, mouseX, mouseY, this.layout.pagePrevX, this.layout.pageArrowY, Arrow.LEFT, page > 0);
            this.renderArrow(guiGraphics, mouseX, mouseY, this.layout.pageNextX, this.layout.pageArrowY, Arrow.RIGHT, page < pages - 1);
        }
    }

    private void renderArrow(GuiGraphics guiGraphics, int mouseX, int mouseY, int relX, int relY, Arrow arrow, boolean enabled) {
        int x = this.leftPos + relX;
        int y = this.topPos + relY;
        int width = this.layout.arrowWidth;
        int height = this.layout.arrowHeight;
        boolean hovered = enabled && this.isOver(mouseX, mouseY, relX, relY, width, height);
        int color = !enabled ? GearscopeStyle.color(StyleColor.ARROW_DISABLED) : hovered ? GearscopeStyle.color(StyleColor.ARROW_HOVER) : GearscopeStyle.color(StyleColor.ARROW);
        int centerX = x + width / 2;
        int centerY = y + height / 2;
        // Small 3-pixel triangles.
        for (int i = 0; i < 3; i++) {
            switch (arrow) {
                case UP -> guiGraphics.fill(centerX - i, y + 2 + i, centerX + i + 1, y + 3 + i, color);
                case DOWN -> guiGraphics.fill(centerX - (2 - i), y + 2 + i, centerX + (2 - i) + 1, y + 3 + i, color);
                case LEFT -> guiGraphics.fill(centerX - 1 + i, centerY - i, centerX + i, centerY + i + 1, color);
                case RIGHT -> guiGraphics.fill(centerX - 1 + i, centerY - (2 - i), centerX + i, centerY + (2 - i) + 1, color);
            }
        }
    }

    private void renderWidgetTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (!this.menu.getCarried().isEmpty()) {
            return;
        }
        if (this.isOverPurseButton(mouseX, mouseY)) {
            this.purse.renderButtonTooltip(guiGraphics, this.font, mouseX, mouseY);
            return;
        }
        GearscopeModButtons.ModButton modButton = this.modButtonAt(mouseX, mouseY);
        if (modButton != null) {
            guiGraphics.renderComponentTooltip(this.font, modButton.tooltipLines(), mouseX, mouseY);
            return;
        }
        if (this.hoveredSlot instanceof ToggleableSlot toggleable && !this.hoveredSlot.hasItem()) {
            List<Component> tooltip = toggleable.gearscope$emptySlotTooltip();
            if (!tooltip.isEmpty()) {
                guiGraphics.renderComponentTooltip(this.font, tooltip, mouseX, mouseY);
                return;
            }
        }
        if (!this.hasAccessories) {
            return;
        }
        Component tooltip = this.widgetTooltip(mouseX, mouseY);
        if (tooltip != null) {
            guiGraphics.renderTooltip(this.font, tooltip, mouseX, mouseY);
        }
    }

    @Nullable
    private Component widgetTooltip(int mouseX, int mouseY) {
        int size = this.layout.cosmeticButtonSize;
        if (this.isOver(mouseX, mouseY, this.layout.cosmeticButtonX, this.layout.cosmeticButtonY, size, size)) {
            return Component.translatable("gearscope.cosmetic_slots");
        }
        String tab = this.tabAt(mouseX, mouseY);
        if (tab != null) {
            return tabName(tab);
        }
        String currentTab = this.currentTab();
        if (currentTab != null && this.pageCount(currentTab) > 1
                && (this.isOverArrow(mouseX, mouseY, this.layout.pagePrevX, this.layout.pageArrowY)
                || this.isOverArrow(mouseX, mouseY, this.layout.pageNextX, this.layout.pageArrowY))) {
            return Component.translatable("gearscope.page", this.currentPage(currentTab) + 1, this.pageCount(currentTab));
        }
        return null;
    }

    private Component tabName(String tab) {
        if (AccessorySlotSpec.UNSORTED_GROUP.equals(tab)) {
            return Component.translatable("gearscope.tab.other");
        }
        return Component.translatable(GearscopeServices.slotSource().groupTranslationKey(this.minecraft.level, tab));
    }

    /** The group's icon texture, or Gearscope's fallback for "Other" and for icons whose texture is missing. */
    private ResourceLocation tabIconTexture(String tab) {
        return this.tabIcons.computeIfAbsent(tab, key -> {
            if (AccessorySlotSpec.UNSORTED_GROUP.equals(key)) {
                return TAB_UNKNOWN_ICON;
            }
            ResourceLocation icon = GearscopeServices.slotSource().groupIcon(this.minecraft.level, key);
            if (icon == null) {
                return TAB_UNKNOWN_ICON;
            }
            ResourceLocation texture = icon.withPath(path -> "textures/" + path + ".png");
            return this.minecraft.getResourceManager().getResource(texture).isPresent() ? texture : TAB_UNKNOWN_ICON;
        });
    }

    // --- Input ---

    /**
     * Click on an accessory slot's render toggle. Called from a high-priority mouse-pressed listener (so neither
     * the slot nor Mouse Tweaks sees the click) and again from mouseClicked as a fallback.
     */
    public boolean clickRenderToggle(double mouseX, double mouseY, int button) {
        if (button != 0 || !this.hasAccessories) {
            return false;
        }
        Slot slot = this.renderToggleAt(mouseX, mouseY);
        if (slot == null) {
            return false;
        }
        ((RenderToggleSlot) slot).gearscope$toggleRendering();
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        this.swallowUntilRelease = true;
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        this.swallowReleaseAfterChild = false;
        if (this.pressPurseWindow(mouseX, mouseY, button) || this.clickRenderToggle(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && this.isOverPurseButton(mouseX, mouseY)) {
            this.purse.clickButton();
            return true;
        }
        GearscopeModButtons.ModButton modButton = button == 0 ? this.modButtonAt((int) mouseX, (int) mouseY) : null;
        if (modButton != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            modButton.onClick(this);
            return true;
        }
        if (button == 0 && this.hasAccessories && this.handleWidgetClick((int) mouseX, (int) mouseY)) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
        }
        if (this.attributePanel.mouseClicked(this.leftPos, this.topPos, mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // The Gearscope key closes Gearscope like the vanilla inventory key closes the inventory (the inventory key
        // keeps working through super); not while a text field takes the input.
        if (GearscopeKeyMappings.isGearscopeKey(keyCode, scanCode) && !TextInputFocus.isTextInputFocused(this)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.swallowUntilRelease || this.isPurseWindowDrag(button)) {
            return true;
        }
        if (this.attributePanel.mouseDragged(this.topPos, mouseY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.releasePurseWindow(button)) {
            return true;
        }
        if (this.swallowReleaseAfterChild) {
            this.swallowReleaseAfterChild = false;
            return true;
        }
        if (this.swallowUntilRelease) {
            this.swallowUntilRelease = false;
            return true;
        }
        if (this.attributePanel.mouseReleased()) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.blocksScroll(mouseX, mouseY)) {
            return true;
        }
        // Over the tab column the wheel scrolls the tabs (one tab per notch); the selected tab stays selected
        // even when it scrolls out of view.
        if (this.hasAccessories && !this.tabs.isEmpty() && this.isOverTabColumn(mouseX, mouseY)) {
            if (scrollY != 0) {
                GearscopeClientState.tabScroll = Mth.clamp(GearscopeClientState.tabScroll - (int) Math.signum(scrollY),
                        0, this.maxTabScroll());
            }
            return true;
        }
        // Over the scroll the wheel only scrolls the attribute list.
        if (this.attributePanel.mouseScrolled(this.leftPos, this.topPos, mouseX, mouseY, scrollY)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** The tab column including its scroll arrows and a 1 px border. */
    private boolean isOverTabColumn(double mouseX, double mouseY) {
        int x = this.layout.tabX - 1;
        int y = this.layout.tabScrollUpY - 1;
        int width = Math.max(this.layout.tabWidth, this.layout.arrowWidth) + 2;
        int height = this.layout.tabScrollDownY + this.layout.arrowHeight + 1 - y;
        return this.isOver(mouseX, mouseY, x, y, width, height);
    }

    private boolean handleWidgetClick(int mouseX, int mouseY) {
        int size = this.layout.cosmeticButtonSize;
        if (this.isOver(mouseX, mouseY, this.layout.cosmeticButtonX, this.layout.cosmeticButtonY, size, size)) {
            GearscopeClientState.cosmeticMode = !GearscopeClientState.cosmeticMode;
            return true;
        }
        String tab = this.tabAt(mouseX, mouseY);
        if (tab != null) {
            GearscopeClientState.selectedTab = tab;
            return true;
        }
        if (this.tabs.size() > this.layout.tabsVisible) {
            if (this.isOverArrow(mouseX, mouseY, this.layout.tabX, this.layout.tabScrollUpY) && GearscopeClientState.tabScroll > 0) {
                GearscopeClientState.tabScroll--;
                return true;
            }
            if (this.isOverArrow(mouseX, mouseY, this.layout.tabX, this.layout.tabScrollDownY) && GearscopeClientState.tabScroll < this.maxTabScroll()) {
                GearscopeClientState.tabScroll++;
                return true;
            }
        }
        String currentTab = this.currentTab();
        if (currentTab != null && this.pageCount(currentTab) > 1) {
            int page = this.currentPage(currentTab);
            if (this.isOverArrow(mouseX, mouseY, this.layout.pagePrevX, this.layout.pageArrowY) && page > 0) {
                GearscopeClientState.TAB_PAGES.put(currentTab, page - 1);
                return true;
            }
            if (this.isOverArrow(mouseX, mouseY, this.layout.pageNextX, this.layout.pageArrowY) && page < this.pageCount(currentTab) - 1) {
                GearscopeClientState.TAB_PAGES.put(currentTab, page + 1);
                return true;
            }
        }
        return false;
    }

    @Nullable
    private String tabAt(int mouseX, int mouseY) {
        int scroll = GearscopeClientState.tabScroll;
        int visible = Math.min(this.layout.tabsVisible, this.tabs.size() - scroll);
        for (int i = 0; i < visible; i++) {
            int relY = this.layout.tabY + i * this.layout.tabStep;
            if (this.isOver(mouseX, mouseY, this.layout.tabX, relY, this.layout.tabWidth, this.layout.tabHeight)) {
                return this.tabs.get(scroll + i);
            }
        }
        return null;
    }

    private boolean isOverArrow(int mouseX, int mouseY, int relX, int relY) {
        return this.isOver(mouseX, mouseY, relX, relY, this.layout.arrowWidth, this.layout.arrowHeight);
    }

    /** Whether the mouse is over this area of the panel; never through the open purse window. */
    private boolean isOver(double mouseX, double mouseY, int relX, int relY, int width, int height) {
        double x = mouseX - this.leftPos;
        double y = mouseY - this.topPos;
        return x >= relX && x < relX + width && y >= relY && y < relY + height && !this.purse.contains(x, y);
    }
}
