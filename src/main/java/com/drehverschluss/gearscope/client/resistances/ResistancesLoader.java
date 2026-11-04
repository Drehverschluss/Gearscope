package com.drehverschluss.gearscope.client.resistances;

import com.drehverschluss.gearscope.Gearscope;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads assets/gearscope/gearscope/resistances.json (the topmost resource pack wins). A missing top-level entry
 * ("accessory_slots", "rows", "attribute_sources") keeps the built-in default; invalid rows or sources are
 * reported in the log and skipped. The format is described in docs/resistances.md.
 */
public final class ResistancesLoader extends SimplePreparableReloadListener<ResistanceDefinitions> {
    public static final ResourceLocation LOCATION = Gearscope.id("gearscope/resistances.json");

    private static volatile ResistanceDefinitions definitions = ResistanceDefinitions.DEFAULT;

    public static ResistanceDefinitions definitions() {
        return definitions;
    }

    @Override
    protected ResistanceDefinitions prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        Optional<Resource> resource = resourceManager.getResource(LOCATION);
        if (resource.isEmpty()) {
            Gearscope.LOGGER.warn("{} not found; using the built-in resistance rows", LOCATION);
            return ResistanceDefinitions.DEFAULT;
        }
        try (Reader reader = resource.get().openAsReader()) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                Gearscope.LOGGER.warn("{} is not a JSON object; using the built-in resistance rows", LOCATION);
                return ResistanceDefinitions.DEFAULT;
            }
            return parse(root.getAsJsonObject());
        } catch (Exception e) {
            Gearscope.LOGGER.warn("Failed to read {}; using the built-in resistance rows", LOCATION, e);
            return ResistanceDefinitions.DEFAULT;
        }
    }

    @Override
    protected void apply(ResistanceDefinitions loaded, ResourceManager resourceManager, ProfilerFiller profiler) {
        definitions = loaded;
    }

    private static ResistanceDefinitions parse(JsonObject root) {
        ResistanceDefinitions defaults = ResistanceDefinitions.DEFAULT;
        ResistanceDefinitions.AccessorySlots accessorySlots = defaults.accessorySlots();
        if (root.has("accessory_slots")) {
            JsonElement element = root.get("accessory_slots");
            ResistanceDefinitions.AccessorySlots value = element.isJsonPrimitive()
                    ? ResistanceDefinitions.AccessorySlots.byName(element.getAsString()) : null;
            if (value != null) {
                accessorySlots = value;
            } else {
                warn("accessory_slots", "expected \"info\", \"count\" or \"ignore\"");
            }
        }

        List<ResistanceDefinitions.RowDefinition> rows = defaults.rows();
        if (root.has("rows")) {
            JsonArray array = root.get("rows").isJsonArray() ? root.getAsJsonArray("rows") : null;
            if (array == null) {
                warn("rows", "expected a list");
            } else {
                rows = parseRows(array);
            }
        }

        List<ResistanceDefinitions.AttributeSource> sources = defaults.attributeSources();
        if (root.has("attribute_sources")) {
            JsonArray array = root.get("attribute_sources").isJsonArray() ? root.getAsJsonArray("attribute_sources") : null;
            if (array == null) {
                warn("attribute_sources", "expected a list");
            } else {
                sources = parseSources(array);
            }
        }
        return new ResistanceDefinitions(accessorySlots, rows, sources);
    }

    private static List<ResistanceDefinitions.RowDefinition> parseRows(JsonArray array) {
        List<ResistanceDefinitions.RowDefinition> rows = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < array.size(); i++) {
            String entry = "rows[" + i + "]";
            if (!array.get(i).isJsonObject()) {
                warn(entry, "expected an object");
                continue;
            }
            JsonObject row = array.get(i).getAsJsonObject();
            String id = string(row, "id");
            boolean group = row.has("group") && row.get("group").isJsonPrimitive() && row.get("group").getAsBoolean();
            ResourceLocation damageType = group ? null : location(row, "damage_type");
            if (id == null || id.isEmpty() || (!group && damageType == null)) {
                warn(entry, group ? "needs an \"id\"" : "needs \"id\" and a valid \"damage_type\" (or \"group\": true)");
                continue;
            }
            if (group && row.has("damage_type")) {
                warn(entry, "a group has no \"damage_type\"; ignored");
            }
            if (!ids.add(id)) {
                warn(entry, "duplicate id '" + id + "'");
                continue;
            }
            int order = row.has("order") && row.get("order").isJsonPrimitive() && row.getAsJsonPrimitive("order").isNumber()
                    ? row.get("order").getAsInt() : (i + 1) * 10;
            String parent = string(row, "parent");
            if (group && parent != null) {
                warn(entry, "groups cannot have a \"parent\"; ignored");
                parent = null;
            }
            String name = string(row, "name");
            String description = string(row, "description");
            ResistanceDefinitions.Icon icon = parseIcon(row, entry);
            ResourceLocation childrenFromTag = null;
            List<ResourceLocation> exclude = List.of();
            if (row.has("children_from_tag") || row.has("exclude")) {
                if (!group) {
                    warn(entry, "\"children_from_tag\" and \"exclude\" only work on groups; ignored");
                } else {
                    if (row.has("children_from_tag")) {
                        childrenFromTag = location(row, "children_from_tag");
                        if (childrenFromTag == null) {
                            warn(entry, "invalid \"children_from_tag\"");
                        }
                    }
                    exclude = locations(row, "exclude", entry);
                }
            }
            rows.add(new ResistanceDefinitions.RowDefinition(id, damageType, order, parent,
                    name != null ? name : ResistanceDefinitions.defaultNameKey(id),
                    description != null ? description : ResistanceDefinitions.defaultNameKey(id) + ".desc", group, icon, childrenFromTag,
                    exclude, null));
        }
        rows.sort(Comparator.comparingInt(ResistanceDefinitions.RowDefinition::order));
        return List.copyOf(rows);
    }

    /** "icon": { "attribute": id, "texture": path, "item": id }, every key optional. */
    @Nullable
    private static ResistanceDefinitions.Icon parseIcon(JsonObject row, String entry) {
        if (!row.has("icon")) {
            return null;
        }
        if (!row.get("icon").isJsonObject()) {
            warn(entry + ".icon", "expected an object with \"attribute\", \"texture\" and/or \"item\"");
            return null;
        }
        JsonObject icon = row.getAsJsonObject("icon");
        ResourceLocation[] values = new ResourceLocation[3];
        String[] keys = {"attribute", "texture", "item"};
        for (int k = 0; k < keys.length; k++) {
            if (icon.has(keys[k])) {
                values[k] = location(icon, keys[k]);
                if (values[k] == null) {
                    warn(entry + ".icon." + keys[k], "invalid id");
                }
            }
        }
        return values[0] == null && values[1] == null && values[2] == null ? null : new ResistanceDefinitions.Icon(values[0], values[1], values[2]);
    }

    private static List<ResourceLocation> locations(JsonObject object, String key, String entry) {
        JsonElement element = object.get(key);
        if (element == null) {
            return List.of();
        }
        if (!element.isJsonArray()) {
            warn(entry + "." + key, "expected a list of ids");
            return List.of();
        }
        List<ResourceLocation> result = new ArrayList<>();
        for (JsonElement value : element.getAsJsonArray()) {
            ResourceLocation id = value.isJsonPrimitive() ? ResourceLocation.tryParse(value.getAsString()) : null;
            if (id != null) {
                result.add(id);
            } else {
                warn(entry + "." + key, "invalid id " + value);
            }
        }
        return List.copyOf(result);
    }

    private static List<ResistanceDefinitions.AttributeSource> parseSources(JsonArray array) {
        List<ResistanceDefinitions.AttributeSource> sources = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            String entry = "attribute_sources[" + i + "]";
            if (!array.get(i).isJsonObject()) {
                warn(entry, "expected an object");
                continue;
            }
            JsonObject source = array.get(i).getAsJsonObject();
            ResourceLocation attribute = location(source, "attribute");
            String typeName = string(source, "type");
            if (attribute == null || typeName == null) {
                warn(entry, "needs a valid \"attribute\" and a \"type\"");
                continue;
            }
            ResistanceDefinitions.SourceType type = ResistanceDefinitions.SourceType.byId(typeName);
            if (type == null) {
                warn(entry, "unknown type '" + typeName + "' (known: spell_power_resistance, multiplier, spell_engine_damage_taken)");
                continue;
            }
            ResourceLocation damageTag = null;
            if (source.has("damage_tag")) {
                damageTag = location(source, "damage_tag");
                if (damageTag == null) {
                    warn(entry, "invalid \"damage_tag\"");
                    continue;
                }
            }
            sources.add(new ResistanceDefinitions.AttributeSource(attribute, type, damageTag));
        }
        return List.copyOf(sources);
    }

    @Nullable
    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    @Nullable
    private static ResourceLocation location(JsonObject object, String key) {
        String value = string(object, key);
        return value != null ? ResourceLocation.tryParse(value.startsWith("#") ? value.substring(1) : value) : null;
    }

    private static void warn(String entry, String problem) {
        Gearscope.LOGGER.warn("{}: invalid entry '{}' ({})", LOCATION, entry, problem);
    }
}
