package dev.carb.frontierquests.net;

import dev.carb.frontierquests.api.GiverInfo;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.QuestChoice;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.quest.QuestText;
import dev.carb.frontierquests.api.text.Texts;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * The "New quest!" toast: when a quest becomes OFFERED ({@code QuestOfferedEvent}) its owner's online members are told
 * who has work for them. Offers are only <em>collected</em> when they happen and sent at the end of the tick, one toast
 * per player and giver: a burst (a quest that opens eight others) is one toast, "the farmer has 8 new quests".
 * Server thread only; a tick without offers costs an isEmpty.
 */
public final class OfferedToasts {
    /** The quests one giver offered a player in one tick. {@code giver} is "" for quests without one. */
    public record Batch(String giver, List<Quest> quests) {}

    private static final Map<UUID, Map<String, List<Quest>>> PENDING = new LinkedHashMap<>();

    /** By player, the quests another toast of this tick tells them about. */
    private static final Map<UUID, Set<String>> REPLACED = new HashMap<>();

    private OfferedToasts() {}

    /** A quest was offered to this player: queue it if they are online. */
    public static void onOffered(MinecraftServer server, UUID owner, Quest quest) {
        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        if (player != null && Net.canReceive(player))
            add(player.getUUID(), quest);
    }

    /** Queues one offer for a player. */
    public static void add(UUID player, Quest quest) {
        List<Quest> list = PENDING.computeIfAbsent(player, k -> new LinkedHashMap<>()).computeIfAbsent(Givers.offeredBy(quest).orElse(""), k -> new ArrayList<>());
        if (list.stream().noneMatch(q -> q.id().equals(quest.id())))
            list.add(quest);
    }

    /** This player is told of the quest by another toast: the "New quest" toast of this tick leaves it out. */
    public static void replace(UUID player, Quest quest) {
        REPLACED.computeIfAbsent(player, k -> new HashSet<>()).add(quest.id());
    }

    /** Hands every player's batches (one per giver, offers in the order they came) to {@code out} and forgets them. */
    public static void drain(BiConsumer<UUID, Batch> out) {
        if (PENDING.isEmpty()) {
            REPLACED.clear();
            return;
        }
        List<Map.Entry<UUID, Map<String, List<Quest>>>> all = List.copyOf(PENDING.entrySet());
        PENDING.clear();
        Map<UUID, Set<String>> replaced = Map.copyOf(REPLACED);
        REPLACED.clear();
        for (var player : all) {
            Set<String> told = replaced.getOrDefault(player.getKey(), Set.of());
            player.getValue().forEach((giver, quests) -> {
                List<Quest> left = quests.stream().filter(quest -> !told.contains(quest.id())).toList();
                if (!left.isEmpty())
                    out.accept(player.getKey(), new Batch(giver, left));
            });
        }
    }

    /** The server stopped: the offers not sent yet are dropped. */
    public static void clear() {
        PENDING.clear();
        REPLACED.clear();
    }

    /** End of tick: sends the toasts. */
    public static void tick(MinecraftServer server) {
        drain((id, batch) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
                Net.send(player, packet(batch, choice -> openFor(player, choice)));
        });
    }

    /** The toast for a batch: the giver's name, how many, and the first quest (its title and icon). */
    public static JournalPackets.OfferedToast packet(Batch batch) {
        return packet(batch, choice -> false);
    }

    /**
     * The same, where the answers of a choice that is {@code open} for the player (at least two of them offered) count
     * as one offer, under the choice's title and icon.
     */
    public static JournalPackets.OfferedToast packet(Batch batch, Predicate<QuestChoice> open) {
        Quest first = batch.quests().get(0);
        Component name = batch.giver().isEmpty() ? Component.empty()
                : Givers.get(batch.giver()).map(GiverInfo::displayName).orElseGet(() -> Component.literal(Texts.prettify(batch.giver())));
        Set<String> offers = new HashSet<>();
        for (Quest quest : batch.quests()) {
            QuestChoice choice = Quests.book().choiceOf(quest.id());
            offers.add(choice != null && open.test(choice) ? choice.id() : quest.id());
        }
        QuestChoice choice = Quests.book().choiceOf(first.id());
        if (choice != null && open.test(choice))
            return new JournalPackets.OfferedToast(batch.giver(), name, offers.size(),
                    choice.icon().or(first::icon).map(spec -> spec.toStack(1)).orElse(ItemStack.EMPTY),
                    QuestText.choiceBase(first.line(), choice.id()), choice.title());
        return new JournalPackets.OfferedToast(batch.giver(), name, offers.size(),
                first.icon().map(spec -> spec.toStack(1)).orElse(ItemStack.EMPTY),
                QuestText.base(first.line(), first.id()), first.title());
    }

    /** Whether at least two answers of the choice are offered to the player now: it is offered as one. */
    private static boolean openFor(ServerPlayer player, QuestChoice choice) {
        int offered = 0;
        for (String id : choice.quests()) {
            Quest quest = Quests.book().quest(id);
            if (quest != null && QuestStates.status(player, quest) == QuestStatus.OFFERED)
                offered++;
        }
        return offered >= 2;
    }
}
