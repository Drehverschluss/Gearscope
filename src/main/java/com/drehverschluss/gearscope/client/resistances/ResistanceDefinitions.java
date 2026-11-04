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
        /** Listed in the tooltip (grey, "no effect in accessory slots"), not counted. */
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
     * @param parent  id of the row or group this one belongs to, or null
     * @param nameKey translation key of the display name
     * @param descKey translation key of the description in the tooltip
     */
    public record RowDefinition(String id, @Nullable ResourceLocation damageType, int order, @Nullable String parent, String nameKey,
            String descKey, boolean group) {
    }

    /** @param damageTag MULTIPLIER only: the factor only applies to damage with this tag (null = all damage) */
    public record AttributeSource(ResourceLocation attribute, SourceType type, @Nullable ResourceLocation damageTag) {
    }

    public static final ResistanceDefinitions DEFAULT = new ResistanceDefinitions(AccessorySlots.INFO, List.of(
            row("physical", "minecraft:player_attack", 10, null),
            row("projectile", "minecraft:arrow", 20, null),
            row("fire", "minecraft:on_fire", 30, null),
            row("explosion", "minecraft:explosion", 40, null),
            row("lightning", "minecraft:lightning_bolt", 50, null),
            row("fall", "minecraft:fall", 60, null),
            row("magic", "minecraft:magic", 70, null),
            group("spells", 75),
            row("arcane", "spell_power:arcane", 76, "spells"),
            row("spell_fire", "spell_power:fire", 77, "spells"),
            row("frost", "spell_power:frost", 78, "spells"),
            row("soul", "spell_power:soul", 79, "spells"),
            row("spell_lightning", "spell_power:lightning", 80, "spells")
    ), List.of(
            new AttributeSource(ResourceLocation.parse("spell_power:resistance.generic"), SourceType.SPELL_POWER_RESISTANCE, null),
            new AttributeSource(ResourceLocation.parse("minecraft:generic.fall_damage_multiplier"), SourceType.MULTIPLIER,
                    ResourceLocation.parse("minecraft:is_fall")),
            new AttributeSource(ResourceLocation.parse("spell_engine:damage_taken"), SourceType.SPELL_ENGINE_DAMAGE_TAKEN, null)
    ));

    static RowDefinition row(String id, String damageType, int order, @Nullable String parent) {
        return new RowDefinition(id, ResourceLocation.parse(damageType), order, parent, defaultNameKey(id), defaultNameKey(id) + ".desc", false);
    }

    static RowDefinition group(String id, int order) {
        return new RowDefinition(id, null, order, null, defaultNameKey(id), defaultNameKey(id) + ".desc", true);
    }

    static String defaultNameKey(String id) {
        return "gearscope.resist." + id;
    }
}
