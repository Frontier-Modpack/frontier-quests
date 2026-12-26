package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.api.quest.QuestStatus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;

/**
 * Extension point (client only): other mods add a clickable line to the page of a quest, in the journal and in any
 * window that shows a {@link QuestPagePane}. A provider is asked once each time a page is laid out (never per frame)
 * and returns nothing for the quests it does not know. It decides by status too: a link to something the player cannot
 * use yet should not be offered. The action runs on the client when the line is clicked; the screen that shows the
 * page is still {@code Minecraft.getInstance().screen} at that moment, so an action that opens another screen can
 * remember it and go back to it.
 */
public final class QuestPageLinks {
    /** One line under the description: the label shown and what a click does. */
    public record Link(Component label, Runnable action) {}

    @FunctionalInterface
    /** Supplies the extra links of a quest page. */
    public interface Provider {
        /** The links of a quest in this status; an empty list for most quests. */
        List<Link> links(String questId, QuestStatus status);
    }

    private static final List<Provider> PROVIDERS = new ArrayList<>();

    private QuestPageLinks() {}

    /** Call once at client setup. */
    public static void register(Provider provider) {
        PROVIDERS.add(provider);
    }

    /** Collects the links of every provider for one quest page. Used by the journal; not for other mods. */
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
