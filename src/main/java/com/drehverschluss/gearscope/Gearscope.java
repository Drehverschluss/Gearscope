package com.drehverschluss.gearscope;

import com.drehverschluss.gearscope.compat.accessories.AccessoriesCompat;
import com.drehverschluss.gearscope.compat.inventorysorter.InventorySorterCompat;
import com.drehverschluss.gearscope.compat.numismatic.NumismaticCompat;
import com.drehverschluss.gearscope.compat.quark.QuarkCompat;
import com.drehverschluss.gearscope.menu.GearscopeMenuOpener;
import com.drehverschluss.gearscope.menu.GearscopeMenuTypes;
import com.drehverschluss.gearscope.network.DamageReductionResponder;
import com.drehverschluss.gearscope.network.GearscopeNetworking;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(Gearscope.MODID)
public class Gearscope {
    public static final String MODID = "gearscope";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Gearscope(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, GearscopeCommonConfig.SPEC);
        GearscopeMenuTypes.MENU_TYPES.register(modEventBus);
        modEventBus.addListener(GearscopeNetworking::registerPayloads);
        NeoForge.EVENT_BUS.addListener(GearscopeMenuOpener::onServerTick);
        NeoForge.EVENT_BUS.addListener(DamageReductionResponder::onServerTick);

        // Accessories is optional; its classes are only touched when it is installed.
        if (ModList.get().isLoaded(AccessoriesCompat.MOD_ID)) {
            AccessoriesCompat.init();
        }
        if (ModList.get().isLoaded(InventorySorterCompat.MOD_ID)) {
            InventorySorterCompat.init(modEventBus);
        }
        if (ModList.get().isLoaded(QuarkCompat.MOD_ID)) {
            QuarkCompat.init();
        }
        if (ModList.get().isLoaded(NumismaticCompat.MOD_ID)) {
            NumismaticCompat.init();
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
