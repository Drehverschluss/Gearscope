package com.drehverschluss.gearscope.client.attributes;

import com.drehverschluss.gearscope.client.ActiveEffects;
import com.drehverschluss.gearscope.client.EffectDisplayMode;
import com.drehverschluss.gearscope.client.GearscopeClientConfig;
import com.drehverschluss.gearscope.client.TabStyle;
import com.drehverschluss.gearscope.client.style.StyleColor;
import com.drehverschluss.gearscope.client.resistances.AttributesInResists;
import com.drehverschluss.gearscope.client.resistances.ResistanceDefinitions;
import com.drehverschluss.gearscope.client.resistances.ResistanceDisplayMode;
import com.drehverschluss.gearscope.client.resistances.ResistanceTooltip;
import com.drehverschluss.gearscope.client.resistances.Resistances;
import com.drehverschluss.gearscope.core.GearscopeLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.ResourceLocationException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.core.component.DataComponents;
import net.neoforged.neoforge.common.BooleanAttribute;

import static com.drehverschluss.gearscope.client.GearscopeStyle.color;

/**
 * The grouped attribute list on the scroll. Which attributes are shown (and in which group) is rebuilt
 * every few ticks; values are read from the attribute instances every frame.
 */
public final class AttributeListPanel {

    private static final int REBUILD_INTERVAL_TICKS = 10;
    private static final int TOOLTIP_MAX_WIDTH = 220;
    private static final String ELLIPSIS = "\u2026";
    private static final String EFFECTS_GROUP = "effects";
    private static final String RESISTANCES_GROUP = "resistances";
    private static final int VIEW_ATTRIBUTES = 0;
    private static final int VIEW_EFFECTS = 1;
    private static final int VIEW_RESISTS = 2;
    private static final String[] VIEW_TAB_IDS = {GearscopeLayout.TAB_ATTRIBUTES, GearscopeLayout.TAB_EFFECTS, GearscopeLayout.TAB_RESISTANCES};
    private static final String[] VIEW_TITLE_KEYS = {"gearscope.attributes.title", "gearscope.effects.title", "gearscope.resist.title"};
    private static final int CHILD_INDENT = 6;

    // Scrolling snaps to row starts: the list always starts with a whole row, never half of one. Kept across
    // screen instances so reopening (also server-side reopens) keeps the position; one per tab.
    private static final int[] SCROLL_ROWS = new int[3];
    // Selected tab (VIEW_*); kept while the game runs (not saved). Falls back to Attributes if that tab is not shown.
    private static int selectedView = VIEW_ATTRIBUTES;

    private sealed interface Row permits HeaderRow, AttributeRow, EffectRow, ResistRow {
    }

    private record HeaderRow(String groupId, Component name, boolean collapsed) implements Row {
    }

    /** An active effect; name and duration are read live when drawn. */
    private record EffectRow(MobEffectInstance effect, int height) implements Row {
    }

    /** A damage type with its total reduction; sub rows (child) are indented. */
    private record ResistRow(Resistances.VisibleRow visible, @Nullable RowIcon icon) implements Row {
    }

    /** A tab of the tab bar at the top of the scroll; icon and/or text. */
    private record Tab(int view, int x, int width, boolean icon, boolean text) {
    }

    private static final int TAB_ICON_TEXT_GAP = 4;
    // How far the counter badge overlaps the right edge of a tab icon.
    private static final int BADGE_ICON_OVERLAP = 2;

    /**
     * @param name     translated name without a leading icon glyph from icon resource packs
     * @param nameIcon that glyph (with its formatting), drawn in the icon column if there is no icon texture
     * @param icon     attribute_icon texture, if a resource pack provides one
     */
    private record AttributeRow(AttributeInstance instance, FormattedText name, @Nullable FormattedText nameIcon,
            @Nullable ResourceLocation icon) implements Row {
    }

    private final Minecraft minecraft = Minecraft.getInstance();
    private final Font font = this.minecraft.font;
    private final GearscopeLayout layout;
    private final Map<ResourceLocation, Optional<ResourceLocation>> iconCache = new HashMap<>();
    private List<Row> rows = List.of();
    // Top of every row relative to the list start (group gaps included), same order as rows.
    private int[] rowTops = new int[0];
    private int contentHeight;
    private int maxScrollRow;
    private int tickCounter;
    private boolean draggingScrollbar;
    // Effect display as decided by the screen (TOP falls back to SCROLL_TAB there); TOP and OFF add nothing here.
    private EffectDisplayMode effectMode = EffectDisplayMode.OFF;
    private List<MobEffectInstance> effects = List.of();
    private ResistanceDisplayMode resistMode = ResistanceDisplayMode.OFF;
    // The computed rows the visible ones were built from (identity changes when Resistances recomputes).
    @Nullable
    private List<Resistances.Row> resistSource;
    private List<Resistances.VisibleRow> resists = List.of();
    private final Map<String, ItemStack> displayStacks = new HashMap<>();
    private final Map<ResourceLocation, Boolean> textureExists = new HashMap<>();
    private final ResistanceTooltip.Icons tooltipIcons = new ResistanceTooltip.Icons() {
        @Override
        @Nullable
        public RowIcon row(Resistances.Row row, @Nullable Resistances.Row parent) {
            return AttributeListPanel.this.resistIcon(row, parent);
        }

        @Override
        @Nullable
        public RowIcon attribute(Holder<Attribute> attribute) {
            return AttributeListPanel.this.attributeIcon(id(attribute));
        }
    };
    // Last resistance tooltip and what it was built for.
    @Nullable
    private ResistRow tooltipRow;
    @Nullable
    private AttributesInResists tooltipAttributesMode;
    private List<ClientTooltipComponent> tooltipLines = List.of();

    public AttributeListPanel(GearscopeLayout layout) {
        this.layout = layout;
        this.resistMode = GearscopeClientConfig.RESISTANCE_DISPLAY.get();
        this.rebuild();
    }

    /** Called by the screen every frame with the effect display mode in effect; rebuilds the list on a change. */
    public void setEffectMode(EffectDisplayMode mode) {
        if (mode != this.effectMode) {
            this.effectMode = mode;
            this.rebuild();
        }
    }

    /** Called by the screen every frame with the configured resistance display; rebuilds the list on a change. */
    public void setResistanceMode(ResistanceDisplayMode mode) {
        if (mode != this.resistMode) {
            this.resistMode = mode;
            this.rebuild();
        }
    }

