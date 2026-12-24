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

final class OfferEvents {
    record Offer(UUID owner, Quest quest) {}

    private OfferEvents() {}

    static Map<String, Offer> offers(MinecraftServer server, QuestProgress prog, UUID player, Collection<Quest> candidates) {
        Map<String, Offer> out = new LinkedHashMap<>();
        for (Quest quest : candidates)
            if (QuestAvailability.status(server, prog, player, quest) == QuestStatus.OFFERED)
                out.put(quest.id(), new Offer(player, quest));
        return out;
    }

    static Map<String, Offer> offers(List<Quest> shown, UUID player) {
        Map<String, Offer> out = new LinkedHashMap<>();
        for (Quest quest : shown)
            out.put(quest.id(), new Offer(player, quest));
        return out;
    }

    static void postNewlyOffered(MinecraftServer server, QuestProgress prog, Map<String, Offer> after,
                                 Map<String, Offer> before) {
        after.forEach((key, offer) -> {
            if (!before.containsKey(key) && GiverOffers.shownByGiver(server, prog, offer.owner(), null, offer.quest()))
                NeoForge.EVENT_BUS.post(new QuestOfferedEvent(offer.owner(), offer.quest()));
        });
    }

    static void postNewlyOffered(Map<String, Offer> after, Map<String, Offer> before) {
        after.forEach((key, offer) -> {
            if (!before.containsKey(key))
                NeoForge.EVENT_BUS.post(new QuestOfferedEvent(offer.owner(), offer.quest()));
        });
    }
}
