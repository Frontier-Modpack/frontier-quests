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
 * <p>{@link #getChapter()} is null when the player went past the last chapter written:
 * {@link #getNumber()} is then the number the next chapter will have. When a later story file has that chapter, the event
 * is posted once more for the same number, with the chapter and {@link #isResumed()}: at the player's next login, or at a
 * {@code /reload} while he is online.
 */
public class ChapterOpenedEvent extends Event {
    private final MinecraftServer server;
    private final UUID owner;
    @Nullable
    private final ServerPlayer player;
    private final int number;
    @Nullable
    private final Chapter chapter;
    private final boolean resumed;

    public ChapterOpenedEvent(MinecraftServer server, UUID owner, @Nullable ServerPlayer player, int number, @Nullable Chapter chapter) {
        this(server, owner, player, number, chapter, false);
    }

    public ChapterOpenedEvent(MinecraftServer server, UUID owner, @Nullable ServerPlayer player, int number,
                              @Nullable Chapter chapter, boolean resumed) {
        this.server = server;
        this.owner = owner;
        this.player = player;
        this.number = number;
        this.chapter = chapter;
        this.resumed = resumed;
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

    /**
     * Whether the chapter before was closed long ago, when it was the last one written, and only the story has grown: what
     * belongs to the moment a chapter closes has already been posted then.
     */
    public boolean isResumed() {
        return resumed;
    }
}
