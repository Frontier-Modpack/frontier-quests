package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.DeliveryTask;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.PooledDelivery;
import dev.carb.frontierquests.api.QuestItemSources;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.DeliverSpec;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.api.task.ItemTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import dev.carb.frontierquests.api.quest.DeliverResult;
import dev.carb.frontierquests.api.quest.QuestDelivery;
import dev.carb.frontierquests.api.quest.QuestPreview;
import dev.carb.frontierquests.api.quest.TaskDelivery;
import dev.carb.frontierquests.api.quest.TaskPreview;

public final class Delivery {
    private Delivery() {}

    public static boolean isDelivery(Quest quest) {
        if (quest.deliver().isPresent())
            return true;
        for (int i = 0; i < quest.tasks().size(); i++)
            if (quest.tasks().get(i).def() instanceof DeliveryTask)
                return true;
        return false;
    }

    public static boolean isDeliverable(Quest quest, int task) {
        TaskDef def = quest.tasks().get(task).def();
        return def instanceof DeliveryTask || (def instanceof ItemTask && quest.deliver().isPresent());
    }

    public static boolean consumes(Quest quest) {
        return quest.deliver().map(DeliverSpec::consume).orElse(true);
    }

    public static Optional<String> recipient(Quest quest, int task) {
        if (quest.tasks().get(task).def() instanceof DeliveryTask d && d.giver().isPresent())
            return d.giver();
        return quest.giver();
    }

    static boolean takenBy(String present, Quest quest, int task) {
        return isRecipient(present, quest, task) || quest.tasks().get(task).def() instanceof DeliveryTask d && d.takenBy(present);
    }

    private static boolean isRecipient(String present, Quest quest, int task) {
        return recipient(quest, task).map(r -> Givers.answersFor(present, r)).orElse(false);
    }

    static boolean closedBy(String present, Quest quest) {
        return quest.giver().map(g -> Givers.answersFor(present, g)).orElse(true);
    }

    public static boolean consumes(Quest quest, int task) {
        TaskDef def = quest.tasks().get(task).def();
        Optional<Boolean> own = def instanceof DeliveryTask d ? d.consume() : def instanceof ItemTask i ? i.consume() : Optional.empty();
        return own.orElseGet(() -> consumes(quest));
    }

    private static long count(ServerPlayer player, TaskDef def) {
        return def instanceof DeliveryTask d ? d.count(player)
                : QuestItemSources.countAtHandOver(player, ((ItemTask) def).item());
    }

    private static long take(ServerPlayer player, TaskDef def, String quest, int task, long max) {
        return def instanceof DeliveryTask d ? d.deliver(player, quest, task, max, true)
                : QuestItemSources.takeAtHandOver(player, ((ItemTask) def).item(), max);
    }

    public static long count(ServerPlayer player, ItemMatcher matcher) {
        return QuestItemSources.count(player, matcher);
    }

    public static List<QuestPreview> preview(ServerPlayer player, String giver) {
        List<QuestPreview> out = new ArrayList<>();
        for (Quest quest : handledBy(player, giver))
            out.add(previewOf(player, giver, quest));
        return out;
    }

    public static Optional<QuestPreview> preview(ServerPlayer player, String giver, String questId) {
        Quest quest = handledBy(player, giver, questId);
        return quest == null ? Optional.empty() : Optional.of(previewOf(player, giver, quest));
    }

    private static List<Quest> handledBy(ServerPlayer player, String giver) {
        List<Quest> out = new ArrayList<>();
        for (Quest quest : QuestStates.active(player, giver))
            if ((isDelivery(quest) || QuestStates.areTasksDone(player.server, player.getUUID(), quest))
                    && !Quests.book().isAlbumPage(quest))
                out.add(quest);
        for (ActiveTasks.Entry entry : QuestRuntime.index(player.server).handOvers(player.getUUID()))
            if (entry.def() instanceof DeliveryTask d && d.takenBy(giver)
                    && out.stream().noneMatch(q -> q == entry.quest()))
                out.add(entry.quest());
        return out;
    }

    private static Quest handledBy(ServerPlayer player, String giver, String questId) {
        for (Quest quest : handledBy(player, giver))
            if (quest.id().equals(questId))
                return quest;
        return null;
    }

