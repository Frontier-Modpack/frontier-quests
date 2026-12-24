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

public final class OfferedToasts {
    public record Batch(String giver, List<Quest> quests) {}

    private static final Map<UUID, Map<String, List<Quest>>> PENDING = new LinkedHashMap<>();

    private OfferedToasts() {}

    public static void onOffered(MinecraftServer server, UUID owner, Quest quest) {
        ServerPlayer player = server.getPlayerList().getPlayer(owner);
        if (player != null && Net.canReceive(player))
            add(player.getUUID(), quest);
    }

    public static void add(UUID player, Quest quest) {
        List<Quest> list = PENDING.computeIfAbsent(player, k -> new LinkedHashMap<>()).computeIfAbsent(Givers.offeredBy(quest).orElse(""), k -> new ArrayList<>());
        if (list.stream().noneMatch(q -> q.id().equals(quest.id())))
            list.add(quest);
    }

    public static void drain(BiConsumer<UUID, Batch> out) {
        if (PENDING.isEmpty())
            return;
        List<Map.Entry<UUID, Map<String, List<Quest>>>> all = List.copyOf(PENDING.entrySet());
        PENDING.clear();
        for (var player : all)
            player.getValue().forEach((giver, quests) -> out.accept(player.getKey(), new Batch(giver, List.copyOf(quests))));
    }

    public static void clear() {
        PENDING.clear();
    }

    public static void tick(MinecraftServer server) {
        drain((id, batch) -> {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null)
                Net.send(player, packet(batch, choice -> openFor(player, choice)));
        });
    }

    public static JournalPackets.OfferedToast packet(Batch batch) {
        return packet(batch, choice -> false);
    }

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
