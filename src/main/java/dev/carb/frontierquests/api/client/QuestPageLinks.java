package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.api.quest.QuestStatus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

public final class QuestPageLinks {
    public record Link(Component label, Runnable action) {}

    @FunctionalInterface
    public interface Provider {
        List<Link> links(String questId, QuestStatus status);
    }

    private static final List<Provider> PROVIDERS = new ArrayList<>();

    private QuestPageLinks() {}

    public static void register(Provider provider) {
        PROVIDERS.add(provider);
    }

    @org.jetbrains.annotations.ApiStatus.Internal
    public static List<Link> of(String questId, QuestStatus status) {
        if (PROVIDERS.isEmpty())
            return List.of();
        List<Link> links = new ArrayList<>();
        for (Provider provider : PROVIDERS)
            links.addAll(provider.links(questId, status));
        return links;
    }
}
