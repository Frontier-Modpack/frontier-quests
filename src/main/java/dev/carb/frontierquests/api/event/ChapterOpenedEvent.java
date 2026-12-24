package dev.carb.frontierquests.api.event;

import dev.carb.frontierquests.api.story.Chapter;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.Nullable;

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

    public UUID getOwner() {
        return owner;
    }

    @Nullable
    public ServerPlayer getPlayer() {
        return player;
    }

    public int getNumber() {
        return number;
    }

    @Nullable
    public Chapter getChapter() {
        return chapter;
    }

    public boolean isBeyondWritten() {
        return chapter == null;
    }
}
