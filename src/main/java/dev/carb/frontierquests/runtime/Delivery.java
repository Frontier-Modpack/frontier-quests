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

/**
 * Handing items to a quest giver (the Deliver button). A quest is a <em>delivery</em> if it has a
 * {@code deliver} task or a {@code deliver} field (then its {@code item} tasks are delivered too); it is
 * completed only here, never by carrying the items. Deliveries may be partial: each call adds what the
 * player has, up to what is still missing. With {@code consume: false} the giver only looks, and the
 * progress becomes the most the player was ever seen holding. What the player hands over may also come from the
 * hand-over storage next to them (their cart or pack animal: {@link QuestItemSources.HandOverSource}), after the pockets.
 * <p>
 * A {@code deliver} task with its own {@code giver} is handed to that NPC instead: its Deliver button takes those
 * items even though another NPC gave the quest, and the quest giver's button leaves them. Such a hand-over only
 * moves the task: the quest is still closed with its own giver (a quest without a giver closes where it is handed).
 * With {@code or_giver} a second NPC takes them as well.
 */
public final class Delivery {





    private Delivery() {}

    /** Whether the quest is completed by delivering (and not by events or carrying items). */
    public static boolean isDelivery(Quest quest) {
        if (quest.deliver().isPresent())
            return true;
        for (int i = 0; i < quest.tasks().size(); i++)
            if (quest.tasks().get(i).def() instanceof DeliveryTask)
                return true;
        return false;
    }

    /** Whether the task is handed to the giver: a {@code deliver} task, or an {@code item} task of a quest with the {@code deliver} field. */
    public static boolean isDeliverable(Quest quest, int task) {
        TaskDef def = quest.tasks().get(task).def();
        return def instanceof DeliveryTask || (def instanceof ItemTask && quest.deliver().isPresent());
    }

    /** The quest-level default: whether the giver keeps the items (default) or only looks. */
    public static boolean consumes(Quest quest) {
        return quest.deliver().map(DeliverSpec::consume).orElse(true);
    }

    /** Who takes the items of a deliverable task: the task's own {@code giver}, else the quest's giver. */
    public static Optional<String> recipient(Quest quest, int task) {
        if (quest.tasks().get(task).def() instanceof DeliveryTask d && d.giver().isPresent())
            return d.giver();
        return quest.giver();
    }

    /** Whether the NPC {@code present} takes the items of this deliverable task (the recipient, its stand-in or the task's second NPC). */
    static boolean takenBy(String present, Quest quest, int task) {
        return isRecipient(present, quest, task) || quest.tasks().get(task).def() instanceof DeliveryTask d && d.takenBy(present);
    }

    private static boolean isRecipient(String present, Quest quest, int task) {
        return recipient(quest, task).map(r -> Givers.answersFor(present, r)).orElse(false);
    }

    /** Whether {@code present} closes the quest: its giver or that giver's stand-in; anybody for a quest without a giver. */
    static boolean closedBy(String present, Quest quest) {
        return quest.giver().map(g -> Givers.answersFor(present, g)).orElse(true);
    }

    /** Whether the giver keeps the items of this task: its own {@code consume}, else the quest's. */
    public static boolean consumes(Quest quest, int task) {
        TaskDef def = quest.tasks().get(task).def();
        Optional<Boolean> own = def instanceof DeliveryTask d ? d.consume() : def instanceof ItemTask i ? i.consume() : Optional.empty();
        return own.orElseGet(() -> consumes(quest));
    }

    /** What the player can hand over for the task: pockets, registered storage and the cart or pack animal beside them. */
    private static long count(ServerPlayer player, TaskDef def) {
        return def instanceof DeliveryTask d ? d.count(player)
                : QuestItemSources.countAtHandOver(player, ((ItemTask) def).item());
    }

    private static long take(ServerPlayer player, TaskDef def, String quest, int task, long max) {
        return def instanceof DeliveryTask d ? d.deliver(player, quest, task, max, true)
                : QuestItemSources.takeAtHandOver(player, ((ItemTask) def).item(), max);
    }

