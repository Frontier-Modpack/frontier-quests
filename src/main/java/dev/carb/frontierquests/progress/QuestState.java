package dev.carb.frontierquests.progress;

import java.util.Arrays;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import dev.carb.frontierquests.api.quest.QuestStatus;

/**
 * What one player has stored about one quest: ACTIVE or COMPLETED, the progress of each task, how many times
 * it was completed and when last. Read it freely; only
 * {@link QuestStates} changes it (and tells the SavedData).
 */
public final class QuestState {
    private QuestStatus status;
    private long[] progress;
    private long[] pooledTargets = new long[0];
    /** The run ({@link PoolState#edition}) of the shared pool this state works on; 0 in old saves. */
    private int poolEdition;
    private int completions;
    private long completedAt = -1;
    private long completedDay = -1;
    /** Game day the quest last moved (accepted, restarted, a task's progress changed); -1 if not known yet (older saves). */
    private long movedDay = -1;
    /**
     * Game day the run under way (or last closed) was taken: accepted, or restarted as a repeat; -1 when not known
     * (states saved by older versions). Read by scenes that count the days since.
     */
    private long acceptedDay = -1;
    private boolean claimed;
    /** Bit n: the item the task n gives was already given in this run of the quest. */
    private long gifts;
    /** Bit n: reward n of the last completion is still waiting for room (a full purse), see {@link dev.carb.frontierquests.api.RewardHold}. */
    private long heldRewards;
    /** Rewards paid before the quest took in its chain, still to be taken off what it gives ({@link #paidRewards}). */
    private java.util.Map<String, Integer> paid = java.util.Map.of();
    /**
     * Taken as a mission of the story (a quest in a chapter, or a branch a chapter needs): it stays one after the chapter
     * changes, for the cap on side quests. Set when the quest becomes ACTIVE.
     */
    private boolean mission;
    /**
     * What a townsfolk answered about the quest, by task: kept while the quest is ACTIVE so the journal
     * can show it again, dropped when it is completed, restarted or reset.
     */
    private final java.util.Map<Integer, Answer> answers = new java.util.TreeMap<>();

    /** One answer kept: who said it and the line, as components (translated by the client that reads them). */
    public record Answer(net.minecraft.network.chat.Component who, net.minecraft.network.chat.Component line) {}

    QuestState(QuestStatus status, int tasks) {
        this.status = status;
        this.progress = new long[tasks];
    }

    /**
     * The run of the quest this state is in or last closed: 1 for the first, one more for each repeat. ACTIVE: the run
     * under way; COMPLETED: the last one done.
     */
    int run() {
        return isActive() ? completions + 1 : completions;
    }

    /** ACTIVE or COMPLETED. */
    public QuestStatus status() {
        return status;
    }

    public boolean isActive() {
        return status == QuestStatus.ACTIVE;
    }

    public boolean isCompleted() {
        return status == QuestStatus.COMPLETED;
    }

    /** The progress of a task (0 for a task past the stored ones, e.g. added to the quest later). */
    public long progress(int task) {
        return task >= 0 && task < progress.length ? progress[task] : 0;
    }

    public long target(int task, long fallback) {
        return task < pooledTargets.length && pooledTargets[task] > 0 ? pooledTargets[task] : fallback;
    }

    void setPooled(int task, long total, long target) {
        if (task >= pooledTargets.length) pooledTargets = Arrays.copyOf(pooledTargets, task + 1);
        pooledTargets[task] = target;
        setProgress(task, total);
    }

    /**
     * The run of the shared pool this state took part in ({@link PoolState#edition}). When the pool of a repeatable
     * quest has moved on to a later run, this state keeps the totals mirrored into it and finishes its own run alone.
     */
    public int poolEdition() {
        return poolEdition;
    }

    void setPoolEdition(int edition) {
        poolEdition = edition;
    }

    public int taskCount() {
        return progress.length;
    }

    /** How many times the quest was completed; a repeat in progress keeps the count of the earlier ones. */
    public int completions() {
        return completions;
    }

    /** Game time of the last completion, -1 if never. */
    public long completedAt() {
        return completedAt;
    }

    /** Game day of the last completion, -1 if never. */
    public long completedDay() {
        return completedDay;
    }

    /**
     * Game day the quest last moved: accepted, restarted as a repeat, or the progress of a task changed. -1 for a state
     * saved before this was kept, until {@link QuestStates#idleDays} first reads it.
     */
    public long movedDay() {
        return movedDay;
    }

    void setMovedDay(long day) {
        movedDay = day;
    }

    /** Game day the run under way (or last closed) was taken, -1 if not known (older saves). */
    public long acceptedDay() {
        return acceptedDay;
    }

    void setAcceptedDay(long day) {
        acceptedDay = day;
    }

    /** Whether the rewards of the last completion were already given. */
    public boolean claimed() {
        return claimed;
    }

    void setStatus(QuestStatus status) {
        this.status = status;
        if (status == QuestStatus.COMPLETED)
            answers.clear();
    }

    /** The answers kept, by task (read only). */
    public java.util.Map<Integer, Answer> answers() {
        return java.util.Collections.unmodifiableMap(answers);
    }

    /** Keeps the answer for a task (replacing the older one); false if it is the same already. */
    boolean setAnswer(int task, Answer answer) {
        return !answer.equals(answers.put(task, answer));
    }

