package dev.carb.frontierquests.api;

import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Server-side extension for actions on a player's active and completed journal pages. */
public final class JournalActions {
    public record Action(String id, Component label, boolean enabled, Component explanation) {}

    public interface Provider {
        List<Action> actions(ServerPlayer player, Quest quest);

        /** Recheck world conditions here too; the journal never grants permission to change the world. */
        void execute(ServerPlayer player, Quest quest, String actionId);
    }

    private static final Map<ResourceLocation, Provider> PROVIDERS = new LinkedHashMap<>();

    private JournalActions() {}

    /** Register once during setup, with a unique provider id. */
    public static void register(ResourceLocation id, Provider provider) {
        if (PROVIDERS.putIfAbsent(id, provider) != null)
            throw new IllegalArgumentException("Duplicate journal action provider " + id);
    }

    public static boolean canRead(ServerPlayer player, Quest quest) {
        QuestStatus status = QuestStates.status(player, quest);
        return status == QuestStatus.ACTIVE || status == QuestStatus.COMPLETED;
    }

    public static Map<ResourceLocation, List<Action>> actions(ServerPlayer player, Quest quest) {
        if (!canRead(player, quest))
            return Map.of();
        Map<ResourceLocation, List<Action>> actions = new LinkedHashMap<>();
        PROVIDERS.forEach((id, provider) -> actions.put(id, List.copyOf(provider.actions(player, quest))));
        return actions;
    }

    /** A forged, stale, disabled or foreign action never reaches its provider. */
    public static boolean execute(ServerPlayer player, Quest quest, ResourceLocation providerId, String actionId) {
        Provider provider = PROVIDERS.get(providerId);
        if (provider == null || !canRead(player, quest))
            return false;
        boolean allowed = provider.actions(player, quest).stream()
                .anyMatch(action -> action.id().equals(actionId) && action.enabled());
        if (!allowed)
            return false;
        provider.execute(player, quest, actionId);
        return true;
    }
}
