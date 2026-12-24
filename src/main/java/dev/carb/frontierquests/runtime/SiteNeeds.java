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

public final class SiteNeeds {
    private record Entry(String stageId, int stageIndex, Map<ResourceLocation, Integer> items) {}

    private static final Map<ResourceLocation, Entry> SITES = new HashMap<>();

    private SiteNeeds() {}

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

    public static boolean any() {
        return !SITES.isEmpty();
    }

    public static void clear() {
        SITES.clear();
    }
}
