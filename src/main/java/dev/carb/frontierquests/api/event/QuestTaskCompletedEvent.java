package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.quest.Quest;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.Nullable;

/** Posted once when an active task moves from below its target to its target. */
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

    /** Null when progress changes for an offline player. */
    public @Nullable ServerPlayer getPlayer() { return player; }
    public Quest getQuest() { return quest; }
    public UUID getOwner() { return owner; }
    /** Zero-based index in the quest's tasks. */
    public int getTask() { return task; }
}
