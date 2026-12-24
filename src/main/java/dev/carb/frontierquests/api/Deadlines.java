package dev.carb.frontierquests.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToLongFunction;
import net.minecraft.server.level.ServerPlayer;

public final class Deadlines {
    private static final Map<String, ToLongFunction<ServerPlayer>> BY_QUEST = new ConcurrentHashMap<>();

    private Deadlines() {}

    static void register(String questId, ToLongFunction<ServerPlayer> lastDay) {
        BY_QUEST.put(questId, lastDay);
    }

    public static long lastDay(ServerPlayer player, String questId) {
        ToLongFunction<ServerPlayer> f = BY_QUEST.get(questId);
        return f == null ? -1 : f.applyAsLong(player);
    }
}
