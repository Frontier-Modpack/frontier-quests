package dev.carb.frontierquests.client;

import dev.carb.frontierquests.FrontierQuests;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Registers the client side of the quest screens: keys, the HUD layer, the chapter card, and clearing the journal on leaving. */
public final class ClientEvents {
    private ClientEvents() {}

    @EventBusSubscriber(modid = FrontierQuests.MODID, value = Dist.CLIENT)
    public static final class Mod {
        private Mod() {}

        @SubscribeEvent
        static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(dev.carb.frontierquests.registry.QuestEntities.QUEST_DROP.get(), QuestDropRenderer::new);
        }

        @SubscribeEvent
        static void registerKeys(RegisterKeyMappingsEvent event) {
            event.register(QuestsClient.OPEN_JOURNAL);
            event.register(QuestsClient.TOGGLE_HUD);
        }

        @SubscribeEvent
        static void registerLayers(RegisterGuiLayersEvent event) {
            event.registerAboveAll(FrontierQuests.id("tracker"), QuestHud::render);
            event.registerAboveAll(FrontierQuests.id("chapter_card"), ChapterCard::render);
        }

        /** The pin option changed in the config screen: tell the server, if we are on one. */
        @SubscribeEvent
        static void configReloaded(net.neoforged.fml.event.config.ModConfigEvent.Reloading event) {
            if (event.getConfig().getSpec() == dev.carb.frontierquests.config.QuestsConfig.CLIENT_SPEC)
                QuestsClient.sendPinPreference();
        }
    }

    @EventBusSubscriber(modid = FrontierQuests.MODID, value = Dist.CLIENT)
    public static final class Game {
        private static net.minecraft.locale.Language language;
        private Game() {}

        @SubscribeEvent
        static void tick(ClientTickEvent.Post event) {
            var current = net.minecraft.locale.Language.getInstance();
            if (language != current) {
                language = current;
                ClientJournal.languageChanged();
            }
            QuestsClient.handleKeys();
            ChapterCard.tick();
        }

        @SubscribeEvent
        static void tooltip(ItemTooltipEvent event) {
            QuestItemTooltips.addLines(event.getItemStack(), event.getToolTip());
        }

        @SubscribeEvent
        static void besideScreen(net.neoforged.neoforge.client.event.ContainerScreenEvent.Render.Background event) {
            QuestHud.renderBeside(event.getGuiGraphics(), event.getContainerScreen());
        }

        @SubscribeEvent
        static void chatClick(net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre event) {
            SharedQuestChat.click(event);
        }

        @SubscribeEvent
        static void loggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
            QuestsClient.sendPinPreference();
        }

        @SubscribeEvent
        static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientJournal.clear();
            JournalScreen.forgetMemory();
            SharedQuestChat.clear();
            QuestHud.invalidate();
            ChapterCard.clear();
        }
    }
}
