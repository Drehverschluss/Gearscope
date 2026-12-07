package com.drehverschluss.gearscope.client.resistances;

import com.drehverschluss.gearscope.client.GearscopeClientConfig;
import com.drehverschluss.gearscope.core.AccessorySlotSource;
import com.drehverschluss.gearscope.core.GearscopeServices;
import com.drehverschluss.gearscope.network.DamageReductionRequestPayload;
import com.drehverschluss.gearscope.network.DamageReductionResponsePayload;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Damage reduction per damage type (rows of resistances.json), computed like the server applies it: for each row a
 * test damage source of that damage type (from the client's registry, no attacker) is checked against every source;
 * the factors multiply, total reduction = 1 - product. Sources, in the order the game applies them:
 * <ol>
 * <li>attribute sources from resistances.json;</li>
 * <li>item sources ({@link ItemResistanceProvider}, Apotheosis) on the items Apotheosis looks at: main hand, off
 * hand and the four armor slots (LivingEntity.getAllSlots), plus accessory slots per "accessory_slots";</li>
 * <li>armor: not part of the total because it depends on the size of the hit, see {@link Armor};</li>
 * <li>the Resistance effect;</li>
 * <li>protection enchantments.</li>
 * </ol>
 * Protection and armor come from the server ({@link ServerReductions}). The result is cached and only recomputed when
 * equipment, accessories, armor, max health, the Resistance effect, source attribute values, the loaded
 * resistances.json, the server's answer or the world change.
 */
public final class Resistances {
    private static final EquipmentSlot[] ITEM_SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final DecimalFormat TOTAL_FORMAT = new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final DecimalFormat SOURCE_FORMAT = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final String PENDING_TEXT = "…";
    // Hits that are reduced to nothing before the armor still need a size to ask for.
    private static final double MIN_HIT = 0.01;
    private static final DecimalFormat VALUE_FORMAT = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));

    public enum SourceKind {
        /** On an item in the hands or armor slots (Apotheosis). */
        ITEM,
        /** On an item in an accessory slot (Apotheosis); counted only with accessory_slots "count". */
        ACCESSORY,
        /** An attribute source from resistances.json. */
        ATTRIBUTE,
        /** The Resistance effect. */
        EFFECT,
        /** All protection enchantments together (their points add up). */
        PROTECTION
    }

    /** Where an item source sits: the slot's name, the item in it and the name of the affix or gem. */
    public record ItemOrigin(Component slot, ItemStack stack, Component name) {
    }

    /** An attribute of an attribute source with the player's value. */
    public record AttributeValue(Holder<Attribute> attribute, double value) {
    }

    /** @param max cap of the protection formula if {@code points} is above it, otherwise 0 */
    public record Protection(float points, int max) {
    }

    /**
     * What armor does against a row's damage.
     *
     * @param value    armor points as the game counts them (rounded down)
     * @param bypassed the damage type ignores armor; no hits then
     */
    public record Armor(int value, double toughness, boolean bypassed, List<ArmorHit> hits) {
    }

    /**
     * @param share          the hit as a share of the player's max health
     * @param damage         the hit before any reduction
     * @param armorReduction what armor takes off what arrives at it
     * @param totalReduction everything together
     */
    public record ArmorHit(double share, double damage, double armorReduction, double totalReduction) {
    }

    /**
     * @param factor     damage factor (1 - reduction)
     * @param counted    whether it is part of the row's total (accessory sources with "info" are not)
     * @param item       ITEM / ACCESSORY: slot, item and name; null otherwise
     * @param attributes ATTRIBUTE: the attributes behind the factor; empty otherwise
     * @param allDamage  ATTRIBUTE: applies to every damage type (Spell Engine's "damage taken")
     * @param effect     EFFECT: the active effect; null otherwise
     * @param protection PROTECTION: the points; null otherwise
     */
    public record Source(double factor, SourceKind kind, boolean counted, @Nullable ItemOrigin item, List<AttributeValue> attributes,
            boolean allDamage, @Nullable MobEffectInstance effect, @Nullable Protection protection) {
        static Source item(ItemOrigin item, double factor, SourceKind kind, boolean counted) {
            return new Source(factor, kind, counted, item, List.of(), false, null, null);
        }

        static Source attribute(List<AttributeValue> attributes, double factor, boolean allDamage) {
            return new Source(factor, SourceKind.ATTRIBUTE, true, null, List.copyOf(attributes), allDamage, null, null);
        }

        static Source effect(MobEffectInstance effect, double factor) {
            return new Source(factor, SourceKind.EFFECT, true, null, List.of(), false, effect, null);
        }

        static Source protection(Protection protection, double factor) {
            return new Source(factor, SourceKind.PROTECTION, true, null, List.of(), false, null, protection);
        }
    }

    /**
     * @param reduction total reduction without armor, 1 - product of the counted factors (negative = more damage)
     * @param armor     null without armor, with showArmor off and for group headings
     * @param pending   the server has not answered yet, so the value is not known
     */
    public record Row(ResistanceDefinitions.RowDefinition definition, double reduction, List<Source> sources, @Nullable Armor armor,
            boolean pending) {
        public Component name() {
            return nameOf(this.definition);
        }

        /** Reduction in tenths of a percent, as displayed. */
        public long displayed() {
            return Math.round(this.reduction * 1000.0);
        }

        public String valueText() {
            return this.pending ? PENDING_TEXT : totalText(this.reduction);
        }

        private boolean armorBypassed() {
            return this.armor != null && this.armor.bypassed();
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
     * @param members GROUP / GROUP_HEADING: the group's damage type rows (listed in the tooltip); empty otherwise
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
    private static long cachedKey;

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

    /** Once per tick while the display is visible: asks the server for its part when something changed. */
    public static void tickVisible(Player player) {
        ServerReductions.tick(signature(player), id -> request(player, id));
    }

    public static void receive(DamageReductionResponsePayload payload) {
        ServerReductions.receive(payload);
    }

    /** Forgets the server's answer (left the world). */
    public static void reset() {
        ServerReductions.reset();
        cached = null;
    }

    /**
     * All rows whose damage type exists, in order; recomputed only when something relevant changed. After a change the
     * old rows stay until the server has answered, so values do not jump twice.
     */
    public static List<Row> rows(Player player) {
        long signature = signature(player);
        boolean waiting = ServerReductions.isWaiting(signature);
        if (waiting && ServerReductions.hasAnswer() && cached != null) {
            return cached;
        }
        boolean pending = waiting && !ServerReductions.hasAnswer();
        long key = (signature * 31 + ServerReductions.version()) * 31 + (pending ? 1 : 0);
        if (cached == null || key != cachedKey) {
            cached = compute(player, pending);
            cachedKey = key;
        }
        return cached;
    }

    /**
     * Rows to show, in the order of resistances.json:
     * <ul>
     * <li>damage type rows with a source (or all with showZero); their sub rows right after them, only if the value
     * differs from the parent (or showAllSchools and the parent is shown). A visible sub row always brings its
     * parent, so the indentation is unambiguous;</li>
     * <li>groups ("group": true): one row with the common value if all members are equal, also in whether they ignore
     * armor (and not showAllSchools), otherwise a heading followed by the members. Hidden if no member exists or nothing would be shown.</li>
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
            allEqual &= member.displayed() == members.get(0).displayed() && member.armorBypassed() == members.get(0).armorBypassed();
            anySource |= !member.sources().isEmpty();
        }
        if (allEqual && !showAllSchools) {
            if (showZero || anySource) {
                Row first = members.get(0);
                Row combined = new Row(group, first.reduction(), first.sources(), first.armor(), first.pending());
                result.add(new VisibleRow(combined, Display.GROUP, List.copyOf(members), null));
            }
            return;
        }
        Row heading = new Row(group, 0.0, List.of(), null, false);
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
        // Also without an item provider: the enchantments decide about the protection points.
        for (EquipmentSlot slot : ITEM_SLOTS) {
            hash = hash * 31 + ItemStack.hashItemAndComponents(player.getItemBySlot(slot));
        }
        if (hasItemProvider() && definitions.accessorySlots() != ResistanceDefinitions.AccessorySlots.IGNORE) {
            for (AccessorySlotSource.EquippedAccessory accessory : GearscopeServices.slotSource().equippedAccessories(player)) {
                hash = hash * 31 + accessory.slotTranslationKey().hashCode();
                hash = hash * 31 + ItemStack.hashItemAndComponents(accessory.stack());
            }
        }
        hash = hash * 31 + player.getArmorValue();
        hash = hash * 31 + Double.hashCode(player.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        hash = hash * 31 + Float.hashCode(player.getMaxHealth());
        MobEffectInstance resistance = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        hash = hash * 31 + (resistance != null ? resistance.getAmplifier() : -1);
        hash = hash * 31 + (GearscopeClientConfig.RESISTANCE_SHOW_ARMOR.get() ? 1 : 0);
        hash = hash * 31 + GearscopeClientConfig.armorHits().hashCode();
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
        return instance != null ? value(instance) : Double.NaN;
    }

    /** The attribute's value; the server's one if it does not sync the attribute (Spell Engine's damage_taken). */
    private static double value(AttributeInstance instance) {
        if (!instance.getAttribute().value().isClientSyncable()) {
            Double value = instance.getAttribute().unwrapKey().map(key -> ServerReductions.attribute(key.location())).orElse(null);
            if (value != null) {
                return value;
            }
        }
        return instance.getValue();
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

    /** A damage type row with everything that acts before armor; computed without the server. */
    private record LocalRow(ResistanceDefinitions.RowDefinition definition, DamageSource damageSource, List<Source> sources) {
        double factor() {
            return product(this.sources);
        }
    }

    /** Product of the counted factors. */
    private static double product(List<Source> sources) {
        double product = 1.0;
        for (Source source : sources) {
            if (source.counted()) {
                product *= source.factor();
            }
        }
        return product;
    }

    private static DamageReductionRequestPayload request(Player player, int id) {
        List<Double> shares = armorShares(player);
        Map<ResourceLocation, DamageReductionRequestPayload.Query> queries = new LinkedHashMap<>();
        for (LocalRow row : localRows(player)) {
            List<Float> hits = new ArrayList<>();
            if (!row.damageSource().is(DamageTypeTags.BYPASSES_ARMOR)) {
                for (double share : shares) {
                    hits.add((float) Math.max(MIN_HIT, share * player.getMaxHealth() * row.factor()));
                }
            }
            queries.putIfAbsent(row.definition().damageType(), new DamageReductionRequestPayload.Query(row.definition().damageType(), hits));
        }
        Set<ResourceLocation> attributes = new LinkedHashSet<>();
        for (ResistanceDefinitions.AttributeSource source : ResistancesLoader.definitions().attributeSources()) {
            if (BuiltInRegistries.ATTRIBUTE.getHolder(source.attribute()).filter(holder -> !holder.value().isClientSyncable()).isPresent()) {
                attributes.add(source.attribute());
            }
        }
        return new DamageReductionRequestPayload(id,
                queries.values().stream().limit(DamageReductionRequestPayload.MAX_QUERIES).toList(),
                attributes.stream().limit(DamageReductionRequestPayload.MAX_ATTRIBUTES).toList());
    }

    /** Hits of the armor table as shares of the max health; empty if armor is not shown. */
    private static List<Double> armorShares(Player player) {
        return GearscopeClientConfig.RESISTANCE_SHOW_ARMOR.get() && player.getArmorValue() > 0 ? GearscopeClientConfig.armorHits() : List.of();
    }

    private static List<Row> compute(Player player, boolean pending) {
        List<Double> shares = armorShares(player);
        MobEffectInstance resistance = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        List<Row> rows = new ArrayList<>();
        for (LocalRow local : localRows(player)) {
            DamageSource damageSource = local.damageSource();
            DamageReductionResponsePayload.Answer answer = ServerReductions.answer(local.definition().damageType());
            List<Source> afterArmor = new ArrayList<>();
            // Same conditions and formula as LivingEntity.getDamageAfterMagicAbsorb.
            if (resistance != null && !damageSource.is(DamageTypeTags.BYPASSES_EFFECTS) && !damageSource.is(DamageTypeTags.BYPASSES_RESISTANCE)) {
                afterArmor.add(Source.effect(resistance, Math.max(0.0, 1.0 - (resistance.getAmplifier() + 1) * 0.2)));
            }
            if (answer != null && answer.points() > 0.0F) {
                afterArmor.add(Source.protection(new Protection(answer.points(), answer.maxPoints()), answer.protectionFactor()));
            }

            double fixed = local.factor() * product(afterArmor);
            List<Source> sources = new ArrayList<>(local.sources());
            sources.addAll(afterArmor);
            rows.add(new Row(local.definition(), 1.0 - fixed, List.copyOf(sources),
                    shares.isEmpty() ? null : armor(player, damageSource, shares, answer, fixed), pending));
        }
        return List.copyOf(rows);
    }

    /** @param fixed damage factor of everything but the armor */
    private static Armor armor(Player player, DamageSource damageSource, List<Double> shares,
            @Nullable DamageReductionResponsePayload.Answer answer, double fixed) {
        boolean bypassed = damageSource.is(DamageTypeTags.BYPASSES_ARMOR);
        List<ArmorHit> hits = new ArrayList<>();
        if (!bypassed && answer != null && answer.armorFactors().size() == shares.size()) {
            for (int i = 0; i < shares.size(); i++) {
                double factor = answer.armorFactors().get(i);
                hits.add(new ArmorHit(shares.get(i), shares.get(i) * player.getMaxHealth(), 1.0 - factor, 1.0 - fixed * factor));
            }
        }
        return new Armor(player.getArmorValue(), player.getAttributeValue(Attributes.ARMOR_TOUGHNESS), bypassed, List.copyOf(hits));
    }

    private static List<LocalRow> localRows(Player player) {
        ResistanceDefinitions definitions = ResistancesLoader.definitions();
        Optional<? extends Registry<DamageType>> damageTypes = player.level().registryAccess().registry(Registries.DAMAGE_TYPE);
        if (damageTypes.isEmpty()) {
            return List.of();
        }
        List<AccessorySlotSource.EquippedAccessory> accessories = hasItemProvider()
                && definitions.accessorySlots() != ResistanceDefinitions.AccessorySlots.IGNORE
                ? GearscopeServices.slotSource().equippedAccessories(player) : List.of();
        boolean countAccessories = definitions.accessorySlots() == ResistanceDefinitions.AccessorySlots.COUNT;

        List<LocalRow> rows = new ArrayList<>();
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
            // Attributes act when the damage starts (falls: even before), Apotheosis' items after that.
            addAttributeSources(player, definitions.attributeSources(), damageSource, sources);
            for (EquipmentSlot slot : ITEM_SLOTS) {
                ItemStack stack = player.getItemBySlot(slot);
                if (!stack.isEmpty()) {
                    Component slotName = Component.translatable("gearscope.resist.slot." + slot.getName());
                    itemProvider.collect(stack, damageSource, player, (name, factor) -> sources.add(
                            Source.item(new ItemOrigin(slotName, stack, name), factor, SourceKind.ITEM, true)));
                }
            }
            for (AccessorySlotSource.EquippedAccessory accessory : accessories) {
                Component slotName = Component.translatable(accessory.slotTranslationKey());
                itemProvider.collect(accessory.stack(), damageSource, player, (name, factor) -> sources.add(
                        Source.item(new ItemOrigin(slotName, accessory.stack(), name), factor, SourceKind.ACCESSORY, countAccessories)));
            }
            rows.add(new LocalRow(definition, damageSource, List.copyOf(sources)));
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
                    List<AttributeValue> attributes = new ArrayList<>();
                    for (SpellPowerBridge.Entry entry : SpellPowerBridge.entries()) {
                        AttributeInstance instance = player.getAttribute(entry.attribute());
                        if (instance != null && damageSource.is(entry.damageTypes())) {
                            attributes.add(new AttributeValue(entry.attribute(), instance.getValue()));
                        }
                    }
                    if (attributes.isEmpty()) {
                        attributes.add(new AttributeValue(holder.get(), attributeValue(player, definition.attribute())));
                    }
                    sources.add(Source.attribute(attributes, factor, false));
                }
                case MULTIPLIER -> {
                    AttributeInstance instance = player.getAttribute(holder.get());
                    if (instance == null || (definition.damageTag() != null
                            && !damageSource.is(TagKey.create(Registries.DAMAGE_TYPE, definition.damageTag())))) {
                        continue;
                    }
                    double value = value(instance);
                    double factor = Math.max(0.0, value);
                    if (factor != 1.0) {
                        sources.add(Source.attribute(List.of(new AttributeValue(holder.get(), value)), factor, false));
                    }
                }
                case SPELL_ENGINE_DAMAGE_TAKEN -> {
                    AttributeInstance instance = player.getAttribute(holder.get());
                    double base = holder.get().value().getDefaultValue();
                    if (instance == null || base == 0.0) {
                        continue;
                    }
                    double value = value(instance);
                    double factor = Math.max(0.0, value / base);
                    if (factor != 1.0) {
                        sources.add(Source.attribute(List.of(new AttributeValue(holder.get(), value)), factor, true));
                    }
                }
            }
        }
    }

    // --- Text ---

    /** "21.3 %" (one decimal). */
    public static String totalText(double reduction) {
        return TOTAL_FORMAT.format(Math.round(reduction * 1000.0) / 10.0) + " %";
    }

    /** "10 %" / "33.3 %" (decimal only when needed). */
    static String sourceText(double reduction) {
        return SOURCE_FORMAT.format(Math.round(reduction * 1000.0) / 10.0) + " %";
    }

    /** What is left of 100 damage ("66.2"), rounded so that it adds up to 100 with {@link #totalText}. */
    static String remainingText(double reduction) {
        return SOURCE_FORMAT.format((1000 - Math.round(reduction * 1000.0)) / 10.0);
    }

    /** An attribute value with up to two decimals. */
    static String valueText(double value) {
        return VALUE_FORMAT.format(value);
    }

    /** The size of a hit: "20", "12.5". */
    static String damageText(double damage) {
        return SOURCE_FORMAT.format(damage);
    }

    static Component translatedOr(String key, String fallback) {
        return I18n.exists(key) ? Component.translatable(key) : Component.literal(fallback);
    }
}