    /** How many matching items the player carries, including registered additional storage. */
    public static long count(ServerPlayer player, ItemMatcher matcher) {
        return QuestItemSources.count(player, matcher);
    }

    /**
     * Active deliveries and ready reports of a giver, then the active quests of others with a {@code deliver} task
     * for this giver; reports without items have an empty task preview. Takes nothing.
     */
    public static List<QuestPreview> preview(ServerPlayer player, String giver) {
        List<QuestPreview> out = new ArrayList<>();
        for (Quest quest : handledBy(player, giver))
            out.add(previewOf(player, giver, quest));
        return out;
    }

    /** The preview of one quest at the giver; empty if the giver has nothing to take or close for it. */
    public static Optional<QuestPreview> preview(ServerPlayer player, String giver, String questId) {
        Quest quest = handledBy(player, giver, questId);
        return quest == null ? Optional.empty() : Optional.of(previewOf(player, giver, quest));
    }

    /**
     * The active quests of the player that the giver deals with, in book order: its own deliveries and ready reports
     * (and those of an absent giver it stands in for), then other quests whose {@code deliver} tasks name it (found
     * through the index of active tasks, not by going over the book).
     */
    private static List<Quest> handledBy(ServerPlayer player, String giver) {
        List<Quest> out = new ArrayList<>();
        for (Quest quest : QuestStates.active(player, giver))
            if ((isDelivery(quest) || QuestStates.areTasksDone(player.server, player.getUUID(), quest))
                    && !Quests.book().isAlbumPage(quest))   // a full page of the Album is shown, not delivered (Albums)
                out.add(quest);
        for (ActiveTasks.Entry entry : QuestRuntime.index(player.server).handOvers(player.getUUID()))
            if (entry.def() instanceof DeliveryTask d && d.takenBy(giver)
                    && out.stream().noneMatch(q -> q == entry.quest()))   // two tasks for this giver: listed once
                out.add(entry.quest());
        return out;
    }

    /** The quest if the giver deals with it for the player now (see {@link #handledBy(ServerPlayer, String)}), else null. */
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

    /**
     * Whether the player may read this task now, as the journal does ({@code QuestInfo#shownTasks}): in a {@code sequence}
     * (without {@code show_all_tasks}) the tasks up to the current one, in a {@code finale} the last only at its turn; a
     * task already begun stays readable.
     */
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

    /** Hands over what the player has to every quest the giver deals with; completes those it closes that are done. */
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
            QuestRuntime.markDirty(player); // the missing items may change item tasks
        return new DeliverResult(out);
    }

    /**
     * Hands over what the player has to one quest only (the Deliver chooser). The result has the one quest, or none
     * if the giver does not deal with it or nothing was handed over.
     */
    public static DeliverResult deliver(ServerPlayer player, String giver, String questId) {
        Quest quest = handledBy(player, giver, questId);
        QuestDelivery d = quest == null ? null : deliverTo(player, giver, quest);
        if (d != null && !d.tasks().isEmpty())
            QuestRuntime.markDirty(player);
        return new DeliverResult(d == null ? List.of() : List.of(d));
    }

    /** One quest's share of a Deliver click at {@code giver}; null if nothing happened to it. */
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
                break; // the next ones wait for this one; a task that is not a delivery blocks the rest
            if (!QuestStates.taskOpen(server, owner, quest, i))
                continue;
            if (!tasks.isEmpty() && !isRecipient(giver, quest, i))
                break; // what this click just opened may still go to its own NPC: the second one takes it at the next click
            if (PooledDelivery.is(quest, i) && PooledDelivery.detached(server, quest, owner))
                continue; // his run of a repeatable was closed: its shared goods are no longer collected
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
        // only the NPC that closes the quest completes it; elsewhere the hand-over just moves the tasks
        boolean completed = QuestStates.status(player, quest) == QuestStatus.COMPLETED
                || Settling.settle(player, owner, quest, closedBy(giver, quest));
        return completed || !tasks.isEmpty() ? new QuestDelivery(quest, tasks, completed) : null;
    }
}
