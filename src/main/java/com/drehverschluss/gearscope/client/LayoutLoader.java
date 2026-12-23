package com.drehverschluss.gearscope.client;

import com.drehverschluss.gearscope.Gearscope;
import com.drehverschluss.gearscope.core.GearscopeLayout;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads assets/gearscope/gearscope/layout.json (the topmost resource pack wins). Every missing entry keeps
 * its built-in default; invalid entries are reported in the log and replaced by the default as well. The
 * format is described in docs/layout.md. The same reading applies the "layout" section of a style file on top
 * (see {@link ActiveLayout}).
 */
public final class LayoutLoader extends SimplePreparableReloadListener<JsonObject> {
    public static final ResourceLocation LOCATION = Gearscope.id("gearscope/layout.json");
    // Sections a style's layout may not change: the screen size is shared, the background comes from the style file.
    private static final List<String> NOT_IN_STYLES = List.of("screen", "background");

    /** The parsed layout.json, or null when there is none (or it is broken); read and checked once per reload. */
    @Override
    @Nullable
    protected JsonObject prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        Optional<Resource> resource = resourceManager.getResource(LOCATION);
        if (resource.isEmpty()) {
            Gearscope.LOGGER.warn("{} not found; using the built-in layout", LOCATION);
            return null;
        }
        try (Reader reader = resource.get().openAsReader()) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                Gearscope.LOGGER.warn("{} is not a JSON object; using the built-in layout", LOCATION);
                return null;
            }
            // Reported once here; ActiveLayout applies it again quietly whenever the style changes.
            new Reading(root.getAsJsonObject(), LOCATION, true, false).apply(new GearscopeLayout.Builder());
            return root.getAsJsonObject();
        } catch (Exception e) {
            Gearscope.LOGGER.warn("Failed to read {}; using the built-in layout", LOCATION, e);
            return null;
        }
    }

    @Override
    protected void apply(@Nullable JsonObject layout, ResourceManager resourceManager, ProfilerFiller profiler) {
        // An open Gearscope screen moves its slots to the new positions once the reload is done (GearscopeScreen).
        ActiveLayout.setLayoutJson(layout);
    }

    /**
     * Checks the "layout" section of a style file and reports every problem with the file name. Returns the part that is
     * used: everything except "screen" and "background".
     */
    public static JsonObject checkStyleLayout(JsonObject layout, ResourceLocation styleFile) {
        JsonObject used = layout.deepCopy();
        for (String section : NOT_IN_STYLES) {
            if (used.remove(section) != null) {
                Gearscope.LOGGER.warn("Style file {}: layout.{} is not used in a style (the screen size is the same for all styles, "
                        + "the background comes from \"background\" of the style file)", styleFile, section);
            }
        }
        new Reading(used, styleFile, true, true).apply(new GearscopeLayout.Builder());
        return used;
    }

    /** Applies a layout.json (or a checked style layout) to {@code builder} without logging anything. */
    static void applyQuietly(JsonObject layout, ResourceLocation source, boolean style, GearscopeLayout.Builder builder) {
        new Reading(layout, source, false, style).apply(builder);
    }

    /**
     * Reads one layout.json, or the "layout" of a style file; each value falls back to the builder's current value
     * (the default, or for a style the value from layout.json) when missing or invalid.
     *
     * @param source file name for the log
     * @param log    whether problems are reported
     * @param style  whether this is a style's layout (different wording in the log)
     */
    private record Reading(JsonObject root, ResourceLocation source, boolean log, boolean style) {
        void apply(GearscopeLayout.Builder b) {
            JsonObject screen = this.section("screen");
            readInt(screen, "screen", "width", v -> b.screenWidth = v, 1);
            readInt(screen, "screen", "height", v -> b.screenHeight = v, 1);

            JsonObject background = this.section("background");
            readLocation(background, "background", "texture", v -> b.backgroundTexture = v);
            readInt(background, "background", "texture_width", v -> b.backgroundTextureWidth = v, 1);
            readInt(background, "background", "texture_height", v -> b.backgroundTextureHeight = v, 1);

            JsonObject armor = this.section("armor");
            readInt(armor, "armor", "x", v -> b.armorX = v, 0);
            readInts(armor, "armor", "y", 4, v -> b.armorY = v);
            JsonObject offhand = this.section("offhand");
            readInt(offhand, "offhand", "x", v -> b.offhandX = v, 0);
            readInt(offhand, "offhand", "y", v -> b.offhandY = v, 0);

            JsonObject inventory = this.section("inventory");
            readInt(inventory, "inventory", "x", v -> b.inventoryX = v, 0);
            readInts(inventory, "inventory", "row_y", 3, v -> b.inventoryRowY = v);
            readInt(inventory, "inventory", "slot_step", v -> b.slotStep = v, 1);
            JsonObject hotbar = this.section("hotbar");
            readInt(hotbar, "hotbar", "y", v -> b.hotbarY = v, 0);

            JsonObject crafting = this.section("crafting");
            readInts(crafting, "crafting", "x", 2, v -> b.craftX = v);
            readInts(crafting, "crafting", "y", 2, v -> b.craftY = v);
            readInt(crafting, "crafting", "result_x", v -> b.resultX = v, 0);
            readInt(crafting, "crafting", "result_y", v -> b.resultY = v, 0);
            readInt(crafting, "crafting", "arrow_y", v -> b.craftArrowY = v, 0);

            JsonObject places = this.section("places");
            if (places != null) {
                for (Map.Entry<String, JsonElement> entry : places.entrySet()) {
                    int[] position = ints(entry.getValue(), 2);
                    if (position == null) {
                        warn("places." + entry.getKey(), "expected [x, y]");
                    } else {
                        // Known places move, new names are added (and can be used in slot_places.json).
                        b.places.put(entry.getKey(), position);
                    }
                }
            }

            JsonObject tabs = this.section("tabs");
            readInt(tabs, "tabs", "x", v -> b.tabX = v, 0);
            readInt(tabs, "tabs", "y", v -> b.tabY = v, 0);
            readInt(tabs, "tabs", "step", v -> b.tabStep = v, 1);
            readInt(tabs, "tabs", "width", v -> b.tabWidth = v, 1);
            readInt(tabs, "tabs", "height", v -> b.tabHeight = v, 1);
            readInt(tabs, "tabs", "visible", v -> b.tabsVisible = v, 1);
            readInt(tabs, "tabs", "scroll_up_y", v -> b.tabScrollUpY = v, 0);
            readInt(tabs, "tabs", "arrow_width", v -> b.arrowWidth = v, 1);
            readInt(tabs, "tabs", "arrow_height", v -> b.arrowHeight = v, 1);
            JsonObject tabSlots = this.section("tab_slots");
            readInts(tabSlots, "tab_slots", "x", -1, v -> b.tabSlotX = v);
            readInt(tabSlots, "tab_slots", "y", v -> b.tabSlotY = v, 0);
            readInt(tabSlots, "tab_slots", "step", v -> b.tabSlotStep = v, 1);
            readInt(tabSlots, "tab_slots", "rows", v -> b.tabSlotRows = v, 1);
            readInt(tabSlots, "tab_slots", "page_prev_x", v -> b.pagePrevX = v, 0);
            readInt(tabSlots, "tab_slots", "page_next_x", v -> b.pageNextX = v, 0);

            JsonObject cosmetic = this.section("cosmetic_button");
            readInt(cosmetic, "cosmetic_button", "x", v -> b.cosmeticButtonX = v, 0);
            readInt(cosmetic, "cosmetic_button", "y", v -> b.cosmeticButtonY = v, 0);
            readInt(cosmetic, "cosmetic_button", "size", v -> b.cosmeticButtonSize = v, 1);
            JsonObject purseButton = this.section("purse_button");
            readInt(purseButton, "purse_button", "x", v -> b.purseButtonX = v, 0);
            readInt(purseButton, "purse_button", "y", v -> b.purseButtonY = v, 0);
            readInt(purseButton, "purse_button", "size", v -> b.purseButtonSize = v, 1);
            JsonObject recipeButton = this.section("recipe_button");
            readInt(recipeButton, "recipe_button", "x", v -> b.recipeButtonX = v, 0);
            readInt(recipeButton, "recipe_button", "y", v -> b.recipeButtonY = v, 0);
            readInt(recipeButton, "recipe_button", "size", v -> b.recipeButtonSize = v, 1);
            JsonObject modButtons = this.section("mod_buttons");
            readInt(modButtons, "mod_buttons", "x", v -> b.modButtonsX = v, 0);
            readInt(modButtons, "mod_buttons", "y", v -> b.modButtonsY = v, 0);
            readInt(modButtons, "mod_buttons", "size", v -> b.modButtonSize = v, 1);
            readInt(modButtons, "mod_buttons", "step", v -> b.modButtonStep = v, 1);

            JsonObject player = this.section("player");
            readInt(player, "player", "center_x", v -> b.playerCenterX = v, 0);
            readInt(player, "player", "feet_y", v -> b.playerFeetY = v, 0);
            readInt(player, "player", "scale", v -> b.playerScale = v, 1);
            readInt(player, "player", "box_width", v -> b.playerBoxWidth = v, 1);
            readInt(player, "player", "box_height", v -> b.playerBoxHeight = v, 1);
            readFloat(player, "player", "y_offset", v -> b.playerYOffset = v);

            JsonObject attributes = this.section("attributes");
            readInt(attributes, "attributes", "x1", v -> b.scrollX1 = v, 0);
            readInt(attributes, "attributes", "y1", v -> b.scrollY1 = v, 0);
            readInt(attributes, "attributes", "x2", v -> b.scrollX2 = v, 0);
            readInt(attributes, "attributes", "y2", v -> b.scrollY2 = v, 0);
            readInt(attributes, "attributes", "list_y", v -> b.attrListY = v, 0);
            readInt(attributes, "attributes", "checkbox_size", v -> b.attrCheckboxSize = v, 1);
            readInt(attributes, "attributes", "scrollbar_width", v -> b.attrScrollbarWidth = v, 1);
            readInt(attributes, "attributes", "header_height", v -> b.attrHeaderHeight = v, 1);
            readInt(attributes, "attributes", "row_height", v -> b.attrRowHeight = v, 1);
            readInt(attributes, "attributes", "group_gap", v -> b.attrGroupGap = v, 0);
            readInt(attributes, "attributes", "icon_size", v -> b.attrIconSize = v, 1);
            readInt(attributes, "attributes", "tab_width", v -> b.attrTabWidth = v, 1);
            readInt(attributes, "attributes", "tab_height", v -> b.attrTabHeight = v, 1);
            readInt(attributes, "attributes", "tab_gap", v -> b.attrTabGap = v, 0);
            readInt(attributes, "attributes", "tab_icon_size", v -> b.attrTabIconSize = v, 1);
            readTabOrder(attributes, b);
            JsonElement tabIcons = attributes != null ? attributes.get("tab_icons") : null;
            if (tabIcons != null && !tabIcons.isJsonObject()) {
                warn("attributes.tab_icons", "expected an object");
            } else if (tabIcons != null) {
                for (Map.Entry<String, JsonElement> entry : tabIcons.getAsJsonObject().entrySet()) {
                    String name = "attributes.tab_icons." + entry.getKey();
                    GearscopeLayout.TabIcon current = b.attrTabIcons.get(entry.getKey());
                    if (current == null) {
                        warn(name, "unknown tab (known: " + String.join(", ", b.attrTabIcons.keySet()) + ")");
                        continue;
                    }
                    if (!entry.getValue().isJsonObject()) {
                        warn(name, "expected an object");
                        continue;
                    }
                    JsonObject tab = entry.getValue().getAsJsonObject();
                    ResourceLocation[] texture = {current.texture()};
                    ResourceLocation[] item = {current.item()};
                    int[] width = {current.width()};
                    if (tab.has("texture") && tab.has("item")) {
                        warn(name, "has both \"texture\" and \"item\"; using \"texture\"");
                    }
                    if (tab.has("texture")) {
                        readLocation(tab, name, "texture", v -> {
                            texture[0] = v;
                            item[0] = null;
                        });
                    } else if (tab.has("item")) {
                        readLocation(tab, name, "item", v -> {
                            item[0] = v;
                            texture[0] = null;
                        });
                    }
                    readInt(tab, name, "width", v -> width[0] = v, 1);
                    b.attrTabIcons.put(entry.getKey(), new GearscopeLayout.TabIcon(texture[0], item[0], width[0]));
                }
            }

            JsonObject effects = this.section("effects");
            readInt(effects, "effects", "tile_width", v -> b.effectTileWidth = v, 1);
            readInt(effects, "effects", "tile_height", v -> b.effectTileHeight = v, 1);
            readInt(effects, "effects", "tile_gap", v -> b.effectTileGap = v, 0);
            readInt(effects, "effects", "frame_gap", v -> b.effectFrameGap = v, 0);
            readInt(effects, "effects", "tile_icon_size", v -> b.effectTileIconSize = v, 1);
            readInt(effects, "effects", "row_height", v -> b.effectRowHeight = v, 1);
        }

        @Nullable
        private JsonObject section(String name) {
            JsonElement element = this.root.get(name);
            if (element == null) {
                return null;
            }
            if (!element.isJsonObject()) {
                warn(name, "expected an object");
                return null;
            }
            return element.getAsJsonObject();
        }

        /**
         * attributes.tab_order: unknown or repeated ids are ignored, missing ones are appended in their default order
         * (each with a warning).
         */
        private void readTabOrder(@Nullable JsonObject section, GearscopeLayout.Builder b) {
            JsonElement element = section != null ? section.get("tab_order") : null;
            if (element == null) {
                return;
            }
            if (!element.isJsonArray()) {
                warn("attributes.tab_order", "expected a list of tab ids");
                return;
            }
            List<String> known = b.attrTabOrder;
            List<String> order = new ArrayList<>();
            for (JsonElement entry : element.getAsJsonArray()) {
                String id = entry.isJsonPrimitive() ? entry.getAsString() : String.valueOf(entry);
                if (!known.contains(id)) {
                    this.note("attributes.tab_order: unknown tab '" + id + "' ignored (known: " + String.join(", ", known) + ")");
                } else if (order.contains(id)) {
                    this.note("attributes.tab_order: tab '" + id + "' listed twice, the second entry is ignored");
                } else {
                    order.add(id);
                }
            }
            for (String id : known) {
                if (!order.contains(id)) {
                    this.note("attributes.tab_order: tab '" + id + "' missing, appended at the end");
                    order.add(id);
                }
            }
            b.attrTabOrder = List.copyOf(order);
        }

        private void readInt(@Nullable JsonObject section, String sectionName, String key, Consumer<Integer> setter, int min) {
            JsonElement element = section != null ? section.get(key) : null;
            if (element == null) {
                return;
            }
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber() && element.getAsInt() >= min) {
                setter.accept(element.getAsInt());
            } else {
                warn(sectionName + "." + key, "expected a whole number >= " + min);
            }
        }

        private void readFloat(@Nullable JsonObject section, String sectionName, String key, Consumer<Float> setter) {
            JsonElement element = section != null ? section.get(key) : null;
            if (element == null) {
                return;
            }
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
                setter.accept(element.getAsFloat());
            } else {
                warn(sectionName + "." + key, "expected a number");
            }
        }

        private void readInts(@Nullable JsonObject section, String sectionName, String key, int length, Consumer<int[]> setter) {
            JsonElement element = section != null ? section.get(key) : null;
            if (element == null) {
                return;
            }
            int[] values = ints(element, length);
            if (values != null) {
                setter.accept(values);
            } else {
                warn(sectionName + "." + key, length > 0 ? "expected " + length + " whole numbers" : "expected a list of whole numbers");
            }
        }

        private void readLocation(@Nullable JsonObject section, String sectionName, String key, Consumer<ResourceLocation> setter) {
            JsonElement element = section != null ? section.get(key) : null;
            if (element == null) {
                return;
            }
            ResourceLocation location = element.isJsonPrimitive() ? ResourceLocation.tryParse(element.getAsString()) : null;
            if (location != null) {
                setter.accept(location);
            } else {
                warn(sectionName + "." + key, "expected a resource location");
            }
        }

        /** The numbers of a JSON array, or null if it is not an array of exactly {@code length} (any if -1) numbers. */
        @Nullable
        private static int[] ints(JsonElement element, int length) {
            if (!element.isJsonArray()) {
                return null;
            }
            JsonArray array = element.getAsJsonArray();
            if ((length >= 0 && array.size() != length) || array.isEmpty()) {
                return null;
            }
            int[] values = new int[array.size()];
            for (int i = 0; i < values.length; i++) {
                JsonElement value = array.get(i);
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                    return null;
                }
                values[i] = value.getAsInt();
            }
            return values;
        }

        private void warn(String entry, String problem) {
            if (this.log) {
                String prefix = this.style ? "Style file {}: invalid entry 'layout.{}' ({}); keeping the value from layout.json"
                        : "{}: invalid entry '{}' ({}); using the built-in default";
                Gearscope.LOGGER.warn(prefix, this.source, entry, problem);
            }
        }

        private void note(String message) {
            if (this.log) {
                Gearscope.LOGGER.warn(this.style ? "Style file {}: layout.{}" : "{}: {}", this.source, message);
            }
        }
    }
}
