package com.drehverschluss.gearscope.client;

import com.drehverschluss.gearscope.client.resistances.AttributesInResists;
import com.drehverschluss.gearscope.client.resistances.ResistanceDisplayMode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Client config (gearscope-client.toml). Values changed in the Gearscope screen are saved immediately.
 */
public final class GearscopeClientConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue AUTO_SCALE;
    public static final ModConfigSpec.BooleanValue CLOSE_CONTAINERS_WITH_KEY;
    public static final ModConfigSpec.EnumValue<EffectDisplayMode> EFFECT_DISPLAY;
    public static final ModConfigSpec.EnumValue<TabStyle> TAB_STYLE;
    public static final ModConfigSpec.EnumValue<ResistanceDisplayMode> RESISTANCE_DISPLAY;
    public static final ModConfigSpec.BooleanValue RESISTANCE_SHOW_ZERO;
    public static final ModConfigSpec.BooleanValue RESISTANCE_SHOW_ALL_SCHOOLS;
    public static final ModConfigSpec.EnumValue<AttributesInResists> ATTRIBUTES_IN_RESISTS;
    public static final ModConfigSpec.BooleanValue RESISTANCE_SHOW_ARMOR;
    public static final ModConfigSpec.ConfigValue<List<? extends Double>> ARMOR_HITS;
    public static final ModConfigSpec.BooleanValue HIDE_UNCHANGED;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> COLLAPSED_GROUPS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> HIDDEN_ATTRIBUTES;
    public static final ModConfigSpec.ConfigValue<String> STYLE;
    public static final ModConfigSpec.BooleanValue SHOW_STYLE_BUTTON;

    private static final int MAX_ARMOR_HITS = 5;
    private static final List<Double> DEFAULT_ARMOR_HITS = List.of(0.25, 0.5, 1.0);

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Look of the Gearscope screen").push("style");
        STYLE = builder
                .comment("The active style (namespace:name). Built in: gearscope:original, gearscope:hudscope, gearscope:vanilla,",
                        "gearscope:ashen. Resource packs can add their own styles (assets/<namespace>/gearscope/styles/<name>.json,",
                        "see docs/styles.md); all loaded styles are listed in the Gearscope settings screen (Mods -> Gearscope ->",
                        "Config, or the style button on the Gearscope screen). An unknown style shows the original style.")
                .translation("gearscope.configuration.activeStyle")
                .define("style", "gearscope:original", value -> value instanceof String text && ResourceLocation.tryParse(text) != null);
        SHOW_STYLE_BUTTON = builder
                .comment("Show the style button (opens the style selection) next to the cosmetic button on the Gearscope screen")
                .define("showStyleButton", true);
        builder.pop();
        builder.comment("The Gearscope screen").push("screen");
        AUTO_SCALE = builder
                .comment("Temporarily lower the GUI scale while Gearscope is open if the screen does not fit the window",
                        "at the current scale (the saved GUI scale option is never changed)")
                .define("autoScale", true);
        CLOSE_CONTAINERS_WITH_KEY = builder
                .comment("If the Gearscope key also closes other container screens (chests, furnaces, backpacks ...), like the",
                        "vanilla inventory key does. Useful if Gearscope is bound to E and the vanilla inventory to another key.")
                .define("closeContainersWithKey", false);
        builder.pop();
        builder.comment("Layout of the Gearscope screen").push("layout");
        TAB_STYLE = builder
                .comment("Tabs at the top of the attribute scroll (Attributes / Resists / Effects, order set in layout.json);",
                        "they always fill the scroll width:",
                        "AUTO  - text if all tabs fit as text; otherwise the active tab shows icon and name, the others only",
                        "        their icon (name on hover).",
                        "TEXT  - always text (shortened with \"...\" if needed).",
                        "ICONS - always only icons (set per tab in layout.json), spread evenly over the width.")
                .defineEnum("tabStyle", TabStyle.AUTO);
        builder.pop();
        builder.comment("Active effects (potions, buffs) on the Gearscope screen").push("effects");
        EFFECT_DISPLAY = builder
                .comment("TOP          - row of effect tiles above the Gearscope frame. If there is not enough room",
                        "               above the frame (small window / auto scale), SCROLL_TAB is used instead.",
                        "SCROLL_GROUP - an \"Effects\" group at the top of the attribute scroll.",
                        "SCROLL_TAB   - two tabs at the top of the attribute scroll: \"Attributes\" and \"Effects\".",
                        "OFF          - no effect display.")
                .defineEnum("display", EffectDisplayMode.SCROLL_TAB);
        builder.pop();
        builder.comment("Damage reductions (protection, armor, Apotheosis affixes and gems, Spell Power resistance, ...) on the Gearscope screen.",
                "Which damage types and sources are shown is set in assets/gearscope/gearscope/resistances.json.").push("resistances");
        RESISTANCE_DISPLAY = builder
                .comment("SCROLL_TAB   - a \"Resists\" tab next to \"Attributes\" (and \"Effects\") at the top of the attribute",
                        "               scroll.",
                        "SCROLL_GROUP - a \"Resistances\" group at the top of the attribute scroll (next to \"Effects\", if",
                        "               the effects are shown as a group).",
                        "OFF          - no resistance display.",
                        "The order of the tabs and of these groups is set by attributes.tab_order in layout.json",
                        "(default: Attributes, Resists, Effects).")
                .translation("gearscope.configuration.resistanceDisplay")
                .defineEnum("display", ResistanceDisplayMode.SCROLL_TAB);
        RESISTANCE_SHOW_ZERO = builder
                .comment("Also show damage types with 0 % reduction")
                .define("showZero", false);
        RESISTANCE_SHOW_ALL_SCHOOLS = builder
                .comment("Always list every entry of a group (e.g. the spell schools) separately, and always show sub rows",
                        "even if their value equals the parent row")
                .define("showAllSchools", false);
        ATTRIBUTES_IN_RESISTS = builder
                .comment("MOVE - attributes used as resistance sources (see resistances.json) are only shown in the",
                        "       resistance display, not in the attribute list.",
                        "COPY - shown in both places.",
                        "OFF  - only in the attribute list (their values still count in the resistance totals).")
                .defineEnum("attributesInResists", AttributesInResists.COPY);
        RESISTANCE_SHOW_ARMOR = builder
                .comment("Show in the tooltip of a damage type what your armor does against it")
                .define("showArmor", true);
        ARMOR_HITS = builder
                .comment("Armor helps less against bigger hits, so the tooltip lists some hits as examples: shares of your max",
                        "health (0.25 = a hit for a quarter of your max health). 1 to 5 values between 0.05 and 5.")
                .defineList(List.of("armorHits"), () -> DEFAULT_ARMOR_HITS, () -> 1.0, GearscopeClientConfig::isArmorHit,
                        ModConfigSpec.Range.of(1, MAX_ARMOR_HITS));
        builder.pop();
        builder.comment("Attribute list on the Gearscope screen").push("attributes");
        HIDE_UNCHANGED = builder
                .comment("Only show attributes whose value differs from their base value")
                .define("hideUnchanged", false);
        COLLAPSED_GROUPS = builder
                .comment("Attribute groups that are collapsed (group ids, e.g. \"magic\")")
                .defineListAllowEmpty("collapsedGroups", List.of(), () -> "other", value -> value instanceof String);
        HIDDEN_ATTRIBUTES = builder
                .comment("Attributes that are never shown. Formats:",
                        "  minecraft:generic.luck  - a single attribute",
                        "  some_mod:*              - every attribute of a namespace",
                        "  !some_mod:visible_one   - shows an attribute again that a wildcard above hid",
                        "Attributes hidden by Apothic Attributes' \"Hidden Attributes\" config are hidden as well.")
                .defineListAllowEmpty("hiddenAttributes", List.of(), () -> "some_mod:*", value -> value instanceof String);
        builder.pop();
        SPEC = builder.build();
    }

    private GearscopeClientConfig() {
    }

    // TOML reads "1" as an integer.
    private static boolean isArmorHit(Object value) {
        return value instanceof Number number && number.doubleValue() >= 0.05 && number.doubleValue() <= 5.0;
    }

    /** The hits of the armor table as shares of the max health, ascending. */
    public static List<Double> armorHits() {
        List<?> values = ARMOR_HITS.get();
        return values.stream().filter(GearscopeClientConfig::isArmorHit).map(value -> ((Number) value).doubleValue())
                .distinct().sorted().limit(MAX_ARMOR_HITS).toList();
    }

    public static boolean isCollapsed(String groupId) {
        return COLLAPSED_GROUPS.get().contains(groupId);
    }

    public static void setCollapsed(String groupId, boolean collapsed) {
        List<String> groups = new ArrayList<>(COLLAPSED_GROUPS.get());
        groups.remove(groupId);
        if (collapsed) {
            groups.add(groupId);
        }
        COLLAPSED_GROUPS.set(groups);
        SPEC.save();
    }

    public static void setShowStyleButton(boolean show) {
        SHOW_STYLE_BUTTON.set(show);
        SPEC.save();
    }

    public static void setHideUnchanged(boolean hideUnchanged) {
        HIDE_UNCHANGED.set(hideUnchanged);
        SPEC.save();
    }
}
