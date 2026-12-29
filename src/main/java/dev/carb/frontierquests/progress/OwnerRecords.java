package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

/**
 * The records kept for an owner beside the status of their quests: rewards claimed or held back for lack of room,
 * found quests received, items unlocked. None of these moves a quest from one status to another.
 */
final class OwnerRecords {
    private OwnerRecords() {}

    static void markClaimed(MinecraftServer server, UUID owner, String questId) {
        QuestProgress prog = QuestProgress.get(server);
        QuestState state = prog.state(owner, questId);
        if (state != null && !state.claimed()) {
            state.setClaimed(true);
            prog.setDirty();
        }
    }

    static long heldRewards(MinecraftServer server, UUID owner, String questId) {
        QuestState state = QuestProgress.get(server).state(owner, questId);
        return state == null ? 0 : state.heldRewards();
    }

    static void setHeldRewards(MinecraftServer server, UUID owner, String questId, long held) {
        QuestProgress prog = QuestProgress.get(server);
        QuestState state = prog.state(owner, questId);
        if (state != null && state.heldRewards() != held) {
            state.setHeldRewards(held);
            prog.setDirty();
        }
    }

    /** The quests of the owner with rewards held back (known quests only), sorted by id. */
    static List<String> withHeldRewards(MinecraftServer server, UUID owner) {
        OwnerData data = QuestProgress.get(server).owner(owner);
        if (data == null)
            return List.of();
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, QuestState> e : data.quests.entrySet())
            if (e.getValue().heldRewards() != 0 && Quests.book().quest(e.getKey()) != null)
                out.add(e.getKey());
        out.sort(null);
        return out;
    }

    /** The quests of the owner completed but not yet paid (known quests only), sorted by id. */
    static List<String> unclaimed(MinecraftServer server, UUID owner) {
        OwnerData data = QuestProgress.get(server).owner(owner);
        if (data == null)
            return List.of();
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, QuestState> e : new TreeMap<>(data.quests).entrySet())
            if (e.getValue().isCompleted() && !e.getValue().claimed() && Quests.book().quest(e.getKey()) != null)
                out.add(e.getKey());
        return out;
    }

    /**
     * Whether the {@code on_accept} items of the quest the owner has just taken are still to be handed over in this
     * run, and marks them handed. False when the same run already had them: taken, dropped and taken again.
     */
    static boolean takeAcceptItems(MinecraftServer server, UUID owner, dev.carb.frontierquests.api.quest.Quest quest) {
        QuestProgress prog = QuestProgress.get(server);
        OwnerData data = prog.owner(owner);
        QuestState state = data == null ? null : data.quests.get(quest.id());
        if (state == null || !state.isActive())
            return true;
        OwnerData.Handed before = data.handed.get(quest.id());
        if (before != null && before.run() >= state.run())
            return false;
        if (!quest.onAccept().isEmpty()) {
            data.handed.put(quest.id(), new OwnerData.Handed(state.run(), 0));
            prog.setDirty();
        }
        return true;
    }

    static boolean hasReceived(MinecraftServer server, UUID owner, String questId) {
        OwnerData data = QuestProgress.get(server).owner(owner);
        return data != null && data.received.contains(questId);
    }

    static void rememberDue(MinecraftServer server, UUID owner, String questId) {
        QuestProgress prog = QuestProgress.get(server);
        if (prog.ownerOrCreate(owner).dueGuides.add(questId))
            prog.setDirty();
    }

    static void forgetDue(MinecraftServer server, UUID owner, String questId) {
        QuestProgress prog = QuestProgress.get(server);
        OwnerData data = prog.owner(owner);
        if (data != null && data.dueGuides.remove(questId))
            prog.setDirty();
    }

    static boolean unlock(MinecraftServer server, UUID owner, Collection<ResourceLocation> items) {
        QuestProgress prog = QuestProgress.get(server);
        boolean changed = prog.ownerOrCreate(owner).unlocked.addAll(items);
        if (changed)
            prog.setDirty();
        return changed;
    }

    static boolean isUnlocked(MinecraftServer server, UUID owner, ResourceLocation item) {
        OwnerData data = QuestProgress.get(server).owner(owner);
        return data != null && data.unlocked.contains(item);
    }

    // --- dishes made by the player's own hands ---

    static void addMade(MinecraftServer server, UUID owner, ResourceLocation item, long count) {
        if (count <= 0)
            return;
        QuestProgress prog = QuestProgress.get(server);
        prog.ownerOrCreate(owner).made.merge(item, count, Long::sum);
        prog.setDirty();
    }

    static long made(MinecraftServer server, UUID owner, ResourceLocation item) {
        OwnerData data = QuestProgress.get(server).owner(owner);
        return data == null ? 0 : data.made.getOrDefault(item, 0L);
    }

    /** The items the owner has made by hand, with how many are still to be handed over. */
    static Map<ResourceLocation, Long> madeItems(MinecraftServer server, UUID owner) {
        OwnerData data = QuestProgress.get(server).owner(owner);
        return data == null ? Map.of() : java.util.Collections.unmodifiableMap(data.made);
    }

    static void useMade(MinecraftServer server, UUID owner, ResourceLocation item, long count) {
        QuestProgress prog = QuestProgress.get(server);
        OwnerData data = prog.owner(owner);
        if (data == null || count <= 0)
            return;
        long left = data.made.getOrDefault(item, 0L) - count;
        if (left > 0)
            data.made.put(item, left);
        else data.made.remove(item);
        prog.setDirty();
    }
}
