package com.drehverschluss.gearscope.client.style;

import com.drehverschluss.gearscope.Gearscope;
import com.drehverschluss.gearscope.client.LayoutLoader;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.Reader;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads every assets/&lt;namespace&gt;/gearscope/styles/&lt;name&gt;.json (id namespace:name; the topmost resource pack
 * wins per file). A file that is no valid JSON object is left out with a warning; a missing or invalid value, or a
 * texture that does not exist, is reported and replaced by the value of the original style. Format: docs/styles.md.
 */
public final class StylesLoader extends SimplePreparableReloadListener<Map<ResourceLocation, StyleDefinition>> {
    private static final String DIRECTORY = "gearscope/styles";
    private static final String EXTENSION = ".json";
    private static final int DEFAULT_ORDER = 1000;
    private static final int DEFAULT_BACKGROUND_WIDTH = 1440;
    private static final int DEFAULT_BACKGROUND_HEIGHT = 810;

    @Override
    protected Map<ResourceLocation, StyleDefinition> prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        GearscopeStyles.beginReload();
        Map<ResourceLocation, StyleDefinition> styles = new LinkedHashMap<>();
        Map<ResourceLocation, Resource> files = resourceManager.listResources(DIRECTORY, location -> location.getPath().endsWith(EXTENSION));
        for (Map.Entry<ResourceLocation, Resource> file : files.entrySet()) {
            ResourceLocation location = file.getKey();
            String path = location.getPath();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(location.getNamespace(),
                    path.substring(DIRECTORY.length() + 1, path.length() - EXTENSION.length()));
            try (Reader reader = file.getValue().openAsReader()) {
                JsonElement root = JsonParser.parseReader(reader);
                if (!root.isJsonObject()) {
                    Gearscope.LOGGER.warn("Style file {} ({}) is not a JSON object; the style is left out", location, file.getValue().sourcePackId());
                    continue;
                }
                styles.put(id, new Reading(location, resourceManager).read(id, root.getAsJsonObject()));
            } catch (Exception e) {
                Gearscope.LOGGER.warn("Failed to read style file {} ({}); the style is left out: {}", location, file.getValue().sourcePackId(),
                        e.toString());
            }
        }
        return styles;
    }

    @Override
    protected void apply(Map<ResourceLocation, StyleDefinition> styles, ResourceManager resourceManager, ProfilerFiller profiler) {
        GearscopeStyles.setLoaded(styles);
        Gearscope.LOGGER.debug("Loaded {} Gearscope styles: {}", styles.size(), styles.keySet());
    }

    /** Reads one style file; every problem is logged with the file name. */
    private record Reading(ResourceLocation file, ResourceManager resourceManager) {
        StyleDefinition read(ResourceLocation id, JsonObject root) {
            Component name = this.text(root, "name");
            if (name == null) {
                name = Component.literal(id.toString());
            }
            Component description = this.text(root, "description");
            int order = DEFAULT_ORDER;
            if (root.has("order")) {
                Integer value = this.integer(root.get("order"), "order", Integer.MIN_VALUE);
                if (value != null) {
                    order = value;
                }
            }

            StyleDefinition.Background background = null;
            boolean linear = true;
            if (root.has("background")) {
                if (root.get("background").isJsonObject()) {
                    JsonObject section = root.getAsJsonObject("background");
                    if (section.has("texture")) {
                        ResourceLocation texture = this.texture(section.get("texture"), "background.texture");
                        Integer width = section.has("width") ? this.integer(section.get("width"), "background.width", 1) : null;
                        Integer height = section.has("height") ? this.integer(section.get("height"), "background.height", 1) : null;
                        if (texture != null) {
                            background = new StyleDefinition.Background(texture,
                                    width != null ? width : DEFAULT_BACKGROUND_WIDTH, height != null ? height : DEFAULT_BACKGROUND_HEIGHT);
                        }
                    }
                    if (section.has("filter")) {
                        String filter = section.get("filter").isJsonPrimitive() ? section.get("filter").getAsString() : "";
                        switch (filter) {
                            case "linear" -> linear = true;
                            case "nearest" -> linear = false;
                            default -> this.warn("background.filter", "expected \"linear\" or \"nearest\"");
                        }
                    }
                } else {
                    this.warn("background", "expected an object");
                }
            }

            ResourceLocation slot = this.slotTexture(root, "slot", GearscopeStyles.ORIGINAL_SLOT);
            ResourceLocation slotCosmetic = this.slotTexture(root, "slot_cosmetic", GearscopeStyles.ORIGINAL_SLOT_COSMETIC);

            Map<SlotGroup, Optional<ResourceLocation>> groups = new EnumMap<>(SlotGroup.class);
            if (root.has("slot_groups")) {
                if (root.get("slot_groups").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("slot_groups").entrySet()) {
                        String key = "slot_groups." + entry.getKey();
                        SlotGroup group = SlotGroup.byKey(entry.getKey());
                        if (group == null) {
                            this.warn(key, "unknown slot group");
                        } else if (entry.getValue().isJsonPrimitive() && "none".equals(entry.getValue().getAsString())) {
                            groups.put(group, Optional.empty());
                        } else {
                            ResourceLocation texture = this.texture(entry.getValue(), key);
                            if (texture != null) {
                                groups.put(group, Optional.of(texture));
                            }
                        }
                    }
                } else {
                    this.warn("slot_groups", "expected an object");
                }
            }

            int[] colors = StyleColor.originals();
            if (root.has("colors")) {
                if (root.get("colors").isJsonObject()) {
                    for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("colors").entrySet()) {
                        String key = "colors." + entry.getKey();
                        StyleColor color = StyleColor.byKey(entry.getKey());
                        if (color == null) {
                            this.warn(key, "unknown color key");
                            continue;
                        }
                        Integer value = entry.getValue().isJsonPrimitive() ? parseColor(entry.getValue().getAsString()) : null;
                        if (value == null) {
                            this.warn(key, "expected \"#RRGGBB\" or \"#AARRGGBB\"");
                        } else {
                            colors[color.ordinal()] = value;
                        }
                    }
                } else {
                    this.warn("colors", "expected an object");
                }
            }
            int slotSize = StyleDefinition.CELL_SIZE;
            if (root.has("slot_size")) {
                JsonElement element = root.get("slot_size");
                int value = element instanceof JsonPrimitive primitive && primitive.isNumber() ? primitive.getAsInt() : -1;
                if (value >= StyleDefinition.CELL_SIZE && value <= StyleDefinition.MAX_SLOT_SIZE && value % 2 == 0
                        && element.getAsDouble() == value) {
                    slotSize = value;
                } else {
                    this.warn("slot_size", "expected an even whole number from " + StyleDefinition.CELL_SIZE + " to "
                            + StyleDefinition.MAX_SLOT_SIZE);
                }
            }
            ResourceLocation slotCosmeticTray = root.has("slot_cosmetic_tray") ? this.texture(root.get("slot_cosmetic_tray"), "slot_cosmetic_tray") : null;

            JsonObject layout = null;
            if (root.has("layout")) {
                if (root.get("layout").isJsonObject()) {
                    layout = LayoutLoader.checkStyleLayout(root.getAsJsonObject("layout"), this.file);
                } else {
                    this.warn("layout", "expected an object");
                }
            }
            return new StyleDefinition(id, name, description, order, background, linear, slot, slotCosmetic, groups, colors,
                    slotSize, slotCosmeticTray, layout);
        }

        @Nullable
        private Component text(JsonObject root, String key) {
            if (!root.has(key)) {
                return null;
            }
            JsonElement element = root.get(key);
            if (!element.isJsonPrimitive()) {
                this.warn(key, "expected a string");
                return null;
            }
            String text = element.getAsString();
            // A translation key or plain text: without a translation the text itself is shown.
            return Component.translatableWithFallback(text, text);
        }

        @Nullable
        private Integer integer(JsonElement element, String key, int min) {
            if (element instanceof JsonPrimitive primitive && primitive.isNumber()) {
                int value = primitive.getAsInt();
                if (value >= min) {
                    return value;
                }
            }
            this.warn(key, min > Integer.MIN_VALUE ? "expected a whole number of at least " + min : "expected a whole number");
            return null;
        }

        private ResourceLocation slotTexture(JsonObject root, String key, ResourceLocation original) {
            if (!root.has(key)) {
                return original;
            }
            ResourceLocation texture = this.texture(root.get(key), key);
            return texture != null ? texture : original;
        }

        /** A texture location that exists in the loaded resource packs, or null (with a warning). */
        @Nullable
        private ResourceLocation texture(JsonElement element, String key) {
            ResourceLocation location = element.isJsonPrimitive() ? ResourceLocation.tryParse(element.getAsString()) : null;
            if (location == null) {
                this.warn(key, "expected a texture location such as \"mymod:textures/gui/background.png\"");
                return null;
            }
            if (this.resourceManager.getResource(location).isEmpty()) {
                this.warn(key, "texture " + location + " does not exist");
                return null;
            }
            return location;
        }

        private void warn(String key, String problem) {
            Gearscope.LOGGER.warn("Style file {}: {}: {}; using the value of the original style", this.file, key, problem);
        }
    }

    /** "#RRGGBB" (opaque) or "#AARRGGBB"; null if invalid. */
    @Nullable
    static Integer parseColor(String text) {
        if (!text.startsWith("#") || (text.length() != 7 && text.length() != 9)) {
            return null;
        }
        try {
            long value = Long.parseLong(text.substring(1), 16);
            return text.length() == 7 ? (int) (0xFF000000L | value) : (int) value;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
