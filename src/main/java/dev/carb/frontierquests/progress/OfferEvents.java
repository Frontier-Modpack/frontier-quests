package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.event.QuestOfferedEvent;
import dev.carb.frontierquests.api.quest.Quest;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.NeoForge;
import dev.carb.frontierquests.api.quest.QuestStatus;

/**
 * Posts {@link QuestOfferedEvent} for the quests that a change made OFFERED: the callers take a snapshot of the
 * offers before the change ({@link #offers}) and hand it back with the one after it.
 */
final class OfferEvents {
    /** A quest offered to a player. */
    record Offer(UUID owner, Quest quest) {}

    private OfferEvents() {}

    /** The candidates that are OFFERED to the player now, by quest id (held back by their giver or not). */
    static Map<String, Offer> offers(MinecraftServer server, QuestProgress prog, UUID player, Collection<Quest> candidates) {
        Map<String, Offer> out = new LinkedHashMap<>();
        for (Quest quest : candidates)
            if (QuestAvailability.status(server, prog, player, quest) == QuestStatus.OFFERED)
                out.put(quest.id(), new Offer(player, quest));
        return out;
    }

    /** Quests already known to be offered and shown by their giver, by quest id. */
    static Map<String, Offer> offers(List<Quest> shown, UUID player) {
        Map<String, Offer> out = new LinkedHashMap<>();
        for (Quest quest : shown)
            out.put(quest.id(), new Offer(player, quest));
        return out;
    }

    /**
     * Posts the offered event for each quest that just became OFFERED, unless its giver holds it back (it is posted
     * when the giver shows it: {@link QuestStates#accept}). Only the new ones are checked against the giver's list.
     */
    static void postNewlyOffered(MinecraftServer server, QuestProgress prog, Map<String, Offer> after,
                                 Map<String, Offer> before) {
        after.forEach((key, offer) -> {
            if (!before.containsKey(key) && GiverOffers.shownByGiver(server, prog, offer.owner(), null, offer.quest()))
                NeoForge.EVENT_BUS.post(new QuestOfferedEvent(offer.owner(), offer.quest()));
        });
    }

    /** Posts the offered event for each quest of {@code after} that was not in {@code before} (both already shown). */
    static void postNewlyOffered(Map<String, Offer> after, Map<String, Offer> before) {
        after.forEach((key, offer) -> {
            if (!before.containsKey(key))
                NeoForge.EVENT_BUS.post(new QuestOfferedEvent(offer.owner(), offer.quest()));
        });
    }
}
