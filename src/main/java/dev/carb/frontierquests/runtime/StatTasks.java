package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.task.StatTask;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.neoforged.neoforge.event.StatAwardEvent;

final class StatTasks {
    static final int PERIOD = 20;

    private static final Map<UUID, Map<Stat<?>, Long>> awarded = new HashMap<>();

    private StatTasks() {}

    static void onAward(StatAwardEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !RuntimeIndex.get(player.server).has(StatTask.TYPE))
            return;
        Stat<?> stat = event.getStat();
        long added = (long) event.getValue() - player.getStats().getValue(stat);
        if (added <= 0)
            return;
        for (ActiveTasks.Entry entry : EventTasks.open(player, StatTask.TYPE))
            if (countsAwards(entry.def(), stat)) {
                awarded.computeIfAbsent(player.getUUID(), id -> new IdentityHashMap<>()).merge(stat, added, Long::sum);
                return;
            }
    }

    private static boolean countsAwards(Object def, Stat<?> stat) {
        return def instanceof StatTask task && task.sinceStart() && task.counts(stat);
    }

    static void step(ServerPlayer player) {
        credit(player);
        ActiveTasks idx = RuntimeIndex.get(player.server);
        if (idx.has(StatTask.TYPE))
            Settling.settleEntries(player, idx.entries(StatTask.TYPE, player.getUUID()), new HashSet<>());
        QuestStarts.stateStarts(player, StatTask.TYPE, def -> def instanceof StatTask task && task.total(player) >= task.count());
    }

    static void credit(ServerPlayer player) {
        Map<Stat<?>, Long> mine = awarded.remove(player.getUUID());
        if (mine != null)
            mine.forEach((stat, amount) -> EventTasks.hit(player, StatTask.TYPE, def -> countsAwards(def, stat), amount));
    }

    static void clear() {
        awarded.clear();
    }
}