    private static QuestPreview previewOf(ServerPlayer player, String giver, Quest quest) {
        MinecraftServer server = player.server;
        UUID owner = player.getUUID();
        List<TaskPreview> tasks = new ArrayList<>();
        boolean anyTaken = false;
        for (int i = 0; i < quest.tasks().size(); i++)
            if (isDeliverable(quest, i) && takenBy(giver, quest, i)) {
                TaskDef def = quest.tasks().get(i).def();
                boolean consume = consumes(quest, i);
                anyTaken |= consume;
                long progress = QuestStates.progress(server, owner, quest, i);
                tasks.add(new TaskPreview(i, count(player, def), progress,
                        PooledDelivery.target(server, owner, quest, i), consume, reached(server, owner, quest, i, progress)));
            }
        return new QuestPreview(quest, anyTaken, tasks, closedBy(giver, quest));
    }

    private static boolean reached(MinecraftServer server, UUID owner, Quest quest, int task, long progress) {
        if (progress > 0)
            return true;
        return switch (quest.taskMode()) {
            case SEQUENCE -> {
                int current = QuestStates.currentTask(server, owner, quest);
                yield quest.showAllTasks() || current < 0 || task <= current;
            }
            case FINALE -> task < quest.tasks().size() - 1 || QuestStates.taskOpen(server, owner, quest, task);
            default -> true;
        };
    }

    public static DeliverResult deliver(ServerPlayer player, String giver) {
        List<QuestDelivery> out = new ArrayList<>();
        boolean took = false;
        for (Quest quest : handledBy(player, giver)) {
            QuestDelivery d = deliverTo(player, giver, quest);
            if (d != null) {
                out.add(d);
                took |= !d.tasks().isEmpty();
            }
        }
        if (took)
            QuestRuntime.markDirty(player);
        return new DeliverResult(out);
    }

    public static DeliverResult deliver(ServerPlayer player, String giver, String questId) {
        Quest quest = handledBy(player, giver, questId);
        QuestDelivery d = quest == null ? null : deliverTo(player, giver, quest);
        if (d != null && !d.tasks().isEmpty())
            QuestRuntime.markDirty(player);
        return new DeliverResult(d == null ? List.of() : List.of(d));
    }

    private static QuestDelivery deliverTo(ServerPlayer player, String giver, Quest quest) {
        MinecraftServer server = player.server;
        UUID owner = player.getUUID();
        List<TaskDelivery> tasks = new ArrayList<>();
        for (int i = 0; i < quest.tasks().size(); i++) {
            if (!isDeliverable(quest, i) || !takenBy(giver, quest, i) || QuestStates.isTaskDone(server, owner, quest, i))
                continue;
            if (quest.taskMode() == Quest.TaskMode.ANY && QuestStates.areTasksDone(server, owner, quest))
                break;
            if (quest.taskMode() == Quest.TaskMode.SEQUENCE && QuestStates.currentTask(server, owner, quest) != i)
                break;
            if (!QuestStates.taskOpen(server, owner, quest, i))
                continue;
            if (!tasks.isEmpty() && !isRecipient(giver, quest, i))
                break;
            if (PooledDelivery.is(quest, i) && PooledDelivery.detached(server, quest, owner))
                continue;
            TaskDef def = quest.tasks().get(i).def();
            long before = QuestStates.progress(server, owner, quest, i);
            long target = PooledDelivery.target(server, owner, quest, i);
            long taken;
            if (consumes(quest, i)) {
                taken = take(player, def, quest.id(), i, target - before);
                if (PooledDelivery.is(quest, i))
                    PooledDelivery.credit(player, quest, i, taken);
                else QuestStates.addProgress(server, owner, quest, i, taken);
            } else {
                long seen = Math.min(target, count(player, def));
                if (seen > before && def instanceof DeliveryTask delivery)
                    seen = delivery.deliver(player, quest.id(), i, seen, false);
                QuestStates.setProgress(server, owner, quest, i, Math.max(before, seen));
                taken = QuestStates.progress(server, owner, quest, i) - before;
            }
            if (taken > 0)
                tasks.add(new TaskDelivery(i, taken, QuestStates.progress(server, owner, quest, i), target));
        }
        boolean completed = QuestStates.status(player, quest) == QuestStatus.COMPLETED
                || Settling.settle(player, owner, quest, closedBy(giver, quest));
        return completed || !tasks.isEmpty() ? new QuestDelivery(quest, tasks, completed) : null;
    }
}