    void setProgress(int task, long value) {
        if (task >= progress.length)
            progress = Arrays.copyOf(progress, task + 1);
        progress[task] = value;
    }

    void clearProgress(int tasks) {
        progress = new long[tasks];
        pooledTargets = new long[0];
        gifts = 0;
        answers.clear();
    }

    /**
     * Whether what a task does once per run when done (its {@code gives} item, its {@code fires} trigger) was done
     * already (a task past the 64th never does it).
     */
    boolean giftGiven(int task) {
        return task < 0 || task >= Long.SIZE || (gifts & (1L << task)) != 0;
    }

    /** Marks the once-per-run flags given (bit n = task n), on top of the ones already set. */
    void restoreGifts(long flags) {
        gifts |= flags;
    }

    void setGiftGiven(int task) {
        if (task >= 0 && task < Long.SIZE)
            gifts |= 1L << task;
    }

    /** Item id (or {@code trigger:<id>}) to the count already paid under the old shape of the quest; empty if none. */
    public java.util.Map<String, Integer> paidRewards() {
        return paid;
    }

    void setPaidRewards(java.util.Map<String, Integer> paid) {
        this.paid = paid.isEmpty() ? java.util.Map.of() : java.util.Map.copyOf(paid);
    }

    /** The once-per-run flags of the tasks, one bit per task ({@link #giftGiven}). */
    long giftFlags() {
        return gifts;
    }

    void setCompletions(int completions) {
        this.completions = completions;
    }

    void setCompleted(long at, long day) {
        completedAt = at;
        completedDay = day;
    }

    void setClaimed(boolean claimed) {
        this.claimed = claimed;
    }

    /** Rewards of the last completion that were held back until the player has room for them (bit n = reward n). */
    /** Whether the run under way (or last closed) was taken as a mission of the story. */
    public boolean mission() {
        return mission;
    }

    void setMission(boolean mission) {
        this.mission = mission;
    }

    public long heldRewards() {
        return heldRewards;
    }

    void setHeldRewards(long heldRewards) {
        this.heldRewards = heldRewards;
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString("status", status == QuestStatus.COMPLETED ? "completed" : "active");
        tag.putLongArray("progress", progress);
        if (pooledTargets.length > 0)
            tag.putLongArray("pooled_targets", pooledTargets);
        if (poolEdition > 0)
            tag.putInt("pool_edition", poolEdition);
        tag.putInt("completions", completions);
        tag.putLong("at", completedAt);
        tag.putLong("day", completedDay);
        tag.putBoolean("claimed", claimed);
        if (movedDay >= 0)
            tag.putLong("moved", movedDay);
        if (acceptedDay >= 0)
            tag.putLong("accepted", acceptedDay);
        if (gifts != 0)
            tag.putLong("gifts", gifts);
        if (heldRewards != 0)
            tag.putLong("held", heldRewards);
        if (mission)
            tag.putBoolean("mission", true);
        if (!answers.isEmpty()) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            var ops = registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
            answers.forEach((task, answer) -> {
                var who = net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(ops, answer.who()).result();
                var line = net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(ops, answer.line()).result();
                if (who.isEmpty() || line.isEmpty())
                    return;
                CompoundTag one = new CompoundTag();
                one.putInt("task", task);
                one.put("who", who.get());
                one.put("line", line.get());
                list.add(one);
            });
            tag.put("answers", list);
        }
        if (!paid.isEmpty()) {
            CompoundTag credit = new CompoundTag();
            paid.forEach(credit::putInt);
            tag.put("paid", credit);
        }
        return tag;
    }

    static QuestState load(CompoundTag tag, HolderLookup.Provider registries) {
        QuestState s = new QuestState("completed".equals(tag.getString("status")) ? QuestStatus.COMPLETED : QuestStatus.ACTIVE, 0);
        s.progress = tag.getLongArray("progress");
        s.pooledTargets = tag.getLongArray("pooled_targets");
        s.poolEdition = tag.getInt("pool_edition");
        s.completions = tag.getInt("completions");
        s.completedAt = tag.contains("at") ? tag.getLong("at") : -1;
        s.completedDay = tag.contains("day") ? tag.getLong("day") : -1;
        s.claimed = tag.getBoolean("claimed");
        s.movedDay = tag.contains("moved") ? tag.getLong("moved") : -1;
        s.acceptedDay = tag.contains("accepted") ? tag.getLong("accepted") : -1;
        s.gifts = tag.getLong("gifts");
        s.heldRewards = tag.getLong("held");
        s.mission = tag.getBoolean("mission");
        var ops = registries.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        for (net.minecraft.nbt.Tag raw : tag.getList("answers", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            var who = net.minecraft.network.chat.ComponentSerialization.CODEC.parse(ops, one.get("who")).result();
            var line = net.minecraft.network.chat.ComponentSerialization.CODEC.parse(ops, one.get("line")).result();
            if (who.isPresent() && line.isPresent())
                s.answers.put(one.getInt("task"), new Answer(who.get(), line.get()));
        }
        CompoundTag credit = tag.getCompound("paid");
        if (!credit.isEmpty()) {
            java.util.Map<String, Integer> paid = new java.util.HashMap<>();
            for (String key : credit.getAllKeys())
                paid.put(key, credit.getInt(key));
            s.paid = java.util.Map.copyOf(paid);
        }
        return s;
    }
}
