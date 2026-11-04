package com.drehverschluss.gearscope.client.resistances;

import com.drehverschluss.gearscope.core.AccessorySlotSource;
import com.drehverschluss.gearscope.core.GearscopeServices;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Damage reduction per damage type (rows of resistances.json), computed on the client like the server applies it:
 * for each row a test damage source of that damage type (from the client's registry, no attacker) is checked
 * against every source; the factors multiply, total reduction = 1 - product. Sources:
 * <ul>
 * <li>item sources ({@link ItemResistanceProvider}, Apotheosis) on the items Apotheosis looks at: main hand, off
 * hand and the four armor slots (LivingEntity.getAllSlots), plus accessory slots per "accessory_slots";</li>
 * <li>attribute sources from resistances.json.</li>
 * </ul>
 * The result is cached and only recomputed when equipment, accessories, source attribute values, the loaded
 * resistances.json or the world change.
 */
public final class Resistances {
    private static final EquipmentSlot[] ITEM_SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final DecimalFormat TOTAL_FORMAT = new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final DecimalFormat SOURCE_FORMAT = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final DecimalFormat FACTOR_FORMAT = new DecimalFormat("0.00#", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final DecimalFormat VALUE_FORMAT = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));

    public enum SourceKind {
        /** On an item in the hands or armor slots (Apotheosis). */
        ITEM,
        /** On an item in an accessory slot (Apotheosis); counted only with accessory_slots "count". */
        ACCESSORY,
        /** An attribute source from resistances.json. */
        ATTRIBUTE
    }

    /**
     * @param factor  damage factor (1 - reduction)
     * @param counted whether it is part of the row's total (accessory sources with "info" are not)
     */
    public record Source(Component label, double factor, SourceKind kind, boolean counted) {
    }

    /** @param reduction total reduction, 1 - product of the counted factors (negative = more damage) */
    public record Row(ResistanceDefinitions.RowDefinition definition, double reduction, List<Source> sources) {
        public Component name() {
            return nameOf(this.definition);
        }

        /** Reduction in tenths of a percent, as displayed. */
        public long displayed() {
            return Math.round(this.reduction * 1000.0);
        }
    }

    /** How a visible row is drawn. */
    public enum Display {
        /** A damage type row: name and value. */
        NORMAL,
        /** A damage type row below a parent row or group heading: indented, name and value. */
        CHILD,
        /** A group whose members all have the same value: one row with that value. */
        GROUP,
        /** A group whose members differ (or showAllSchools): heading without value, the members follow as CHILD. */
        GROUP_HEADING
    }

    /**
     * A row as shown.
     *
     * @param row     the damage type row; for GROUP the group with the members' common value and the first member's
     *                sources, for GROUP_HEADING the group without value or sources
     * @param members GROUP / GROUP_HEADING: the group's damage type rows (for "Applies to"); empty otherwise
     * @param parent  CHILD: the group or parent row it belongs to (named in the tooltip title); null otherwise
     */
    public record VisibleRow(Row row, Display display, List<Row> members, @Nullable Row parent) {
        public boolean child() {
            return this.display == Display.CHILD;
        }

        public boolean hasValue() {
            return this.display != Display.GROUP_HEADING;
        }
    }

    private static volatile ItemResistanceProvider itemProvider = ItemResistanceProvider.NONE;
    // Bumped when damage type tags change (datapack reload): the same damage type may now match other sources.
    private static volatile int generation;
    @Nullable
    private static List<Row> cached;
    private static long cachedSignature;

    private Resistances() {
    }

    /** Forces a recomputation (damage type tags were updated). */
    public static void invalidate() {
        generation++;
    }

    public static void setItemProvider(ItemResistanceProvider provider) {
        itemProvider = provider;
    }

    private static boolean hasItemProvider() {
        return itemProvider != ItemResistanceProvider.NONE;
    }

    /** All rows whose damage type exists, in order; recomputed only when something relevant changed. */
    public static List<Row> rows(Player player) {
        long signature = signature(player);
        if (cached == null || signature != cachedSignature) {
            cached = compute(player);
            cachedSignature = signature;
        }
        return cached;
    }

    /**
     * Rows to show, in the order of resistances.json:
     * <ul>
     * <li>damage type rows with a source (or all with showZero); their sub rows right after them, only if the value
     * differs from the parent (or showAllSchools and the parent is shown). A visible sub row always brings its
     * parent, so the indentation is unambiguous;</li>
     * <li>groups ("group": true): one row with the common value if all members are equal (and not showAllSchools),
     * otherwise a heading followed by the members. Hidden if no member exists or nothing would be shown.</li>
     * </ul>
     */
    public static List<VisibleRow> visibleRows(List<Row> rows, boolean showZero, boolean showAllSchools) {
        Map<String, Row> byId = new HashMap<>();
        for (Row row : rows) {
            byId.put(row.definition().id(), row);
        }
        Map<String, ResistanceDefinitions.RowDefinition> groups = new HashMap<>();
        for (ResistanceDefinitions.RowDefinition definition : ResistancesLoader.definitions().rows()) {
            if (definition.group()) {
                groups.put(definition.id(), definition);
            }
        }
        List<VisibleRow> result = new ArrayList<>();
        for (ResistanceDefinitions.RowDefinition definition : ResistancesLoader.definitions().rows()) {
            if (definition.group()) {
                addGroup(result, definition, membersOf(rows, definition.id()), showZero, showAllSchools);
                continue;
            }
            Row row = byId.get(definition.id());
            String parent = definition.parent();
            if (row == null || (parent != null && (byId.containsKey(parent) || groups.containsKey(parent)))) {
                // Damage type missing, or drawn by its parent row / group.
                continue;
            }
            boolean shown = showZero || !row.sources().isEmpty();
            List<VisibleRow> children = new ArrayList<>();
            for (Row child : membersOf(rows, definition.id())) {
                boolean differs = child.displayed() != row.displayed() && (showZero || !child.sources().isEmpty());
                if (differs || (showAllSchools && shown)) {
                    children.add(new VisibleRow(child, Display.CHILD, List.of(), row));
                }
            }
            if (shown || !children.isEmpty()) {
                result.add(new VisibleRow(row, Display.NORMAL, List.of(), null));
            }
            result.addAll(children);
        }
        return result;
    }

    private static List<Row> membersOf(List<Row> rows, String parentId) {
        List<Row> members = new ArrayList<>();
        for (Row row : rows) {
            if (parentId.equals(row.definition().parent())) {
                members.add(row);
            }
        }
        return members;
    }

    private static void addGroup(List<VisibleRow> result, ResistanceDefinitions.RowDefinition group, List<Row> members, boolean showZero,
            boolean showAllSchools) {
        if (members.isEmpty()) {
            // The mod adding the member damage types is not installed.
            return;
        }
        boolean allEqual = true;
        boolean anySource = false;
        for (Row member : members) {
            allEqual &= member.displayed() == members.get(0).displayed();
            anySource |= !member.sources().isEmpty();
        }
        if (allEqual && !showAllSchools) {
            if (showZero || anySource) {
                Row first = members.get(0);
                result.add(new VisibleRow(new Row(group, first.reduction(), first.sources()), Display.GROUP, List.copyOf(members), null));
            }
            return;
        }
        Row heading = new Row(group, 0.0, List.of());
        List<VisibleRow> children = new ArrayList<>();
        for (Row member : members) {
            if (showZero || !member.sources().isEmpty()) {
                children.add(new VisibleRow(member, Display.CHILD, List.of(), heading));
            }
        }
        if (!children.isEmpty()) {
            result.add(new VisibleRow(heading, Display.GROUP_HEADING, List.copyOf(members), null));
            result.addAll(children);
        }
    }

    /** Attributes used as sources (for attributesInResists MOVE); only registered ones. */
    public static Set<ResourceLocation> sourceAttributeIds() {
        Set<ResourceLocation> ids = new LinkedHashSet<>();
        for (ResistanceDefinitions.AttributeSource source : ResistancesLoader.definitions().attributeSources()) {
            if (BuiltInRegistries.ATTRIBUTE.containsKey(source.attribute())) {
                ids.add(source.attribute());
                if (source.type() == ResistanceDefinitions.SourceType.SPELL_POWER_RESISTANCE) {
                    for (SpellPowerBridge.Entry entry : SpellPowerBridge.entries()) {
                        entry.attribute().unwrapKey().ifPresent(key -> ids.add(key.location()));
                    }
                }
            }
        }
        return ids;
    }

    // --- Computing ---

    private static long signature(Player player) {
        ResistanceDefinitions definitions = ResistancesLoader.definitions();
        long hash = System.identityHashCode(definitions);
        hash = hash * 31 + generation;
        // Names of members added from tags are resolved when computing.
        hash = hash * 31 + Minecraft.getInstance().options.languageCode.hashCode();
        hash = hash * 31 + System.identityHashCode(player);
        hash = hash * 31 + System.identityHashCode(player.level());
        if (hasItemProvider()) {
            for (EquipmentSlot slot : ITEM_SLOTS) {
                hash = hash * 31 + ItemStack.hashItemAndComponents(player.getItemBySlot(slot));
            }
            if (definitions.accessorySlots() != ResistanceDefinitions.AccessorySlots.IGNORE) {
                for (AccessorySlotSource.EquippedAccessory accessory : GearscopeServices.slotSource().equippedAccessories(player)) {
                    hash = hash * 31 + accessory.slotTranslationKey().hashCode();
                    hash = hash * 31 + ItemStack.hashItemAndComponents(accessory.stack());
                }
            }
        }
        for (ResistanceDefinitions.AttributeSource source : definitions.attributeSources()) {
            hash = hash * 31 + Double.hashCode(attributeValue(player, source.attribute()));
            if (source.type() == ResistanceDefinitions.SourceType.SPELL_POWER_RESISTANCE) {
                for (SpellPowerBridge.Entry entry : SpellPowerBridge.entries()) {
                    AttributeInstance instance = player.getAttribute(entry.attribute());
                    hash = hash * 31 + (instance != null ? Double.hashCode(instance.getValue()) : 0);
                }
            }
        }
        return hash;
    }

    private static double attributeValue(Player player, ResourceLocation id) {
        Optional<Holder.Reference<Attribute>> holder = BuiltInRegistries.ATTRIBUTE.getHolder(id);
        if (holder.isEmpty()) {
            return Double.NaN;
        }
        AttributeInstance instance = player.getAttribute(holder.get());
        return instance != null ? instance.getValue() : Double.NaN;
    }

    /**
     * Members added from the groups' {@code children_from_tag}: every damage type in the tag that is not already a row
     * of resistances.json and not excluded. Sorted by name per group; they follow the listed rows. Recomputed with the
     * rows, so tag changes (reload, joining a server) are picked up.
     */
    private static List<ResistanceDefinitions.RowDefinition> automaticMembers(List<ResistanceDefinitions.RowDefinition> definitions,
            Registry<DamageType> damageTypes) {
        Set<ResourceLocation> listed = new HashSet<>();
        Set<String> ids = new HashSet<>();
        for (ResistanceDefinitions.RowDefinition definition : definitions) {
            ids.add(definition.id());
            if (definition.damageType() != null) {
                listed.add(definition.damageType());
            }
        }
        List<ResistanceDefinitions.RowDefinition> result = new ArrayList<>();
        for (ResistanceDefinitions.RowDefinition group : definitions) {
            if (!group.group() || group.childrenFromTag() == null) {
                continue;
            }
            Optional<HolderSet.Named<DamageType>> tag = damageTypes.getTag(TagKey.create(Registries.DAMAGE_TYPE, group.childrenFromTag()));
            if (tag.isEmpty()) {
                continue;
            }
            List<ResistanceDefinitions.RowDefinition> members = new ArrayList<>();
            for (Holder<DamageType> holder : tag.get()) {
                ResourceLocation damageType = holder.unwrapKey().map(ResourceKey::location).orElse(null);
                if (damageType == null || listed.contains(damageType) || group.exclude().contains(damageType)) {
                    continue;
                }
                listed.add(damageType);
                String id = automaticId(damageType, ids);
                ids.add(id);
                String nameKey = ResistanceDefinitions.defaultNameKey(id);
                members.add(new ResistanceDefinitions.RowDefinition(id, damageType, group.order(), group.id(), nameKey, nameKey + ".desc", false,
                        ResistanceDefinitions.schoolIcon(damageType), null, List.of(), automaticName(damageType)));
            }
            members.sort(Comparator.comparing(member -> nameOf(member).getString()));
            result.addAll(members);
        }
        return result;
    }

    /**
     * Id of a member added from a tag: the path, unless that is already a row id or one of Gearscope's own top-level
     * rows (whose names would not fit): then spell_&lt;path&gt; for Spell Power damage types (the ids of the built-in
     * spell_fire / spell_lightning rows), otherwise &lt;namespace&gt;_&lt;path&gt;.
     */
    private static String automaticId(ResourceLocation damageType, Set<String> ids) {
        String path = damageType.getPath();
        Set<String> builtInTopLevel = new HashSet<>();
        for (ResistanceDefinitions.RowDefinition definition : ResistanceDefinitions.DEFAULT.rows()) {
            if (definition.parent() == null) {
                builtInTopLevel.add(definition.id());
            }
        }
        if (!ids.contains(path) && !builtInTopLevel.contains(path)) {
            return path;
        }
        String spell = "spell_" + path;
        if (damageType.getNamespace().equals("spell_power") && !ids.contains(spell)) {
            return spell;
        }
        return damageType.getNamespace() + "_" + path;
    }

    /**
     * Name of a member added from a tag when there is no gearscope.resist.&lt;id&gt; key: Spell Power's attribute name of
     * that school without the generic "Spell Power" part ("Water Spell Power" -> "Water", "Wasser-Zauberkraft" ->
     * "Wasser"), otherwise the path with a capital first letter.
     */
    private static String automaticName(ResourceLocation damageType) {
        String path = damageType.getPath();
        String attributeKey = "attribute.name." + damageType.getNamespace() + "." + path;
        if (I18n.exists(attributeKey)) {
            String name = I18n.get(attributeKey);
            String suffix = I18n.exists("attribute.name.spell_power.generic") ? I18n.get("attribute.name.spell_power.generic") : "Spell Power";
            if (!suffix.isEmpty() && name.endsWith(suffix) && name.length() > suffix.length()) {
                String stripped = name.substring(0, name.length() - suffix.length()).replaceAll("[\\s\\-]+$", "");
                if (!stripped.isEmpty()) {
                    return stripped;
                }
            }
        }
        String words = path.replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    static Component nameOf(ResistanceDefinitions.RowDefinition definition) {
        if (I18n.exists(definition.nameKey())) {
            return Component.translatable(definition.nameKey());
        }
        return Component.literal(definition.autoName() != null ? definition.autoName() : definition.id());
    }

    private static List<Row> compute(Player player) {
        ResistanceDefinitions definitions = ResistancesLoader.definitions();
        Optional<? extends Registry<DamageType>> damageTypes = player.level().registryAccess().registry(Registries.DAMAGE_TYPE);
        if (damageTypes.isEmpty()) {
            return List.of();
        }
        List<AccessorySlotSource.EquippedAccessory> accessories = hasItemProvider()
                && definitions.accessorySlots() != ResistanceDefinitions.AccessorySlots.IGNORE
                ? GearscopeServices.slotSource().equippedAccessories(player) : List.of();
        boolean countAccessories = definitions.accessorySlots() == ResistanceDefinitions.AccessorySlots.COUNT;

        List<Row> rows = new ArrayList<>();
        List<ResistanceDefinitions.RowDefinition> rowDefinitions = new ArrayList<>(definitions.rows());
        rowDefinitions.addAll(automaticMembers(definitions.rows(), damageTypes.get()));
        for (ResistanceDefinitions.RowDefinition definition : rowDefinitions) {
            if (definition.group()) {
                // Groups have no damage type; visibleRows combines their members.
                continue;
            }
            Optional<Holder.Reference<DamageType>> damageType = damageTypes.get()
                    .getHolder(ResourceKey.create(Registries.DAMAGE_TYPE, definition.damageType()));
            if (damageType.isEmpty()) {
                // The mod adding this damage type is not installed.
                continue;
            }
            DamageSource damageSource = new DamageSource(damageType.get());
            List<Source> sources = new ArrayList<>();
            for (EquipmentSlot slot : ITEM_SLOTS) {
                ItemStack stack = player.getItemBySlot(slot);
                if (!stack.isEmpty()) {
                    Component slotName = Component.translatable("gearscope.resist.slot." + slot.getName());
                    itemProvider.collect(stack, damageSource, player, (name, factor) -> sources.add(new Source(
                            Component.translatable("gearscope.resist.tooltip.item_source", slotName, name), factor, SourceKind.ITEM, true)));
                }
            }
            for (AccessorySlotSource.EquippedAccessory accessory : accessories) {
                Component slotName = Component.translatable(accessory.slotTranslationKey());
                itemProvider.collect(accessory.stack(), damageSource, player, (name, factor) -> sources.add(new Source(
                        Component.translatable("gearscope.resist.tooltip.item_source", slotName, name), factor, SourceKind.ACCESSORY,
                        countAccessories)));
            }
            addAttributeSources(player, definitions.attributeSources(), damageSource, sources);

            double product = 1.0;
            for (Source source : sources) {
                if (source.counted()) {
                    product *= source.factor();
                }
            }
            rows.add(new Row(definition, 1.0 - product, List.copyOf(sources)));
        }
        return List.copyOf(rows);
    }

    private static void addAttributeSources(Player player, List<ResistanceDefinitions.AttributeSource> definitions, DamageSource damageSource,
            List<Source> sources) {
        boolean spellPowerDone = false;
        for (ResistanceDefinitions.AttributeSource definition : definitions) {
            Optional<Holder.Reference<Attribute>> holder = BuiltInRegistries.ATTRIBUTE.getHolder(definition.attribute());
            if (holder.isEmpty()) {
                // The mod adding this attribute is not installed.
                continue;
            }
            switch (definition.type()) {
                case SPELL_POWER_RESISTANCE -> {
                    if (spellPowerDone) {
                        continue;
                    }
                    spellPowerDone = true;
                    double factor = SpellPowerBridge.factor(player, damageSource);
                    if (factor == 1.0) {
                        continue;
                    }
                    List<Component> names = new ArrayList<>();
                    for (SpellPowerBridge.Entry entry : SpellPowerBridge.entries()) {
                        AttributeInstance instance = player.getAttribute(entry.attribute());
                        if (instance != null && damageSource.is(entry.damageTypes())) {
                            names.add(attributeLabel(entry.attribute(), instance.getValue()));
                        }
                    }
                    Component label = names.isEmpty() ? attributeLabel(holder.get(), attributeValue(player, definition.attribute()))
                            : joined(names);
                    sources.add(new Source(label, factor, SourceKind.ATTRIBUTE, true));
                }
                case MULTIPLIER -> {
                    AttributeInstance instance = player.getAttribute(holder.get());
                    if (instance == null || (definition.damageTag() != null
                            && !damageSource.is(TagKey.create(Registries.DAMAGE_TYPE, definition.damageTag())))) {
                        continue;
                    }
                    double factor = Math.max(0.0, instance.getValue());
                    if (factor != 1.0) {
                        sources.add(new Source(attributeLabel(holder.get(), instance.getValue()), factor, SourceKind.ATTRIBUTE, true));
                    }
                }
                case SPELL_ENGINE_DAMAGE_TAKEN -> {
                    AttributeInstance instance = player.getAttribute(holder.get());
                    double base = holder.get().value().getDefaultValue();
                    if (instance == null || base == 0.0) {
                        continue;
                    }
                    double factor = Math.max(0.0, instance.getValue() / base);
                    if (factor != 1.0) {
                        sources.add(new Source(Component.translatable("gearscope.resist.tooltip.all_damage",
                                attributeLabel(holder.get(), instance.getValue())), factor, SourceKind.ATTRIBUTE, true));
                    }
                }
            }
        }
    }

    private static Component attributeLabel(Holder<Attribute> attribute, double value) {
        return Component.translatable(attribute.value().getDescriptionId()).append(" " + VALUE_FORMAT.format(value));
    }

    private static Component joined(List<Component> parts) {
        MutableComponent result = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                result.append(", ");
            }
            result.append(parts.get(i));
        }
        return result;
    }

    // --- Text ---

    /** "21.3 %" (one decimal). */
    public static String totalText(double reduction) {
        return TOTAL_FORMAT.format(Math.round(reduction * 1000.0) / 10.0) + " %";
    }

    /** "10 %" / "33.3 %" (decimal only when needed). */
    private static String sourceText(double reduction) {
        return SOURCE_FORMAT.format(Math.round(reduction * 1000.0) / 10.0) + " %";
    }

    /**
     * The tooltip of a visible row: title, description, (groups) the damage types it covers, sources, how they combine
     * and (with Apotheosis sources) the bypass note. A group heading only shows description and covered damage types.
     */
    public static List<Component> tooltip(VisibleRow visible, AttributesInResists attributesMode, int betterColor, int worseColor) {
        Row row = visible.row();
        List<Component> lines = new ArrayList<>();
        if (visible.hasValue()) {
            Component value = colored(totalText(row.reduction()), row.reduction(), betterColor, worseColor);
            lines.add(visible.parent() != null
                    ? Component.translatable("gearscope.resist.tooltip.title_child", visible.parent().name(), row.name(), value)
                    : Component.translatable("gearscope.resist.tooltip.title", row.name(), value));
        }
        String descKey = row.definition().descKey();
        if (I18n.exists(descKey)) {
            lines.add(Component.translatable(descKey).withStyle(ChatFormatting.GRAY));
        } else if (row.definition().automatic()) {
            lines.add(Component.translatable("gearscope.resist.school.desc", row.name()).withStyle(ChatFormatting.GRAY));
        }
        if (!visible.members().isEmpty()) {
            List<Component> names = new ArrayList<>();
            for (Row member : visible.members()) {
                names.add(member.name());
            }
            lines.add(Component.translatable("gearscope.resist.tooltip.applies_to", joined(names)).withStyle(ChatFormatting.GRAY));
        }
        if (!visible.hasValue()) {
            return lines;
        }

        List<Source> shown = new ArrayList<>();
        double attributeProduct = 1.0;
        boolean anyAttribute = false;
        boolean apotheosis = false;
        List<Double> counted = new ArrayList<>();
        for (Source source : row.sources()) {
            if (source.counted()) {
                counted.add(source.factor());
            }
            if (source.kind() != SourceKind.ATTRIBUTE) {
                apotheosis = true;
            }
            if (source.kind() == SourceKind.ATTRIBUTE && attributesMode == AttributesInResists.OFF) {
                attributeProduct *= source.factor();
                anyAttribute = true;
            } else {
                shown.add(source);
            }
        }
        if (row.sources().isEmpty()) {
            lines.add(Component.translatable("gearscope.resist.tooltip.no_sources").withStyle(ChatFormatting.GRAY));
        }
        for (Source source : shown) {
            double reduction = 1.0 - source.factor();
            if (source.counted()) {
                lines.add(Component.literal(" ").append(source.label()).append(": ")
                        .append(colored(sourceText(reduction), reduction, betterColor, worseColor)));
            } else {
                lines.add(Component.literal(" ").append(source.label()).append(": " + sourceText(reduction) + " ")
                        .append(Component.translatable("gearscope.resist.tooltip.no_effect_in_accessory_slots"))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        if (anyAttribute) {
            double reduction = 1.0 - attributeProduct;
            lines.add(Component.literal(" ").append(Component.translatable("gearscope.resist.tooltip.attributes")).append(": ")
                    .append(colored(sourceText(reduction), reduction, betterColor, worseColor)));
        }
        if (counted.size() >= 2) {
            StringBuilder formula = new StringBuilder("1 - (");
            for (int i = 0; i < counted.size(); i++) {
                if (i > 0) {
                    formula.append(" \u00d7 ");
                }
                formula.append(FACTOR_FORMAT.format(counted.get(i)));
            }
            formula.append(')');
            lines.add(Component.translatable("gearscope.resist.tooltip.multiply").withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal(" " + formula).withStyle(ChatFormatting.GRAY));
        }
        if (apotheosis) {
            lines.add(Component.translatable("gearscope.resist.tooltip.bypass").withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    private static Component colored(String text, double reduction, int betterColor, int worseColor) {
        MutableComponent component = Component.literal(text);
        long displayed = Math.round(reduction * 1000.0);
        if (displayed > 0) {
            component.withColor(betterColor & 0xFFFFFF);
        } else if (displayed < 0) {
            component.withColor(worseColor & 0xFFFFFF);
        }
        return component;
    }

    static Component translatedOr(String key, String fallback) {
        return I18n.exists(key) ? Component.translatable(key) : Component.literal(fallback);
    }
}
