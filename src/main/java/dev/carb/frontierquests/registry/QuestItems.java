package dev.carb.frontierquests.registry;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.item.QuestJournalItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The items of Frontier Quests. */
public final class QuestItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(FrontierQuests.MODID);

    public static final DeferredItem<QuestJournalItem> QUEST_JOURNAL = ITEMS.registerItem("quest_journal",
            QuestJournalItem::new, new Item.Properties().stacksTo(1));

    private QuestItems() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(BuildCreativeModeTabContentsEvent.class, e -> {
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES)
                e.accept(QUEST_JOURNAL.get());
        });
    }
}
