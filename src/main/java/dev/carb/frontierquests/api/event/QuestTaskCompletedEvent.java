package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.Nullable;

public final class QuestTaskCompletedEvent extends Event {
    private final @Nullable ServerPlayer player;
    private final Quest quest;
    private final UUID owner;
    private final int task;

    public QuestTaskCompletedEvent(@Nullable ServerPlayer player, Quest quest, UUID owner, int task) {
        this.player = player;
        this.quest = quest;
        this.owner = owner;
        this.task = task;
    }

    public @Nullable ServerPlayer getPlayer() { return player; }
    public Quest getQuest() { return quest; }
    public UUID getOwner() { return owner; }
    public int getTask() { return task; }
}
