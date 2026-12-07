package com.drehverschluss.gearscope.client.resistances;

import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;

/**
 * Contents of assets/gearscope/gearscope/resistances.json (see docs/resistances.md). {@link #DEFAULT} is the
 * built-in copy of the file shipped with Gearscope.
 */
public record ResistanceDefinitions(AccessorySlots accessorySlots, List<RowDefinition> rows, List<AttributeSource> attributeSources) {
    /** How damage reductions on items in accessory slots are treated. */
    public enum AccessorySlots {
        /** Listed in the tooltip (dark grey, "accessory slot, not counted"), not counted. */
        INFO,
        /** Counted like armor. */
        COUNT,
        /** Not looked at. */
        IGNORE;

        @Nullable
        static AccessorySlots byName(String name) {
            for (AccessorySlots value : values()) {
                if (value.name().equalsIgnoreCase(name)) {
                    return value;
                }
            }
            return null;
        }
    }

    /** Kind of attribute source. */
    public enum SourceType {
        /** Spell Power's resistance attributes, via SpellResistance.resist (all entries of the Spell Power API). */
        SPELL_POWER_RESISTANCE,
        /** The attribute value multiplies the damage (optionally only damage with damage_tag). */
        MULTIPLIER,
        /** Spell Engine's "damage taken": damage times value / default value, for all damage. */
        SPELL_ENGINE_DAMAGE_TAKEN;

        public String id() {
            return this.name().toLowerCase(Locale.ROOT);
        }

        @Nullable
        static SourceType byId(String id) {
            for (SourceType value : values()) {
                if (value.id().equals(id)) {
                    return value;
                }
            }
            return null;
        }
    }

    /**
     * One row. Either a damage type row ({@code damageType} set) or a group ({@code group}: no damage type, its value
     * comes from the rows that name it as parent).
     *
     * @param parent          id of the row or group this one belongs to, or null
     * @param nameKey         translation key of the display name
     * @param descKey         translation key of the description in the tooltip
     * @param icon            icon in front of the name, or null for none
     * @param childrenFromTag groups only: every damage type in this tag becomes a member (unless listed or excluded)
     * @param exclude         groups only: damage types never added from {@code childrenFromTag}
     * @param autoName        members added from a tag: name used if {@code nameKey} has no translation; null otherwise
     */
    public record RowDefinition(String id, @Nullable ResourceLocation damageType, int order, @Nullable String parent, String nameKey,
            String descKey, boolean group, @Nullable Icon icon, @Nullable ResourceLocation childrenFromTag, List<ResourceLocation> exclude,
            @Nullable String autoName) {
        /** Whether this member was added from its group's {@code children_from_tag}. */
        public boolean automatic() {
            return this.autoName != null;
        }
    }

    /**
     * Icon of a row; the first one that exists is used: the attribute's icon (like in the attribute list), a texture,
     * an item.
     */
    public record Icon(@Nullable ResourceLocation attribute, @Nullable ResourceLocation texture, @Nullable ResourceLocation item) {
    }

    /** @param damageTag MULTIPLIER only: the factor only applies to damage with this tag (null = all damage) */
    public record AttributeSource(ResourceLocation attribute, SourceType type, @Nullable ResourceLocation damageTag) {
    }

    public static final ResistanceDefinitions DEFAULT = new ResistanceDefinitions(AccessorySlots.INFO, List.of(
            row("physical", "minecraft:player_attack", 10, null, icon("minecraft:generic.armor", null, "minecraft:iron_sword")),
            row("projectile", "minecraft:arrow", 20, null, icon("apothic_attributes:projectile_damage", null, "minecraft:arrow")),
            row("fire", "minecraft:on_fire", 30, null, icon("apothic_attributes:fire_damage", null, "minecraft:blaze_powder")),
            row("explosion", "minecraft:explosion", 40, null, icon(null, null, "minecraft:tnt")),
            row("lightning", "minecraft:lightning_bolt", 50, null, icon("spell_power:lightning", null, "minecraft:lightning_rod")),
            row("fall", "minecraft:fall", 60, null, icon("minecraft:generic.fall_damage_multiplier", null, "minecraft:feather")),
            row("magic", "minecraft:magic", 70, null, icon(null, null, "minecraft:potion")),
            new RowDefinition("spells", null, 75, null, defaultNameKey("spells"), defaultNameKey("spells") + ".desc", true,
                    icon("spell_power:resistance.generic", "spell_power:textures/mob_effect/generic.png", null),
                    ResourceLocation.parse("spell_power:all"),
                    List.of(ResourceLocation.parse("spell_power:healing"), ResourceLocation.parse("spell_power:generic")), null),
            row("arcane", "spell_power:arcane", 76, "spells", schoolIcon(ResourceLocation.parse("spell_power:arcane"))),
            row("spell_fire", "spell_power:fire", 77, "spells", schoolIcon(ResourceLocation.parse("spell_power:fire"))),
            row("frost", "spell_power:frost", 78, "spells", schoolIcon(ResourceLocation.parse("spell_power:frost"))),
            row("soul", "spell_power:soul", 79, "spells", schoolIcon(ResourceLocation.parse("spell_power:soul"))),
            row("spell_lightning", "spell_power:lightning", 80, "spells", schoolIcon(ResourceLocation.parse("spell_power:lightning")))
    ), List.of(
            new AttributeSource(ResourceLocation.parse("spell_power:resistance.generic"), SourceType.SPELL_POWER_RESISTANCE, null),
            new AttributeSource(ResourceLocation.parse("minecraft:generic.fall_damage_multiplier"), SourceType.MULTIPLIER,
                    ResourceLocation.parse("minecraft:is_fall")),
            new AttributeSource(ResourceLocation.parse("spell_engine:damage_taken"), SourceType.SPELL_ENGINE_DAMAGE_TAKEN, null)
    ));

    static RowDefinition row(String id, String damageType, int order, @Nullable String parent, @Nullable Icon icon) {
        return new RowDefinition(id, ResourceLocation.parse(damageType), order, parent, defaultNameKey(id), defaultNameKey(id) + ".desc", false,
                icon, null, List.of(), null);
    }

    static Icon icon(@Nullable String attribute, @Nullable String texture, @Nullable String item) {
        return new Icon(attribute != null ? ResourceLocation.parse(attribute) : null, texture != null ? ResourceLocation.parse(texture) : null,
                item != null ? ResourceLocation.parse(item) : null);
    }

    /**
     * Icon of a spell school damage type: the school's attribute icon (Spell Power names its school attributes like the
     * damage types), otherwise the mob effect texture of that name; the group's icon if neither exists.
     */
    public static Icon schoolIcon(ResourceLocation damageType) {
        return new Icon(damageType, damageType.withPath(path -> "textures/mob_effect/" + path + ".png"), null);
    }

    static String defaultNameKey(String id) {
        return "gearscope.resist." + id;
    }
}
