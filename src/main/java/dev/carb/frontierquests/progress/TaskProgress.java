package dev.carb.frontierquests.progress;

import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.api.event.QuestTaskCompletedEvent;
import dev.carb.frontierquests.api.quest.Gives;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.api.quest.Task;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.reward.Rewards;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;

final class TaskProgress {
    private TaskProgress() {}

    static long progress(MinecraftServer server, UUID owner, Quest quest, int task) {
        QuestState state = QuestProgress.get(server).state(owner, quest.id());
        if (PooledDelivery.is(quest, task)) {
            PoolState pool = QuestProgress.get(server).pools().get(quest.id());
            if (pool != null && (state == null || state.poolEdition() == pool.edition))
                return pool.totals.getOrDefault(task, 0L);
        }
        return state == null ? 0 : state.progress(task);
    }

    static boolean setProgress(MinecraftServer server, UUID owner, Quest quest, int task, long value) {
        if (task < 0 || task >= quest.tasks().size())
            return false;
        if (quest.tasks().get(task).pooled()) return false;
        QuestProgress prog = QuestProgress.get(server);
        QuestState state = prog.state(owner, quest.id());
        if (state == null || !state.isActive())
            return false;
        long clamped = Math.max(0, Math.min(value, quest.tasks().get(task).def().target()));
        if (clamped > state.progress(task) && !taskOpen(state, quest, task))
            return false;
        if (clamped == state.progress(task))
            return false;
        List<Quest> dependents = Quests.book().dependents(quest.id());
        Map<String, OfferEvents.Offer> before = OfferEvents.offers(server, prog, owner, dependents);
        long target = quest.tasks().get(task).def().target();
        boolean justDone = clamped >= target && state.progress(task) < target;
        state.setProgress(task, clamped);
        state.setMovedDay(StateHooks.clock().day(server));
        boolean firstTime = justDone && !state.giftGiven(task);
        Task done = quest.tasks().get(task);
        Optional<Gives> gives = firstTime ? done.gives() : Optional.empty();
        Optional<ResourceLocation> fires = firstTime ? done.fires() : Optional.empty();
        if (gives.isPresent() || fires.isPresent())
            state.setGiftGiven(task);
        prog.setDirty();
        StateHooks.changed(server, owner);
        OfferEvents.postNewlyOffered(server, prog, OfferEvents.offers(server, prog, owner, dependents), before);
        ServerPlayer receiver = gives.isPresent() || fires.isPresent() ? server.getPlayerList().getPlayer(owner) : null;
        if (receiver != null)
            handOver(receiver, quest, gives, fires);
        if (justDone)
            NeoForge.EVENT_BUS.post(new QuestTaskCompletedEvent(
                    server.getPlayerList().getPlayer(owner), quest, owner, task));
        return true;
    }

    private static void handOver(ServerPlayer receiver, Quest quest, Optional<Gives> gives, Optional<ResourceLocation> fires) {
        gives.ifPresent(g -> Rewards.giveTaskItem(receiver, quest, g));
        fires.ifPresent(id -> Rewards.fire(receiver, quest, id));
    }

    static void syncPool(MinecraftServer server, Quest quest, PoolState pool) {
        QuestProgress data = QuestProgress.get(server);
        List<Quest> dependents = Quests.book().dependents(quest.id());
        for (UUID owner : List.copyOf(data.ownerIds())) {
            QuestState state = data.state(owner, quest.id());
            if (state == null || !state.isActive() || state.poolEdition() != pool.edition) continue;
            Map<String, OfferEvents.Offer> before = OfferEvents.offers(server, data, owner, dependents);
            for (var entry : pool.targets.entrySet()) {
                int task = entry.getKey();
                if (!PooledDelivery.is(quest, task)) continue;
                long target = entry.getValue();
                long total = pool.totals.getOrDefault(task, 0L);
                boolean justDone = state.progress(task) < target && total >= target;
                if (state.progress(task) != total) state.setMovedDay(StateHooks.clock().day(server));
                state.setPooled(task, total, target);
                if (justDone) {
                    Task done = quest.tasks().get(task);
                    ServerPlayer receiver = server.getPlayerList().getPlayer(owner);
                    if ((done.gives().isPresent() || done.fires().isPresent()) && !state.giftGiven(task) && receiver != null) {
                        state.setGiftGiven(task);
                        handOver(receiver, quest, done.gives(), done.fires());
                    }
                    NeoForge.EVENT_BUS.post(new QuestTaskCompletedEvent(server.getPlayerList().getPlayer(owner), quest, owner, task));
                }
            }
            StateHooks.changed(server, owner);
            OfferEvents.postNewlyOffered(server, data, OfferEvents.offers(server, data, owner, dependents), before);
        }
        data.setDirty();
    }

