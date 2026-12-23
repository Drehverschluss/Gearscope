package com.drehverschluss.gearscope;

import com.drehverschluss.gearscope.client.ActiveLayout;
import com.drehverschluss.gearscope.client.GearscopeClientConfig;
import com.drehverschluss.gearscope.client.GearscopeKeyMappings;
import com.drehverschluss.gearscope.client.GearscopeModButtons;
import com.drehverschluss.gearscope.client.style.GearscopeConfigScreen;
import com.drehverschluss.gearscope.client.style.StyleButton;
import com.drehverschluss.gearscope.client.style.StylesLoader;
import com.drehverschluss.gearscope.client.GearscopeReturn;
import com.drehverschluss.gearscope.client.GearscopeScreen;
import com.drehverschluss.gearscope.client.GearscopeSlotPlacer;
import com.drehverschluss.gearscope.client.GuiScaleOverride;
import com.drehverschluss.gearscope.client.LayoutLoader;
import com.drehverschluss.gearscope.client.SlotPlacesLoader;
import com.drehverschluss.gearscope.client.attributes.AttributeGroupsLoader;
import com.drehverschluss.gearscope.client.resistances.Resistances;
import com.drehverschluss.gearscope.client.resistances.ResistancesLoader;
import com.drehverschluss.gearscope.compat.accessories.AccessoriesCompat;
import com.drehverschluss.gearscope.compat.accessorify.AccessorifyCompat;
import com.drehverschluss.gearscope.compat.apotheosis.ApotheosisCompat;
import com.drehverschluss.gearscope.compat.apothic.ApothicCompat;
import com.drehverschluss.gearscope.compat.betterparty.BetterPartyCompat;
import com.drehverschluss.gearscope.compat.numismatic.NumismaticClientCompat;
import com.drehverschluss.gearscope.compat.numismatic.NumismaticCompat;
import com.drehverschluss.gearscope.compat.polymorph.PolymorphCompat;
import com.drehverschluss.gearscope.compat.quark.QuarkClientCompat;
import com.drehverschluss.gearscope.compat.quark.QuarkCompat;
import com.drehverschluss.gearscope.compat.sophisticatedbackpacks.SophisticatedBackpacksCompat;
import com.drehverschluss.gearscope.core.GearscopeLayout;
import com.drehverschluss.gearscope.core.GearscopeServices;
import com.drehverschluss.gearscope.menu.GearscopeMenuTypes;
import com.drehverschluss.gearscope.network.GearscopeNetworking;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

@Mod(value = Gearscope.MODID, dist = Dist.CLIENT)
public class GearscopeClient {
    public GearscopeClient(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, GearscopeClientConfig.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, GearscopeConfigScreen::create);
        GearscopeServices.setSlotPlacer(new GearscopeSlotPlacer());
        // Positions: defaults, then layout.json, then the "layout" of the active style.
        GearscopeLayout.setSource(ActiveLayout::current);
        // First in the mod button row, before the buttons of other mods.
        GearscopeModButtons.register(new StyleButton());

        // Apothic Attributes is optional; its classes are only touched when it is installed.
        if (ModList.get().isLoaded(ApothicCompat.MOD_ID)) {
            ApothicCompat.initClient();
        }
        // Same for the other optional client integrations (JEI finds its plugin through @JeiPlugin itself).
        if (ModList.get().isLoaded(PolymorphCompat.MOD_ID)) {
            PolymorphCompat.initClient(modEventBus);
        }
        if (ModList.get().isLoaded(SophisticatedBackpacksCompat.MOD_ID)) {
            SophisticatedBackpacksCompat.initClient();
        }
        if (ModList.get().isLoaded(BetterPartyCompat.MOD_ID)) {
            BetterPartyCompat.initClient();
        }
        if (ModList.get().isLoaded(QuarkCompat.MOD_ID)) {
            QuarkClientCompat.initClient();
        }
        if (ModList.get().isLoaded(AccessorifyCompat.MOD_ID) && ModList.get().isLoaded(AccessoriesCompat.MOD_ID)) {
            AccessorifyCompat.initClient();
        }
        if (ModList.get().isLoaded(NumismaticCompat.MOD_ID)) {
            NumismaticClientCompat.initClient(modEventBus);
        }
        if (ModList.get().isLoaded(ApotheosisCompat.MOD_ID)) {
            ApotheosisCompat.initClient();
        }

        modEventBus.addListener(GearscopeKeyMappings::register);
        modEventBus.addListener(GearscopeClient::onRegisterMenuScreens);
        modEventBus.addListener(GearscopeClient::onRegisterReloadListeners);
        NeoForge.EVENT_BUS.addListener(GearscopeKeyMappings::handleClientTick);
        NeoForge.EVENT_BUS.addListener(GuiScaleOverride::onClientTick);
        NeoForge.EVENT_BUS.addListener(GuiScaleOverride::onLoggingOut);
        // Before the screen and other mods (Mouse Tweaks remembers drag starts on mouse down): a click on an
        // accessory slot's render toggle must never reach the slot.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, GearscopeClient::onMousePressed);
        // Before every other mod: over the open purse window the mouse belongs to the window alone.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, GearscopeClient::onPurseMousePressed);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, GearscopeClient::onPurseMouseReleased);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, GearscopeClient::onPurseMouseDragged);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, GearscopeClient::onPurseMouseScrolled);
        // Low priority: other listeners such as JEI's search field (which cancels the event) come first.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, GearscopeKeyMappings::onScreenKeyPressed);
        NeoForge.EVENT_BUS.addListener(GearscopeReturn::onScreenOpening);
        NeoForge.EVENT_BUS.addListener(GearscopeReturn::onClientTick);
        NeoForge.EVENT_BUS.addListener(GearscopeReturn::onLoggingOut);
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> Resistances.invalidate());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> Resistances.reset());
        GearscopeNetworking.setDamageReductionReceiver(Resistances::receive);
    }

    private static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getScreen() instanceof GearscopeScreen screen
                && screen.clickRenderToggle(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    private static void onPurseMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getScreen() instanceof GearscopeScreen screen
                && screen.pressPurseWindow(event.getMouseX(), event.getMouseY(), event.getButton())) {
            event.setCanceled(true);
        }
    }

    private static void onPurseMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (event.getScreen() instanceof GearscopeScreen screen && screen.releasePurseWindow(event.getButton())) {
            event.setCanceled(true);
        }
    }

    private static void onPurseMouseDragged(ScreenEvent.MouseDragged.Pre event) {
        if (event.getScreen() instanceof GearscopeScreen screen && screen.isPurseWindowDrag(event.getMouseButton())) {
            event.setCanceled(true);
        }
    }

    private static void onPurseMouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
        if (event.getScreen() instanceof GearscopeScreen screen && screen.blocksScroll(event.getMouseX(), event.getMouseY())) {
            event.setCanceled(true);
        }
    }

    private static void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(GearscopeMenuTypes.CHARACTER.get(), GearscopeScreen::new);
    }

    private static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new LayoutLoader());
        event.registerReloadListener(new SlotPlacesLoader());
        event.registerReloadListener(new AttributeGroupsLoader());
        event.registerReloadListener(new ResistancesLoader());
        event.registerReloadListener(new StylesLoader());
    }
}