    public void tick() {
        // Effects coming or going (or being refreshed) and changed resistances rebuild the list right away, the
        // rest every few ticks.
        LocalPlayer player = this.minecraft.player;
        if (player != null && this.resistsVisible()) {
            Resistances.tickVisible(player);
        }
        boolean effectsChanged = player != null && this.showsEffects() && !sameInstances(ActiveEffects.visible(player), this.effects);
        boolean resistsChanged = player != null && this.showsResists() && Resistances.rows(player) != this.resistSource;
        if (++this.tickCounter % REBUILD_INTERVAL_TICKS == 0 || effectsChanged || resistsChanged) {
            this.rebuild();
        }
    }

    private boolean showsEffects() {
        return this.effectMode == EffectDisplayMode.SCROLL_GROUP || this.effectMode == EffectDisplayMode.SCROLL_TAB;
    }

    private boolean showsResists() {
        return this.resistMode != ResistanceDisplayMode.OFF;
    }

    /** Whether the Resists tab is selected or the group is open (an empty group is hidden, but may get rows). */
    private boolean resistsVisible() {
        return this.resistMode == ResistanceDisplayMode.SCROLL_GROUP
                ? this.view() == VIEW_ATTRIBUTES && (this.resists.isEmpty() || !GearscopeClientConfig.isCollapsed(RESISTANCES_GROUP))
                : this.view() == VIEW_RESISTS;
    }

    /**
     * Views shown as tabs, in layout.json's tab_order; tabs whose display is not SCROLL_TAB are skipped. Just
     * Attributes if neither effects nor resistances are tabs.
     */
    private List<Integer> tabViews() {
        List<Integer> views = new ArrayList<>(3);
        for (String tabId : this.layout.attrTabOrder) {
            if (tabId.equals(GearscopeLayout.TAB_ATTRIBUTES)) {
                views.add(VIEW_ATTRIBUTES);
            } else if (tabId.equals(GearscopeLayout.TAB_EFFECTS) && this.effectMode == EffectDisplayMode.SCROLL_TAB) {
                views.add(VIEW_EFFECTS);
            } else if (tabId.equals(GearscopeLayout.TAB_RESISTANCES) && this.resistMode == ResistanceDisplayMode.SCROLL_TAB) {
                views.add(VIEW_RESISTS);
            }
        }
        return views;
    }

    private boolean hasTabs() {
        return this.tabViews().size() > 1;
    }

    private int view() {
        return this.tabViews().contains(selectedView) ? selectedView : VIEW_ATTRIBUTES;
    }

    private int scrollRow() {
        return SCROLL_ROWS[this.view()];
    }

    private void setScrollRow(int row) {
        SCROLL_ROWS[this.view()] = Mth.clamp(row, 0, this.maxScrollRow);
    }

