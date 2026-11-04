package com.drehverschluss.gearscope.client.resistances;

import com.drehverschluss.gearscope.Gearscope;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.neoforged.fml.ModList;

/**
 * Spell Power's resistance (net.spell_power.api.SpellResistance), reached through reflection so Gearscope has no
 * compile dependency on it. Only used when Spell Power is loaded; any failure disables it (logged once).
 * <p>
 * The factor comes from SpellResistance.resist(entity, 1, source) itself, so the curve, multiplier and cap of the
 * client's config/spell_power/attributes.json apply (the server's config may differ). It covers every entry of
 * SpellResistance.Attributes.all, also ones other mods add.
 */
final class SpellPowerBridge {
    static final String MOD_ID = "spell_power";

    /** A Spell Power resistance attribute and the damage types it covers. */
    record Entry(Holder<Attribute> attribute, TagKey<DamageType> damageTypes) {
    }

    private static boolean initialized;
    private static boolean failed;
    @Nullable
    private static Method resist;
    @Nullable
    private static List<?> entries;
    @Nullable
    private static Field attributeField;
    @Nullable
    private static Field damageTypesField;

    private SpellPowerBridge() {
    }

    private static boolean init() {
        if (!initialized) {
            initialized = true;
            if (!ModList.get().isLoaded(MOD_ID)) {
                failed = true;
                return false;
            }
            try {
                Class<?> resistance = Class.forName("net.spell_power.api.SpellResistance");
                resist = resistance.getMethod("resist", LivingEntity.class, double.class, DamageSource.class);
                Class<?> attributes = Class.forName("net.spell_power.api.SpellResistance$Attributes");
                entries = (List<?>) attributes.getField("all").get(null);
                Class<?> entry = Class.forName("net.spell_power.api.SpellResistance$Attributes$Entry");
                attributeField = entry.getField("attributeEntry");
                damageTypesField = entry.getField("damageTypes");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                fail(e);
            }
        }
        return !failed;
    }

    private static void fail(Throwable error) {
        failed = true;
        Gearscope.LOGGER.error("Gearscope: Spell Power's resistance API is not usable, it is not shown as a resistance source", error);
    }

    /** Spell Power's resistance attributes (registered ones only); empty without Spell Power. */
    @SuppressWarnings("unchecked")
    static List<Entry> entries() {
        if (!init()) {
            return List.of();
        }
        List<Entry> result = new ArrayList<>();
        try {
            for (Object entry : entries) {
                Holder<Attribute> attribute = (Holder<Attribute>) attributeField.get(entry);
                TagKey<DamageType> tag = (TagKey<DamageType>) damageTypesField.get(entry);
                if (attribute != null && tag != null) {
                    result.add(new Entry(attribute, tag));
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
            return List.of();
        }
        return result;
    }

    /** Damage factor Spell Power applies to {@code source} for {@code entity}, 1 if none (or without Spell Power). */
    static double factor(LivingEntity entity, DamageSource source) {
        if (!init()) {
            return 1.0;
        }
        try {
            return (double) resist.invoke(null, entity, 1.0, source);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fail(e);
            return 1.0;
        }
    }
}
