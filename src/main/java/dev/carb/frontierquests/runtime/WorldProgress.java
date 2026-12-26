package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.task.RestoreTask;
import dev.carb.frontierquests.api.task.SiteTask;
import dev.carb.frontierquests.view.QuestViews;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Progress pushed from the world rather than from a player's action: counters (global and per player), restoration
 * groups and building sites. Moves the matching active tasks of every owner, online or not.
 */
final class WorldProgress {
    private WorldProgress() {}

    /** See {@link QuestRuntime#setCounter}. */
    static void setCounter(MinecraftServer server, ResourceLocation id, long value) {
        if (!QuestProgress.get(server).setCounter(id, value))
            return;
        if (Quests.book().variantsRead(id))   // a description variant may have changed for everybody
            JournalSync.markAll(server);
        moveCounterTasks(server, id, CounterTask.Scope.GLOBAL, null, null, value);
    }

    /** See {@link QuestRuntime#setPlayerCounter}. */
    static void setPlayerCounter(MinecraftServer server, UUID player, ResourceLocation id, long value,
                                 @Nullable ServerPlayer actor) {
        if (!QuestProgress.get(server).setPlayerCounter(player, id, value))
            return;
        if (Quests.book().variantsRead(id))   // a description variant of this player may have changed
            JournalSync.markOwner(server, player);
        moveCounterTasks(server, id, CounterTask.Scope.PLAYER, player, actor, value);
    }

    private static void moveCounterTasks(MinecraftServer server, ResourceLocation id, CounterTask.Scope scope,
                                         @Nullable UUID player, @Nullable ServerPlayer actor, long value) {
        for (ActiveTasks.Entry entry : RuntimeIndex.get(server).counterEntries(id)) {
            if (!(entry.def() instanceof CounterTask counter) || counter.scope() != scope)
                continue;
            if (player != null && !entry.owner().equals(player))
                continue;
            if (QuestStates.setProgress(server, entry.owner(), entry.quest(), entry.task(), value))
                Settling.settleOwner(server, entry, actor);
        }
    }

    /** See {@link QuestRuntime#restoreChanged}. */
    static void restoreChanged(MinecraftServer server, String group, boolean resized) {
        if (resized)
            pagesResized(server);
        for (ActiveTasks.Entry entry : RuntimeIndex.get(server).all(RestoreTask.TYPE))
            if (entry.def() instanceof RestoreTask restore && restore.group().equals(group)
                    && QuestStates.setProgress(server, entry.owner(), entry.quest(), entry.task(), restore.mended()))
                Settling.settleOwner(server, entry, null);
    }

    /** See {@link QuestRuntime#restoreGroups}. */
    static Set<String> restoreGroups(ServerPlayer player) {
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (!idx.has(RestoreTask.TYPE))
            return Set.of();
        Set<String> groups = new HashSet<>();
        for (ActiveTasks.Entry entry : idx.entries(RestoreTask.TYPE, player.getUUID()))
            if (entry.def() instanceof RestoreTask restore
                    && !QuestStates.isTaskDone(player.server, entry.owner(), entry.quest(), entry.task())
                    && QuestStates.taskOpen(player.server, entry.owner(), entry.quest(), entry.task()))
                groups.add(restore.group());
        return groups;
    }

    /** See {@link QuestRuntime#siteChanged}. */
    static void siteChanged(MinecraftServer server, ResourceLocation site, boolean resized) {
        if (resized)
            pagesResized(server);
        for (ActiveTasks.Entry entry : RuntimeIndex.get(server).all(SiteTask.TYPE))
            if (entry.def() instanceof SiteTask task && task.id().equals(site)
                    && QuestStates.setProgress(server, entry.owner(), entry.quest(), entry.task(), task.done()))
                Settling.settleOwner(server, entry, null);
    }

    /** See {@link QuestRuntime#siteGroups}. */
    static Set<ResourceLocation> siteGroups(ServerPlayer player) {
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (!idx.has(SiteTask.TYPE))
            return Set.of();
        Set<ResourceLocation> sites = new HashSet<>();
        for (ActiveTasks.Entry entry : idx.entries(SiteTask.TYPE, player.getUUID()))
            if (entry.def() instanceof SiteTask task)
                sites.add(task.id());
        return sites;
    }

    /** A target shown on the pages changed: the cached pages are rebuilt and every journal is looked at again. */
    private static void pagesResized(MinecraftServer server) {
        QuestViews.invalidate();
        JournalSync.markAll(server);
    }
}
