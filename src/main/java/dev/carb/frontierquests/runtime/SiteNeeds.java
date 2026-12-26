package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.task.SiteTask;
import dev.carb.frontierquests.api.view.QuestNeed;
import dev.carb.frontierquests.net.JournalSync;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

/**
 * What each building site still asks to be brought for the stage waiting for its material: set by the
 * mod that keeps the sites when the list changes, read by the journal under the open {@code site} tasks of that site. A
 * change marks the journals of the players with such a task (online or as they come back): the journal goes out only
 * if what they see changed. Nothing is saved: the sites' mod sets it again when the server starts.
 */
public final class SiteNeeds {
    /** The stage being supplied (its id in the site's file and its number from 0) and its materials, in order. */
    private record Entry(String stageId, int stageIndex, Map<ResourceLocation, Integer> items) {}

    private static final Map<ResourceLocation, Entry> SITES = new HashMap<>();

    private SiteNeeds() {}

    /** See {@link dev.carb.frontierquests.api.FrontierQuestsApi#siteNeeds}. */
    public static void set(MinecraftServer server, ResourceLocation site, @Nullable String stageId, int stageIndex,
                           Map<ResourceLocation, Integer> items) {
        Map<ResourceLocation, Integer> copy = new LinkedHashMap<>();
        items.forEach((item, count) -> {
            if (count != null && count > 0)
                copy.put(item, count);
        });
        Entry next = copy.isEmpty() ? null : new Entry(stageId == null ? "" : stageId, stageIndex, copy);
        Entry was = next == null ? SITES.remove(site) : SITES.put(site, next);
        if (next == null ? was == null : next.equals(was))
            return;
        for (ActiveTasks.Entry entry : RuntimeIndex.get(server).all(SiteTask.TYPE))
            if (entry.quest().tasks().get(entry.task()).def() instanceof SiteTask task && task.id().equals(site))
                JournalSync.markOwner(server, entry.owner());
    }

    /** The materials this task still waits for: its site's, if the stage being supplied is the task's (any, without one). */
    public static void add(SiteTask task, int index, List<QuestNeed> out) {
        Entry entry = SITES.get(task.id());
        if (entry == null)
            return;
        if (task.stage().isPresent()) {
            String ref = task.stage().get();
            if (!ref.equals(entry.stageId()) && !ref.equals(String.valueOf(entry.stageIndex())))
                return;
        }
        entry.items().forEach((item, count) -> out.add(new QuestNeed(index, item, count)));
    }

    /** Whether any site asks for something now (the journal skips the look otherwise). */
    public static boolean any() {
        return !SITES.isEmpty();
    }

    /** The server stopped: the next world starts with nothing. */
    public static void clear() {
        SITES.clear();
    }
}
