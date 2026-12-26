package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.story.Chapter;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * Posted on {@code NeoForge.EVENT_BUS} when a player reaches a new chapter of the story: every goal of the chapter before
 * is done or closed by a choice. One event per chapter reached, in order, after the quest
 * change that opened it (after the {@link QuestCompletedEvent} of the quest finished). Not posted for the chapter a
 * player starts in, nor by {@code /fq story set}.
 * <p>{@link #getChapter()} is null when the player went past the last chapter written in a {@code partial} story file:
 * {@link #getNumber()} is then the number the next chapter will have.
 */
public class ChapterOpenedEvent extends Event {
    private final MinecraftServer server;
    private final UUID owner;
    @Nullable
    private final ServerPlayer player;
    private final int number;
    @Nullable
    private final Chapter chapter;

    public ChapterOpenedEvent(MinecraftServer server, UUID owner, @Nullable ServerPlayer player, int number, @Nullable Chapter chapter) {
        this.server = server;
        this.owner = owner;
        this.player = player;
        this.number = number;
        this.chapter = chapter;
    }

    public MinecraftServer getServer() {
        return server;
    }

    /** The id of the player who reached the chapter (online or not: a choice of the town can close a goal for anybody). */
    public UUID getOwner() {
        return owner;
    }

    /** The player, when online. */
    @Nullable
    public ServerPlayer getPlayer() {
        return player;
    }

    /** The place of the chapter in the story, from 0 (the prologue). */
    public int getNumber() {
        return number;
    }

    /** The chapter reached, or null past the last chapter written. */
    @Nullable
    public Chapter getChapter() {
        return chapter;
    }

    /** Whether the player went past the last chapter of a story written in blocks. */
    public boolean isBeyondWritten() {
        return chapter == null;
    }
}