    private static boolean sameInstances(List<MobEffectInstance> a, List<MobEffectInstance> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i) != b.get(i)) {
                return false;
            }
        }
        return true;
    }

    // --- Building the list ---

    private void rebuild() {
        LocalPlayer player = this.minecraft.player;
        if (player == null) {
            return;
        }
        this.effects = this.showsEffects() ? ActiveEffects.visible(player) : List.of();
        if (this.showsResists()) {
            this.resistSource = Resistances.rows(player);
            this.resists = Resistances.visibleRows(this.resistSource, GearscopeClientConfig.RESISTANCE_SHOW_ZERO.get(),
                    GearscopeClientConfig.RESISTANCE_SHOW_ALL_SCHOOLS.get());
        } else {
            this.resistSource = null;
            this.resists = List.of();
        }
        AttributeSupport support = AttributeSupports.get();
        Set<ResourceLocation> hidden = new LinkedHashSet<>(support.hiddenAttributes());
        hidden.addAll(resolveHidden(GearscopeClientConfig.HIDDEN_ATTRIBUTES.get()));
        if (this.showsResists() && GearscopeClientConfig.ATTRIBUTES_IN_RESISTS.get() == AttributesInResists.MOVE) {
            hidden.addAll(Resistances.sourceAttributeIds());
        }
        boolean hideUnchanged = GearscopeClientConfig.HIDE_UNCHANGED.get();
        AttributeGroups groups = AttributeGroupsLoader.groups();

        Map<String, List<AttributeInstance>> byGroup = new HashMap<>();
        BuiltInRegistries.ATTRIBUTE.holders().forEach(holder -> {
            AttributeInstance instance = player.getAttribute(holder);
            if (instance == null) {
                return;
            }
            ResourceLocation id = holder.key().location();
            // Same rule as Apothic's "Hide Unchanged": the value equals the base value.
            if (hidden.contains(id) || (hideUnchanged && instance.getValue() == instance.getBaseValue())) {
                return;
            }
            byGroup.computeIfAbsent(groups.groupOf(id), key -> new ArrayList<>()).add(instance);
        });

        List<String> groupIds = new ArrayList<>(byGroup.keySet());
        groupIds.sort(Comparator.comparingInt(groups::order).thenComparing(Comparator.naturalOrder()));

        List<Row> newRows = new ArrayList<>();
        List<Integer> tops = new ArrayList<>();
        int height = 0;
        if (this.view() == VIEW_EFFECTS) {
            // Effects tab: only the effects, without a group header.
            for (MobEffectInstance effect : this.effects) {
                newRows.add(new EffectRow(effect, this.layout.effectRowHeight));
                tops.add(height);
                height += this.layout.effectRowHeight;
            }
            groupIds = List.of();
        } else if (this.view() == VIEW_RESISTS) {
            // Resists tab: only the damage types, without a group header.
            for (Resistances.VisibleRow resist : this.resists) {
                newRows.add(new ResistRow(resist, this.resistIcon(resist.row(), resist.parent())));
                tops.add(height);
                height += this.layout.attrRowHeight;
            }
            groupIds = List.of();
        } else {
            // "Effects" and "Resistances" groups above all attribute groups, in tab_order; "hide unchanged" does not
            // apply to them.
            for (String tabId : this.layout.attrTabOrder) {
                boolean effects = tabId.equals(GearscopeLayout.TAB_EFFECTS)
                        && this.effectMode == EffectDisplayMode.SCROLL_GROUP && !this.effects.isEmpty();
                boolean resists = tabId.equals(GearscopeLayout.TAB_RESISTANCES)
                        && this.resistMode == ResistanceDisplayMode.SCROLL_GROUP && !this.resists.isEmpty();
                if (!effects && !resists) {
                    continue;
                }
                String groupId = effects ? EFFECTS_GROUP : RESISTANCES_GROUP;
                boolean collapsed = GearscopeClientConfig.isCollapsed(groupId);
                if (!newRows.isEmpty()) {
                    height += this.layout.attrGroupGap;
                }
                newRows.add(new HeaderRow(groupId, groupName(groupId), collapsed));
                tops.add(height);
                height += this.layout.attrHeaderHeight;
                if (collapsed) {
                    continue;
                }
                if (effects) {
                    for (MobEffectInstance effect : this.effects) {
                        newRows.add(new EffectRow(effect, this.layout.attrRowHeight));
                        tops.add(height);
                        height += this.layout.attrRowHeight;
                    }
                } else {
                    for (Resistances.VisibleRow resist : this.resists) {
                        newRows.add(new ResistRow(resist, this.resistIcon(resist.row(), resist.parent())));
                        tops.add(height);
                        height += this.layout.attrRowHeight;
                    }
                }
            }
        }
        for (String groupId : groupIds) {
            List<AttributeInstance> instances = byGroup.get(groupId);
            // Exactly listed attributes in list order, then wildcard/unassigned ones by translated name
            // (without icon glyphs and formatting codes, so icon packs do not change the order).
            Map<AttributeInstance, AttributeNameIcons.Split> names = new HashMap<>();
            for (AttributeInstance instance : instances) {
                names.put(instance, AttributeNameIcons.split(Component.translatable(instance.getAttribute().value().getDescriptionId())));
            }
            instances.sort(Comparator
                    .comparingInt((AttributeInstance instance) -> {
                        OptionalInt position = groups.exactPosition(id(instance.getAttribute()));
                        return position.isPresent() ? position.getAsInt() : Integer.MAX_VALUE;
                    })
                    .thenComparing(instance -> ChatFormatting.stripFormatting(names.get(instance).name().getString())));

            boolean collapsed = GearscopeClientConfig.isCollapsed(groupId);
            if (!newRows.isEmpty()) {
                height += this.layout.attrGroupGap;
            }
            newRows.add(new HeaderRow(groupId, groupName(groupId), collapsed));
            tops.add(height);
            height += this.layout.attrHeaderHeight;
            if (!collapsed) {
                for (AttributeInstance instance : instances) {
                    AttributeNameIcons.Split name = names.get(instance);
                    newRows.add(new AttributeRow(instance, name.name(), name.icon(), this.icon(instance.getAttribute())));
                    tops.add(height);
                    height += this.layout.attrRowHeight;
                }
            }
        }
        this.rows = newRows;
        this.rowTops = tops.stream().mapToInt(Integer::intValue).toArray();
        this.contentHeight = height;
        // Last row index that can be at the top: the first one from which the rest fits into the list.
        int maxRow = 0;
        while (maxRow < this.rowTops.length && height - this.rowTops[maxRow] > this.listHeight()) {
            maxRow++;
        }
        this.maxScrollRow = Math.min(maxRow, Math.max(0, this.rowTops.length - 1));
        this.setScrollRow(this.scrollRow());
    }

    /** Pixel offset of the current scroll position (top of the first visible row). */
    private int scrollPixels() {
        return this.rowTops.length == 0 ? 0 : this.rowTops[Math.min(this.scrollRow(), this.rowTops.length - 1)];
    }

    private static ResourceLocation id(Holder<Attribute> attribute) {
        return attribute.unwrapKey().map(key -> key.location()).orElseGet(() -> BuiltInRegistries.ATTRIBUTE.getKey(attribute.value()));
    }

    private static Component groupName(String groupId) {
        String key = "gearscope.group." + groupId;
        return I18n.exists(key) ? Component.translatable(key) : Component.literal(groupId);
    }

    /**
     * Icon texture at assets/&lt;namespace&gt;/textures/attribute_icon/&lt;path&gt;.png, the path the attribute icon
     * resource packs use; null if no pack provides one.
     */
    @Nullable
    private ResourceLocation icon(Holder<Attribute> attribute) {
        return this.attributeIconTexture(id(attribute));
    }

    /** {@link #icon(Holder)} by attribute id; the attribute itself does not have to exist. */
    @Nullable
    private ResourceLocation attributeIconTexture(ResourceLocation attributeId) {
        return this.iconCache.computeIfAbsent(attributeId, key -> {
            ResourceLocation texture = key.withPath(path -> "textures/attribute_icon/" + path + ".png");
            return this.minecraft.getResourceManager().getResource(texture).isPresent() ? Optional.of(texture) : Optional.empty();
        }).orElse(null);
    }

    /**
     * The icon of a resistance row: the first of its icon spec that exists (attribute icon like in the attribute list,
     * i.e. the attribute_icon texture or the glyph an icon pack puts into the attribute name; a texture; an item). A
     * member of a group without an own icon gets the group's icon. Null if nothing exists.
     */
    @Nullable
    private RowIcon resistIcon(Resistances.Row row, @Nullable Resistances.Row parent) {
        RowIcon icon = this.resolveIcon(row.definition().icon());
        if (icon == null && parent != null && parent.definition().group()) {
            icon = this.resolveIcon(parent.definition().icon());
        }
        return icon;
    }

    @Nullable
    private RowIcon resolveIcon(@Nullable ResistanceDefinitions.Icon icon) {
        if (icon == null) {
            return null;
        }
        if (icon.attribute() != null) {
            RowIcon attributeIcon = this.attributeIcon(icon.attribute());
            if (attributeIcon != null) {
                return attributeIcon;
            }
        }
        if (icon.texture() != null && this.textureExists(icon.texture())) {
            return new RowIcon(icon.texture(), null, null);
        }
        if (icon.item() != null && BuiltInRegistries.ITEM.containsKey(icon.item())) {
            // Potions without contents are drawn as harming potions, so the Magic row differs from the Effects tab.
            return new RowIcon(null, null, this.displayStack(icon.item(), Potions.HARMING));
        }
        return null;
    }

    /** An attribute's icon as in the attribute list: the attribute_icon texture or the glyph in its name; null if neither exists. */
    @Nullable
    private RowIcon attributeIcon(ResourceLocation attributeId) {
        ResourceLocation texture = this.attributeIconTexture(attributeId);
        if (texture != null) {
            return new RowIcon(texture, null, null);
        }
        Optional<Holder.Reference<Attribute>> attribute = BuiltInRegistries.ATTRIBUTE.getHolder(attributeId);
        if (attribute.isEmpty()) {
            return null;
        }
        FormattedText glyph = AttributeNameIcons.split(Component.translatable(attribute.get().value().getDescriptionId())).icon();
        return glyph != null ? new RowIcon(null, glyph, null) : null;
    }

    private boolean textureExists(ResourceLocation texture) {
        return this.textureExists.computeIfAbsent(texture, key -> this.minecraft.getResourceManager().getResource(key).isPresent());
    }

    /** A display-only item stack; potion items without contents get {@code potion} so the bottle is colored. */
    private ItemStack displayStack(ResourceLocation item, Holder<Potion> potion) {
        return this.displayStacks.computeIfAbsent(item.toString() + "|" + potion.getRegisteredName(), key -> {
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(item));
            if (stack.getItem() instanceof PotionItem) {
                stack.set(DataComponents.POTION_CONTENTS, new PotionContents(potion));
            }
            return stack;
        });
    }

    /**
     * Resolves the config list: "ns:path" hides one attribute, "ns:*" a whole namespace, "!ns:path" shows one
     * again. Processed in order, like Apothic's "Hidden Attributes".
     */
    private static Set<ResourceLocation> resolveHidden(List<? extends String> entries) {
        Set<ResourceLocation> hidden = new LinkedHashSet<>();
        for (String entry : entries) {
            try {
                if (entry.endsWith(":*")) {
                    String namespace = entry.substring(0, entry.length() - 2);
                    for (ResourceLocation id : BuiltInRegistries.ATTRIBUTE.keySet()) {
                        if (id.getNamespace().equals(namespace)) {
                            hidden.add(id);
                        }
                    }
                } else if (entry.startsWith("!")) {
                    hidden.remove(ResourceLocation.parse(entry.substring(1)));
                } else {
                    hidden.add(ResourceLocation.parse(entry));
                }
            } catch (ResourceLocationException ignored) {
                // Invalid entries are skipped.
            }
        }
        return hidden;
    }

    // --- Rendering ---

    public void render(GuiGraphics guiGraphics, int left, int top, int mouseX, int mouseY) {
        LocalPlayer player = this.minecraft.player;
        if (player == null) {
            return;
        }
        int x1 = left + this.layout.scrollX1;
        int x2 = left + this.layout.scrollX2;
        int titleY = top + this.layout.attrTitleY;
        int listTop = top + this.layout.attrListY;
        int listBottom = top + this.layout.scrollY2;

        if (this.hasTabs()) {
            this.renderTabs(guiGraphics, x1, titleY, mouseX, mouseY);
        } else {
            guiGraphics.drawString(this.font, Component.translatable("gearscope.attributes.title"), x1, titleY + this.titleOffset(), color(StyleColor.ATTR_HEADER), false);
        }
        if (this.view() == VIEW_ATTRIBUTES) {
            this.renderCheckbox(guiGraphics, x2 - this.layout.attrCheckboxSize, titleY + this.checkboxOffset(), GearscopeClientConfig.HIDE_UNCHANGED.get());
        }

        int contentRight = this.contentRight(x2);
        Row hovered = this.rowAt(left, top, mouseX, mouseY);
        guiGraphics.enableScissor(x1, listTop, x2, listBottom);
        if (this.view() == VIEW_EFFECTS && this.rows.isEmpty()) {
            guiGraphics.drawString(this.font, Component.translatable("gearscope.effects.none"), x1 + 2, listTop + 2, color(StyleColor.TAB_INACTIVE_TEXT), false);
        } else if (this.view() == VIEW_RESISTS && this.rows.isEmpty()) {
            guiGraphics.drawString(this.font, Component.translatable("gearscope.resist.none"), x1 + 2, listTop + 2, color(StyleColor.TAB_INACTIVE_TEXT), false);
        }
        int y = listTop - this.scrollPixels();
        boolean first = true;
        for (Row row : this.rows) {
            if (row instanceof HeaderRow && !first) {
                y += this.layout.attrGroupGap;
            }
            first = false;
            int height = this.rowHeight(row);
            if (y + height > listTop && y < listBottom) {
                if (row instanceof HeaderRow header) {
                    this.renderHeader(guiGraphics, header, x1, contentRight, y);
                } else {
                    if (row == hovered) {
                        guiGraphics.fill(x1, y, contentRight, y + height, color(StyleColor.ATTR_ROW_HOVER));
                    }
                    if (row instanceof AttributeRow attribute) {
                        this.renderAttribute(guiGraphics, attribute, x1, contentRight, y);
                    } else if (row instanceof EffectRow effect) {
                        this.renderEffect(guiGraphics, effect, x1, contentRight, y);
                    } else if (row instanceof ResistRow resist) {
                        this.renderResist(guiGraphics, resist, x1, contentRight, y);
                    }
                }
            }
            y += height;
        }
        guiGraphics.disableScissor();

        if (this.isScrollbarVisible()) {
            int trackX = x2 - this.layout.attrScrollbarWidth;
            guiGraphics.fill(trackX, listTop, x2, listBottom, color(StyleColor.ATTR_SCROLLBAR_TRACK));
            int thumbHeight = this.thumbHeight();
            int thumbY = listTop + (int) ((long) (this.listHeight() - thumbHeight) * this.scrollRow() / Math.max(1, this.maxScrollRow));
            guiGraphics.fill(trackX, thumbY, x2, thumbY + thumbHeight, color(StyleColor.ATTR_SCROLLBAR_THUMB));
            // Optional bevel like the vanilla scroller: light top/left edge, dark bottom/right edge.
            int light = color(StyleColor.ATTR_SCROLLBAR_THUMB_LIGHT);
            int dark = color(StyleColor.ATTR_SCROLLBAR_THUMB_DARK);
            if ((dark >>> 24) != 0) {
                guiGraphics.fill(x2 - 1, thumbY, x2, thumbY + thumbHeight, dark);
                guiGraphics.fill(trackX, thumbY + thumbHeight - 1, x2, thumbY + thumbHeight, dark);
            }
            if ((light >>> 24) != 0) {
                guiGraphics.fill(trackX, thumbY, trackX + 1, thumbY + thumbHeight - 1, light);
                guiGraphics.fill(trackX, thumbY, x2 - 1, thumbY + 1, light);
            }
        }
    }

    private void renderCheckbox(GuiGraphics guiGraphics, int x, int y, boolean checked) {
        int size = this.layout.attrCheckboxSize;
        guiGraphics.renderOutline(x, y, size, size, color(StyleColor.ATTR_CHECKBOX));
        if (checked) {
            // Small check mark.
            guiGraphics.fill(x + 2, y + 4, x + 3, y + 6, color(StyleColor.ATTR_CHECKBOX));
            guiGraphics.fill(x + 3, y + 5, x + 4, y + 7, color(StyleColor.ATTR_CHECKBOX));
            guiGraphics.fill(x + 4, y + 4, x + 5, y + 6, color(StyleColor.ATTR_CHECKBOX));
            guiGraphics.fill(x + 5, y + 2, x + 6, y + 5, color(StyleColor.ATTR_CHECKBOX));
        }
    }

    private void renderHeader(GuiGraphics guiGraphics, HeaderRow header, int x1, int contentRight, int y) {
        // Triangle: pointing right when collapsed, down when open.
        int tx = x1 + 1;
        int ty = y + 3;
        for (int i = 0; i < 3; i++) {
            if (header.collapsed()) {
                guiGraphics.fill(tx + i, ty + i, tx + i + 1, ty + 5 - i, color(StyleColor.ATTR_HEADER));
            } else {
                guiGraphics.fill(tx + i, ty + 1 + i, tx + 5 - i, ty + 2 + i, color(StyleColor.ATTR_HEADER));
            }
        }
        int textX = x1 + 8;
        guiGraphics.drawString(this.font, header.name(), textX, y + 2, color(StyleColor.ATTR_HEADER), false);
        int lineX = textX + this.font.width(header.name()) + 3;
        if (lineX < contentRight) {
            guiGraphics.fill(lineX, y + 6, contentRight, y + 7, color(StyleColor.ATTR_HEADER));
        }
    }

    private void renderAttribute(GuiGraphics guiGraphics, AttributeRow row, int x1, int contentRight, int y) {
        AttributeInstance instance = row.instance();
        Attribute attribute = instance.getAttribute().value();
        // Icon column: the attribute_icon texture, otherwise the glyph an icon pack put into the name.
        if (row.icon() != null) {
            int size = this.layout.attrIconSize;
            guiGraphics.blit(row.icon(), x1, y, size, size, 0, 0, 1, 1, 1, 1);
        } else if (row.nameIcon() != null) {
            guiGraphics.drawString(this.font, Language.getInstance().getVisualOrder(row.nameIcon()), x1, y + 1, color(StyleColor.ATTR_TEXT), false);
        }

        Component value = AttributeSupports.get().isDynamic(instance)
                ? Component.literal("\uFFFD")
                : attribute.toValueComponent(null, instance.getValue(), TooltipFlag.NORMAL);
        int valueWidth = this.font.width(value);
        guiGraphics.drawString(this.font, value, contentRight - valueWidth, y + 1,
                valueColor(attribute, instance.getValue(), instance.getBaseValue()), false);

        // Every name starts at the same x; too long names end with an ellipsis.
        int nameX = x1 + this.layout.attrIconSize + 2;
        int maxNameWidth = contentRight - valueWidth - 4 - nameX;
        FormattedText name = row.name();
        if (this.font.width(name) > maxNameWidth) {
            FormattedText cut = this.font.substrByWidth(name, Math.max(0, maxNameWidth - this.font.width(ELLIPSIS)));
            name = FormattedText.composite(cut, FormattedText.of(ELLIPSIS));
        }
        guiGraphics.drawString(this.font, Language.getInstance().getVisualOrder(name), nameX, y + 1, color(StyleColor.ATTR_TEXT), false);
    }

    /** Icon, name with level on the left, remaining time on the right (green/red by effect category). */
    private void renderEffect(GuiGraphics guiGraphics, EffectRow row, int x1, int contentRight, int y) {
        MobEffectInstance effect = row.effect();
        int iconSize = this.layout.attrIconSize;
        int textY = y + (row.height() - 8) / 2;
        int iconY = y + (row.height() - iconSize) / 2;
        if (effect.isAmbient()) {
            // Beacon effects: light blue behind the icon, like the vanilla HUD's ambient background.
            guiGraphics.fill(x1, iconY, x1 + iconSize, iconY + iconSize, color(StyleColor.EFFECT_AMBIENT_BACKGROUND));
        }
        ActiveEffects.drawIcon(guiGraphics, effect, x1, iconY, iconSize);

        Component duration = ActiveEffects.duration(effect);
        int durationWidth = this.font.width(duration);
        guiGraphics.drawString(this.font, duration, contentRight - durationWidth, textY,
                ActiveEffects.categoryColor(effect, color(StyleColor.ATTR_BETTER), color(StyleColor.ATTR_WORSE), color(StyleColor.ATTR_TEXT)), false);

        int nameX = x1 + iconSize + 2;
        int maxNameWidth = contentRight - durationWidth - 4 - nameX;
        // Icon resource packs put a glyph in front of effect names; the icon column already shows the icon.
        FormattedText name = AttributeNameIcons.split(ActiveEffects.name(effect)).name();
        if (this.font.width(name) > maxNameWidth) {
            FormattedText cut = this.font.substrByWidth(name, Math.max(0, maxNameWidth - this.font.width(ELLIPSIS)));
            name = FormattedText.composite(cut, FormattedText.of(ELLIPSIS));
        }
        guiGraphics.drawString(this.font, Language.getInstance().getVisualOrder(name), nameX, textY, color(StyleColor.ATTR_TEXT), false);
    }

    /**
     * Name on the left (sub rows indented), total reduction on the right (green better, red worse). A group heading
     * has no value.
     */
    private void renderResist(GuiGraphics guiGraphics, ResistRow row, int x1, int contentRight, int y) {
        Resistances.VisibleRow visible = row.visible();
        Resistances.Row resist = visible.row();
        int valueWidth = 0;
        if (visible.hasValue()) {
            String value = resist.valueText();
            valueWidth = this.font.width(value);
            long displayed = resist.pending() ? 0 : resist.displayed();
            int color = displayed > 0 ? color(StyleColor.ATTR_BETTER) : displayed < 0 ? color(StyleColor.ATTR_WORSE) : color(StyleColor.ATTR_TEXT);
            guiGraphics.drawString(this.font, value, contentRight - valueWidth, y + 1, color, false);
        }

        int indent = visible.child() ? CHILD_INDENT : 0;
        // Icon column like the attribute rows (indented with the name for sub rows).
        RowIcon icon = row.icon();
        if (icon != null) {
            icon.draw(guiGraphics, this.font, x1 + indent, y, this.layout.attrIconSize, y + 1, color(StyleColor.ATTR_TEXT));
        }

        int nameX = x1 + this.layout.attrIconSize + 2 + indent;
        int maxNameWidth = contentRight - valueWidth - 4 - nameX;
        FormattedText name = resist.name();
        if (this.font.width(name) > maxNameWidth) {
            FormattedText cut = this.font.substrByWidth(name, Math.max(0, maxNameWidth - this.font.width(ELLIPSIS)));
            name = FormattedText.composite(cut, FormattedText.of(ELLIPSIS));
        }
        guiGraphics.drawString(this.font, Language.getInstance().getVisualOrder(name), nameX, y + 1, color(StyleColor.ATTR_TEXT), false);
    }

    /**
     * The tab bar in place of the title, filling the width up to the "hide unchanged" checkbox. Text tabs if all fit
     * (and tabStyle allows); otherwise the active tab shows icon and name and the others only their icon (or, with
     * tabStyle ICONS, all only their icon). The Effects tab shows a counter badge at its icon.
     */
    private void renderTabs(GuiGraphics guiGraphics, int x1, int titleY, int mouseX, int mouseY) {
        int height = this.layout.attrTabHeight;
        int iconSize = this.layout.attrTabIconSize;
        int textY = titleY + (height - 8) / 2;
        // Badges sit inside the tab, just below its top border.
        int badgeY = titleY + 1;
        for (Tab tab : this.tabs(x1)) {
            int x = tab.x();
            int width = tab.width();
            boolean active = this.view() == tab.view();
            boolean hovered = mouseX >= x && mouseX < x + width && mouseY >= titleY && mouseY < titleY + height;
            guiGraphics.fill(x, titleY, x + width, titleY + height, active ? color(StyleColor.TAB_ACTIVE_FILL) : color(StyleColor.TAB_INACTIVE_FILL));
            if (hovered && !active) {
                guiGraphics.fill(x, titleY, x + width, titleY + height, color(StyleColor.ATTR_ROW_HOVER));
            }
            guiGraphics.renderOutline(x, titleY, width, height, active ? color(StyleColor.TAB_ACTIVE_BORDER) : color(StyleColor.TAB_INACTIVE_BORDER));
            int color = active ? color(StyleColor.TAB_ACTIVE_TEXT) : color(StyleColor.TAB_INACTIVE_TEXT);
            String badge = this.badgeText(tab.view());
            FormattedText label = tab.text() ? this.tabText(tab) : null;
            if (tab.icon()) {
                // Icon, then the badge overlapping the icon's right edge a little, then the name.
                int badgeRest = badge != null ? this.badgeWidth(badge) - BADGE_ICON_OVERLAP : 0;
                int contentWidth = iconSize + (label != null ? this.iconTextGap(badge) + this.font.width(label) : badgeRest);
                int iconX = x + (width - contentWidth) / 2;
                this.renderTabIcon(guiGraphics, tab.view(), iconX, titleY + (height - iconSize) / 2, iconSize);
                if (label != null) {
                    guiGraphics.drawString(this.font, Language.getInstance().getVisualOrder(label), iconX + iconSize + this.iconTextGap(badge),
                            textY, color, false);
                }
                if (badge != null) {
                    this.renderBadge(guiGraphics, badge, iconX + iconSize - BADGE_ICON_OVERLAP, badgeY);
                }
            } else {
                int reserve = badge != null ? this.badgeWidth(badge) + 1 : 0;
                if (label != null) {
                    guiGraphics.drawString(this.font, Language.getInstance().getVisualOrder(label),
                            x + (width - reserve - this.font.width(label)) / 2, textY, color, false);
                }
                if (badge != null) {
                    this.renderBadge(guiGraphics, badge, x + width - this.badgeWidth(badge) - 1, badgeY);
                }
            }
        }
    }

    /** Draws a tab icon (texture or item) in full color, active or not. */
    private void renderTabIcon(GuiGraphics guiGraphics, int view, int x, int y, int size) {
        GearscopeLayout.TabIcon icon = this.layout.attrTabIcons.get(VIEW_TAB_IDS[view]);
        if (icon != null && icon.texture() != null) {
            guiGraphics.blit(icon.texture(), x, y, size, size, 0, 0, 1, 1, 1, 1);
        } else {
            RowIcon.drawItem(guiGraphics, this.tabIcon(view), x, y, size);
        }
    }

    /** Counter of the Effects tab, or null if there are no active effects (other tabs have no counter). */
    @Nullable
    private String badgeText(int view) {
        int count = view == VIEW_EFFECTS ? this.effectCount() : 0;
        return count <= 0 ? null : count > 99 ? "99+" : Integer.toString(count);
    }

    private int badgeWidth(String text) {
        return Math.max(9, this.font.width(text) + 4);
    }

    /** Space between the icon and the name: past the badge if there is one. */
    private int iconTextGap(@Nullable String badge) {
        return badge != null ? this.badgeWidth(badge) - BADGE_ICON_OVERLAP + 2 : TAB_ICON_TEXT_GAP;
    }

    /** Room for the name in a tab (next to the icon, or beside the badge of a text tab). */
    private int textRoom(Tab tab) {
        String badge = this.badgeText(tab.view());
        if (tab.icon()) {
            return tab.width() - 4 - this.layout.attrTabIconSize - this.iconTextGap(badge);
        }
        return tab.width() - 4 - (badge != null ? this.badgeWidth(badge) + 1 : 0);
    }

    /** The tab's name, shortened with an ellipsis to the room next to its icon (if any). */
    private FormattedText tabText(Tab tab) {
        int room = this.textRoom(tab);
        FormattedText label = tabLabel(tab.view());
        if (this.font.width(label) <= room) {
            return label;
        }
        FormattedText cut = this.font.substrByWidth(label, Math.max(0, room - this.font.width(ELLIPSIS)));
        return FormattedText.composite(cut, FormattedText.of(ELLIPSIS));
    }

    /** Whether the tab shows its whole name; otherwise hovering it shows the name as tooltip. */
    private boolean showsFullName(Tab tab) {
        return tab.text() && this.font.width(tabLabel(tab.view())) <= this.textRoom(tab);
    }

    /** Counter in a small rounded box with its top left corner at {@code x}, {@code y}. */
    private void renderBadge(GuiGraphics guiGraphics, String text, int x, int y) {
        int badgeWidth = this.badgeWidth(text);
        guiGraphics.pose().pushPose();
        // Above item icons.
        guiGraphics.pose().translate(0.0F, 0.0F, 300.0F);
        guiGraphics.fill(x + 1, y, x + badgeWidth - 1, y + 9, color(StyleColor.BADGE_FILL));
        guiGraphics.fill(x, y + 1, x + badgeWidth, y + 8, color(StyleColor.BADGE_FILL));
        guiGraphics.drawString(this.font, text, x + (badgeWidth - this.font.width(text) + 1) / 2, y + 1, color(StyleColor.BADGE_TEXT), false);
        guiGraphics.pose().popPose();
    }

    private static Component tabLabel(int view) {
        return Component.translatable(VIEW_TITLE_KEYS[view]);
    }

    private ItemStack tabIcon(int view) {
        GearscopeLayout.TabIcon icon = this.layout.attrTabIcons.get(VIEW_TAB_IDS[view]);
        ResourceLocation item = icon != null && icon.item() != null ? icon.item() : ResourceLocation.withDefaultNamespace("barrier");
        // A potion item without contents is a grey bottle; a healing potion is red and reads well on the parchment.
        return this.displayStack(item, Potions.HEALING);
    }

    /** How the tabs are drawn now: TEXT, ICONS, or AUTO meaning "active tab with icon and name". */
    private TabStyle effectiveTabStyle() {
        TabStyle style = GearscopeClientConfig.TAB_STYLE.get();
        if (style != TabStyle.AUTO) {
            return style;
        }
        // Text if every tab gets at least tab_width and every name fits into its equal share.
        List<Integer> views = this.tabViews();
        int share = (this.tabBarWidth() - (views.size() - 1) * this.layout.attrTabGap) / views.size();
        if (share < this.layout.attrTabWidth) {
            return TabStyle.AUTO;
        }
        for (int view : views) {
            String badge = this.badgeText(view);
            if (this.font.width(tabLabel(view)) > share - 4 - (badge != null ? this.badgeWidth(badge) + 1 : 0)) {
                return TabStyle.AUTO;
            }
        }
        return TabStyle.TEXT;
    }

    /** Width of the tab bar: the scroll width up to the "hide unchanged" checkbox (2 px apart). */
    private int tabBarWidth() {
        return this.layout.scrollX2 - this.layout.scrollX1 - this.layout.attrCheckboxSize - 2;
    }

    /** Tab positions, left aligned at {@code x1}, together filling the tab bar width. */
    private List<Tab> tabs(int x1) {
        List<Integer> views = this.tabViews();
        int gap = this.layout.attrTabGap;
        int free = this.tabBarWidth() - (views.size() - 1) * gap;
        TabStyle style = this.effectiveTabStyle();
        int[] widths = new int[views.size()];
        boolean mixed = style == TabStyle.AUTO;
        if (mixed) {
            // Icon tabs keep their width from layout.json, the active tab gets the rest.
            int rest = free;
            int activeIndex = views.indexOf(this.view());
            for (int i = 0; i < views.size(); i++) {
                if (i != activeIndex) {
                    widths[i] = this.iconTabWidth(views.get(i));
                    rest -= widths[i];
                }
            }
            if (activeIndex >= 0 && rest >= this.iconTabWidth(views.get(activeIndex))) {
                widths[activeIndex] = rest;
            } else {
                mixed = false;
                style = TabStyle.ICONS;
            }
        }
        if (!mixed) {
            for (int i = 0; i < views.size(); i++) {
                widths[i] = free / views.size() + (i < free % views.size() ? 1 : 0);
            }
        }
        List<Tab> tabs = new ArrayList<>();
        int x = x1;
        for (int i = 0; i < views.size(); i++) {
            int view = views.get(i);
            boolean active = view == this.view();
            boolean icon = style == TabStyle.ICONS || mixed;
            boolean text = style == TabStyle.TEXT || (mixed && active);
            tabs.add(new Tab(view, x, widths[i], icon, text));
            x += widths[i] + gap;
        }
        return tabs;
    }

    private int iconTabWidth(int view) {
        GearscopeLayout.TabIcon icon = this.layout.attrTabIcons.get(VIEW_TAB_IDS[view]);
        return icon != null ? icon.width() : GearscopeLayout.DEFAULT_TAB_ICON_WIDTH;
    }

    /** Live number of visible active effects (the list itself is rebuilt on change). */
    private int effectCount() {
        LocalPlayer player = this.minecraft.player;
        return player == null ? 0 : ActiveEffects.visible(player).size();
    }

    /**
     * Better/worse than the base value, using the attribute's sentiment like Apothic's getValueColor (so e.g.
     * "damage taken" going up is red). Adapted from Apothic Attributes (MIT), see THIRD_PARTY_NOTICES.md.
     */
    public static int valueColor(Attribute attribute, double value, double base) {
        if (value == base) {
            return color(StyleColor.ATTR_TEXT);
        }
        ChatFormatting style;
        if (attribute instanceof RangedAttribute) {
            style = attribute.getStyle(value > base);
        } else if (attribute instanceof BooleanAttribute) {
            style = attribute.getStyle(value > 0);
        } else {
            return color(StyleColor.ATTR_TEXT);
        }
        return switch (style) {
            case BLUE -> color(StyleColor.ATTR_BETTER);
            case RED -> color(StyleColor.ATTR_WORSE);
            default -> color(StyleColor.ATTR_TEXT);
        };
    }

    public void renderTooltip(GuiGraphics guiGraphics, int left, int top, int mouseX, int mouseY) {
        LocalPlayer player = this.minecraft.player;
        if (player == null) {
            return;
        }
        if (this.isOverCheckbox(left, top, mouseX, mouseY)) {
            guiGraphics.renderTooltip(this.font, Component.translatable("gearscope.attributes.hide_unchanged"), mouseX, mouseY);
            return;
        }
        if (this.hasTabs()) {
            int y = top + this.layout.attrTitleY;
            for (Tab tab : this.tabs(left + this.layout.scrollX1)) {
                if (mouseX >= tab.x() && mouseX < tab.x() + tab.width() && mouseY >= y && mouseY < y + this.layout.attrTabHeight) {
                    if (!this.showsFullName(tab)) {
                        guiGraphics.renderTooltip(this.font, tabLabel(tab.view()), mouseX, mouseY);
                    }
                    return;
                }
            }
        }
        Row hovered = this.rowAt(left, top, mouseX, mouseY);
        if (hovered instanceof ResistRow row) {
            guiGraphics.renderTooltipInternal(this.font, this.resistTooltip(row), mouseX, mouseY, ResistanceTooltip.POSITIONER);
        } else if (hovered instanceof EffectRow row) {
            guiGraphics.renderTooltip(this.font, ActiveEffects.tooltip(row.effect(), this.font), mouseX, mouseY);
        } else if (hovered instanceof AttributeRow row) {
            List<ClientTooltipComponent> tooltip = AttributeSupports.get().tooltip(player, row.instance(), this.font, TOOLTIP_MAX_WIDTH);
            if (!tooltip.isEmpty()) {
                guiGraphics.renderTooltipInternal(this.font, tooltip, mouseX, mouseY, DefaultTooltipPositioner.INSTANCE);
            }
        }
    }

    /** The row's tooltip, kept until the list is rebuilt (every few ticks and on every change) or the config changes. */
    private List<ClientTooltipComponent> resistTooltip(ResistRow row) {
        AttributesInResists attributesMode = GearscopeClientConfig.ATTRIBUTES_IN_RESISTS.get();
        if (row != this.tooltipRow || attributesMode != this.tooltipAttributesMode) {
            this.tooltipRow = row;
            this.tooltipAttributesMode = attributesMode;
            this.tooltipLines = ResistanceTooltip.build(row.visible(), attributesMode, this.font, this.tooltipIcons);
        }
        return this.tooltipLines;
    }

    // --- Layout helpers ---

    /** Y offset of the title text, vertically centered on the tab bar height. */
    private int titleOffset() {
        return Math.max(0, (this.layout.attrTabHeight - 8) / 2);
    }

    /** Y offset of the "hide unchanged" checkbox, vertically centered on the tab bar height. */
    private int checkboxOffset() {
        return Math.max(0, (this.layout.attrTabHeight - this.layout.attrCheckboxSize) / 2);
    }

    private int rowHeight(Row row) {
        if (row instanceof EffectRow effect) {
            return effect.height();
        }
        return row instanceof HeaderRow ? this.layout.attrHeaderHeight : this.layout.attrRowHeight;
    }

    private int listHeight() {
        return this.layout.scrollY2 - this.layout.attrListY;
    }

    private boolean isScrollbarVisible() {
        return this.contentHeight > this.listHeight();
    }

    private int thumbHeight() {
        int listHeight = this.listHeight();
        return Mth.clamp(listHeight * listHeight / Math.max(1, this.contentHeight), 8, listHeight);
    }

    private int contentRight(int x2) {
        return this.isScrollbarVisible() ? x2 - this.layout.attrScrollbarWidth - 2 : x2;
    }

    public boolean isMouseOver(int left, int top, double mouseX, double mouseY) {
        return mouseX >= left + this.layout.scrollX1 && mouseX < left + this.layout.scrollX2
                && mouseY >= top + this.layout.scrollY1 && mouseY < top + this.layout.scrollY2;
    }

    private boolean isOverList(int left, int top, double mouseX, double mouseY) {
        return mouseX >= left + this.layout.scrollX1 && mouseX < left + this.layout.scrollX2
                && mouseY >= top + this.layout.attrListY && mouseY < top + this.layout.scrollY2;
    }

    private boolean isOverCheckbox(int left, int top, double mouseX, double mouseY) {
        if (this.view() != VIEW_ATTRIBUTES) {
            return false;
        }
        int size = this.layout.attrCheckboxSize;
        int x = left + this.layout.scrollX2 - size;
        int y = top + this.layout.attrTitleY + this.checkboxOffset();
        return mouseX >= x - 1 && mouseX < x + size + 1 && mouseY >= y - 1 && mouseY < y + size + 1;
    }

    /** The tab (VIEW_*) under the mouse, or -1. */
    private int tabAt(int left, int top, double mouseX, double mouseY) {
        if (!this.hasTabs()) {
            return -1;
        }
        int y = top + this.layout.attrTitleY;
        if (mouseY < y || mouseY >= y + this.layout.attrTabHeight) {
            return -1;
        }
        for (Tab tab : this.tabs(left + this.layout.scrollX1)) {
            if (mouseX >= tab.x() && mouseX < tab.x() + tab.width()) {
                return tab.view();
            }
        }
        return -1;
    }

    private boolean isOverScrollbar(int left, int top, double mouseX, double mouseY) {
        return this.isScrollbarVisible() && this.isOverList(left, top, mouseX, mouseY)
                && mouseX >= left + this.layout.scrollX2 - this.layout.attrScrollbarWidth - 1;
    }

    @Nullable
    private Row rowAt(int left, int top, double mouseX, double mouseY) {
        if (!this.isOverList(left, top, mouseX, mouseY) || mouseX >= this.contentRight(left + this.layout.scrollX2)) {
            return null;
        }
        int y = top + this.layout.attrListY - this.scrollPixels();
        boolean first = true;
        for (Row row : this.rows) {
            if (row instanceof HeaderRow && !first) {
                y += this.layout.attrGroupGap;
            }
            first = false;
            int height = rowHeight(row);
            if (mouseY >= y && mouseY < y + height) {
                return row;
            }
            y += height;
        }
        return null;
    }

    // --- Input ---

    public boolean mouseClicked(int left, int top, double mouseX, double mouseY, int button) {
        if (!this.isMouseOver(left, top, mouseX, mouseY)) {
            return false;
        }
        if (button == 0) {
            int tab = this.tabAt(left, top, mouseX, mouseY);
            if (tab >= 0) {
                if (tab != this.view()) {
                    selectedView = tab;
                    this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    this.rebuild();
                }
            } else if (this.isOverCheckbox(left, top, mouseX, mouseY)) {
                GearscopeClientConfig.setHideUnchanged(!GearscopeClientConfig.HIDE_UNCHANGED.get());
                this.rebuild();
            } else if (this.isOverScrollbar(left, top, mouseX, mouseY)) {
                this.draggingScrollbar = true;
                this.scrollToMouse(top, mouseY);
            } else if (this.rowAt(left, top, mouseX, mouseY) instanceof HeaderRow header) {
                GearscopeClientConfig.setCollapsed(header.groupId(), !header.collapsed());
                this.rebuild();
            }
        }
        // Clicks on the scroll never reach the slots behind it.
        return true;
    }

    public boolean mouseDragged(int top, double mouseY) {
        if (!this.draggingScrollbar) {
            return false;
        }
        this.scrollToMouse(top, mouseY);
        return true;
    }

    public boolean mouseReleased() {
        boolean wasDragging = this.draggingScrollbar;
        this.draggingScrollbar = false;
        return wasDragging;
    }

    public boolean mouseScrolled(int left, int top, double mouseX, double mouseY, double scrollY) {
        if (!this.isMouseOver(left, top, mouseX, mouseY)) {
            return false;
        }
        // One row (or group header) per wheel step.
        this.setScrollRow(this.scrollRow() - (int) Math.signum(scrollY));
        return true;
    }

    private void scrollToMouse(int top, double mouseY) {
        int thumbHeight = this.thumbHeight();
        double trackStart = top + this.layout.attrListY + thumbHeight / 2.0;
        double trackLength = Math.max(1, this.listHeight() - thumbHeight);
        double fraction = Mth.clamp((mouseY - trackStart) / trackLength, 0, 1);
        this.setScrollRow((int) Math.round(fraction * this.maxScrollRow));
    }
}
