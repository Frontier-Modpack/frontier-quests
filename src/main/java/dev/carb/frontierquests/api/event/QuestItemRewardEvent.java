package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;

/**
 * Fired once for every item stack a quest hands to a player as a reward (completion rewards, the items of a loot table
 * reward and {@code on_accept} rewards), just before it goes into the inventory. A reward held back for a full purse
 * fires when it is finally given, never twice. A mod can count earnings from it.
 */
public final class QuestItemRewardEvent extends Event {
    private final ServerPlayer player;
    private final Quest quest;
    private final ItemStack stack;

    public QuestItemRewardEvent(ServerPlayer player, Quest quest, ItemStack stack) {
        this.player = player;
        this.quest = quest;
        this.stack = stack.copy();
    }

    public ServerPlayer player() { return player; }
    public Quest quest() { return quest; }
    /** A copy: changing it changes nothing. */
    public ItemStack stack() { return stack; }
}
