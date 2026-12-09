package com.drehverschluss.gearscope.client.style;

import com.drehverschluss.gearscope.Gearscope;
import com.drehverschluss.gearscope.client.GearscopeClientConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The loaded styles and the active one (client config [style] style). An unknown style id (e.g. a resource pack
 * that is not loaded) shows the original style and is reported once; the config value is kept, so the style comes
 * back when its pack does.
 */
public final class GearscopeStyles {
    public static final ResourceLocation ORIGINAL_ID = Gearscope.id("original");
    // The original style's textures keep their old paths, so resource packs that replace them still work.
    public static final ResourceLocation ORIGINAL_SLOT = Gearscope.id("textures/gui/slot.png");
    public static final ResourceLocation ORIGINAL_SLOT_COSMETIC = Gearscope.id("textures/gui/slot_cosmetic.png");

    /** Used when no style file for the original style could be loaded. */
    private static final StyleDefinition BUILTIN_ORIGINAL = new StyleDefinition(ORIGINAL_ID,
            Component.translatable("gearscope.style.original"), Component.translatable("gearscope.style.original.desc"), 10,
            null, true, ORIGINAL_SLOT, ORIGINAL_SLOT_COSMETIC, Map.of(), StyleColor.originals(), StyleDefinition.CELL_SIZE, null, null);
    private static final Comparator<StyleDefinition> ORDER = Comparator.comparingInt(StyleDefinition::order)
            .thenComparing(style -> style.name().getString())
            .thenComparing(style -> style.id().toString());

    private static volatile Map<ResourceLocation, StyleDefinition> styles = Map.of();
    private static volatile boolean loaded;
    private static final Set<String> warnedUnknown = new HashSet<>();
    // The active style is asked for many times per frame; it only changes with the config value or a reload.
    @Nullable
    private static volatile String cachedSetting;
    private static volatile StyleDefinition cachedStyle = BUILTIN_ORIGINAL;

    private GearscopeStyles() {
    }

    /**
     * Called when a resource reload starts: until the styles are loaded again, the built-in original style is drawn,
     * because the textures of a style whose pack was just removed are gone already.
     */
    static void beginReload() {
        loaded = false;
        styles = Map.of();
        cachedSetting = null;
        cachedStyle = BUILTIN_ORIGINAL;
    }

    static void setLoaded(Map<ResourceLocation, StyleDefinition> loadedStyles) {
        styles = Map.copyOf(loadedStyles);
        loaded = true;
        warnedUnknown.clear();
        cachedSetting = null;
    }

    /** The style to draw with: the configured one, or the original if it is unknown. */
    public static StyleDefinition active() {
        String setting = GearscopeClientConfig.STYLE.get();
        if (setting.equals(cachedSetting)) {
            return cachedStyle;
        }
        Map<ResourceLocation, StyleDefinition> current = styles;
        boolean currentLoaded = loaded;
        ResourceLocation id = ResourceLocation.tryParse(setting);
        StyleDefinition style = id != null ? current.get(id) : null;
        if (style == null) {
            if (currentLoaded && warnedUnknown.add(setting)) {
                Gearscope.LOGGER.warn("Gearscope style \"{}\" (client config [style] style) is not available; showing the original style. Available: {}",
                        setting, all().stream().map(s -> s.id().toString()).toList());
            }
            StyleDefinition original = current.get(ORIGINAL_ID);
            style = original != null ? original : BUILTIN_ORIGINAL;
        }
        // Before the first resource reload (or during one) nothing is known yet; do not cache that state.
        if (currentLoaded && current == styles) {
            cachedSetting = setting;
            cachedStyle = style;
        }
        return style;
    }

    /** False while the resource packs are being (re)loaded; the built-in original style is shown meanwhile. */
    public static boolean isLoaded() {
        return loaded;
    }

    public static int color(StyleColor color) {
        return active().color(color);
    }

    /** The original style (from its file, or the built-in one). */
    public static StyleDefinition original() {
        StyleDefinition original = styles.get(ORIGINAL_ID);
        return original != null ? original : BUILTIN_ORIGINAL;
    }

    /** All selectable styles, sorted by order, then by name; always contains the original style. */
    public static List<StyleDefinition> all() {
        List<StyleDefinition> all = new ArrayList<>(styles.values());
        if (!styles.containsKey(ORIGINAL_ID)) {
            all.add(BUILTIN_ORIGINAL);
        }
        all.sort(ORDER);
        return all;
    }

    /** Makes a style the active one and saves the client config. */
    public static void select(ResourceLocation id) {
        GearscopeClientConfig.STYLE.set(id.toString());
        GearscopeClientConfig.SPEC.save();
    }
}
