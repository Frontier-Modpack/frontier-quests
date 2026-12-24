package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.Event;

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
    public ItemStack stack() { return stack; }
}
