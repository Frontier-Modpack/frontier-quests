package dev.carb.frontierquests;

import com.mojang.logging.LogUtils;
import dev.carb.frontierquests.api.QuestRegistries;
import dev.carb.frontierquests.command.QuestCommands;
import dev.carb.frontierquests.condition.BuiltinConditions;
import dev.carb.frontierquests.config.QuestsConfig;
import dev.carb.frontierquests.net.QuestNet;
import dev.carb.frontierquests.quest.GiverLoader;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.quest.WorldChecks;
import dev.carb.frontierquests.find.QuestFinds;
import dev.carb.frontierquests.registry.QuestEntities;
import dev.carb.frontierquests.registry.QuestItems;
import dev.carb.frontierquests.reward.BuiltinRewards;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.task.BuiltinTasks;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;

/**
 * Frontier Quests: a quest engine. Quests are defined by datapacks, offered by givers (usually NPCs of another mod)
 * and accepted and tracked by each player on their own. Other mods use the {@code api} packages.
 */
@Mod(FrontierQuests.MODID)
public class FrontierQuests {
    public static final String MODID = "frontier_quests";
    public static final Logger LOGGER = LogUtils.getLogger();

    public FrontierQuests(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, QuestsConfig.COMMON_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, QuestsConfig.CLIENT_SPEC);
        registerContent(modBus);
        registerListeners(modBus);
        LOGGER.info("Frontier Quests loaded");
    }

    /** Registries, built-in quest types, networking and the runtime hooks (common code, both sides). */
    private static void registerContent(IEventBus modBus) {
        QuestItems.register(modBus);
        dev.carb.frontierquests.registry.QuestComponents.register(modBus);
        QuestEntities.register(modBus);
        QuestFinds.register();
        QuestNet.register(modBus);
        BuiltinTasks.register();
        BuiltinRewards.register();
        BuiltinConditions.register();
        QuestRuntime.register();
    }

    /**
     * Lifecycle and game event listeners. Only common classes are touched here, so a dedicated server never
     * loads client code (the client side registers itself from its own {@code @EventBusSubscriber}s).
     */
    private static void registerListeners(IEventBus modBus) {
        // other mods have added their types in their constructors or common setup by now
        modBus.addListener(FMLLoadCompleteEvent.class, e -> QuestRegistries.freeze());
        NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, GiverLoader::onAddReloadListeners);   // before the quests, checked against them
        NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, QuestLoader::onAddReloadListeners);
        WorldChecks.register(NeoForge.EVENT_BUS);
        dev.carb.frontierquests.story.StoryLoader.register(NeoForge.EVENT_BUS);   // after the quests: the chapters read them
        dev.carb.frontierquests.trade.TradeLoader.register(NeoForge.EVENT_BUS);
        dev.carb.frontierquests.progress.StoryProgress.register(NeoForge.EVENT_BUS);   // chapters reached: login, /reload
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, e -> QuestCommands.register(e.getDispatcher()));
    }

    /** A resource location in this mod's namespace. */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