    static boolean setAnswer(MinecraftServer server, UUID owner, Quest quest, int task, QuestState.Answer answer) {
        QuestProgress prog = QuestProgress.get(server);
        QuestState state = prog.state(owner, quest.id());
        if (state == null || !state.isActive() || task < 0 || task >= quest.tasks().size() || !state.setAnswer(task, answer))
            return false;
        prog.setDirty();
        StateHooks.changed(server, owner);
        return true;
    }

    static boolean resetProgress(MinecraftServer server, UUID owner, Quest quest) {
        QuestProgress prog = QuestProgress.get(server);
        QuestState state = prog.state(owner, quest.id());
        if (state == null || !state.isActive())
            return false;
        state.clearProgress(quest.tasks().size());
        state.setPoolEdition(PooledDelivery.openEdition(server, quest));
        PooledDelivery.activate(server, quest);
        state.setMovedDay(StateHooks.clock().day(server));
        prog.setDirty();
        StateHooks.changed(server, owner);
        return true;
    }

    static long idleDays(MinecraftServer server, UUID owner, Quest quest) {
        QuestProgress prog = QuestProgress.get(server);
        QuestState state = prog.state(owner, quest.id());
        if (state == null || !state.isActive())
            return -1;
        long today = StateHooks.clock().day(server);
        if (state.movedDay() < 0) {
            state.setMovedDay(today);
            prog.setDirty();
            return 0;
        }
        return Math.max(0, today - state.movedDay());
    }

    static boolean isTaskDone(MinecraftServer server, UUID owner, Quest quest, int task) {
        QuestState state = QuestProgress.get(server).state(owner, quest.id());
        return state != null && taskDone(state, quest, task);
    }

    static boolean taskDone(QuestState state, Quest quest, int task) {
        return state.progress(task) >= (quest.tasks().get(task).pooled()
                ? state.target(task, quest.tasks().get(task).def().target()) : quest.tasks().get(task).def().target());
    }

    static int currentTask(MinecraftServer server, UUID owner, Quest quest) {
        QuestState state = QuestProgress.get(server).state(owner, quest.id());
        return state == null ? (quest.tasks().isEmpty() ? -1 : 0) : currentTask(state, quest);
    }

    static boolean taskOpen(MinecraftServer server, UUID owner, Quest quest, int task) {
        QuestState state = QuestProgress.get(server).state(owner, quest.id());
        return state != null && taskOpen(state, quest, task);
    }

    private static boolean taskOpen(QuestState state, Quest quest, int task) {
        return switch (quest.taskMode()) {
            case SEQUENCE -> task == currentTask(state, quest);
            case FINALE -> task < quest.tasks().size() - 1 || task == currentTask(state, quest);
            default -> true;
        };
    }

    private static int currentTask(QuestState state, Quest quest) {
        for (int i = 0; i < quest.tasks().size(); i++)
            if (!taskDone(state, quest, i))
                return i;
        return -1;
    }

    static boolean areTasksDone(MinecraftServer server, UUID owner, Quest quest) {
        QuestState state = QuestProgress.get(server).state(owner, quest.id());
        if (quest.tasks().isEmpty())
            return true;
        if (state == null)
            return false;
        if (quest.taskMode() == Quest.TaskMode.ANY) {
            for (int i = 0; i < quest.tasks().size(); i++)
                if (taskDone(state, quest, i))
                    return true;
            return false;
        }
        return currentTask(state, quest) == -1;
    }
}
