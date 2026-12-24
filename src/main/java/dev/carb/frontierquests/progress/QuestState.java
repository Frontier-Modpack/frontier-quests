package dev.carb.frontierquests.progress;

import java.util.Arrays;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import dev.carb.frontierquests.api.quest.QuestStatus;

public final class QuestState {
    private QuestStatus status;
    private long[] progress;
    private long[] pooledTargets = new long[0];
    private int poolEdition;
    private int completions;
    private long completedAt = -1;
    private long completedDay = -1;
    private long movedDay = -1;
    private long acceptedDay = -1;
    private boolean claimed;
    private long gifts;
    private long heldRewards;
    private java.util.Map<String, Integer> paid = java.util.Map.of();
    private boolean mission;
    private final java.util.Map<Integer, Answer> answers = new java.util.TreeMap<>();

    public record Answer(net.minecraft.network.chat.Component who, net.minecraft.network.chat.Component line) {}

    QuestState(QuestStatus status, int tasks) {
        this.status = status;
        this.progress = new long[tasks];
    }

    int run() {
        return isActive() ? completions + 1 : completions;
    }

    public QuestStatus status() {
        return status;
    }

    public boolean isActive() {
        return status == QuestStatus.ACTIVE;
    }

    public boolean isCompleted() {
        return status == QuestStatus.COMPLETED;
    }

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

    public int poolEdition() {
        return poolEdition;
    }

    void setPoolEdition(int edition) {
        poolEdition = edition;
    }

    public int taskCount() {
        return progress.length;
    }

    public int completions() {
        return completions;
    }

    public long completedAt() {
        return completedAt;
    }

    public long completedDay() {
        return completedDay;
    }

    public long movedDay() {
        return movedDay;
    }

    void setMovedDay(long day) {
        movedDay = day;
    }

    public long acceptedDay() {
        return acceptedDay;
    }

    void setAcceptedDay(long day) {
        acceptedDay = day;
    }

    public boolean claimed() {
        return claimed;
    }

    void setStatus(QuestStatus status) {
        this.status = status;
        if (status == QuestStatus.COMPLETED)
            answers.clear();
    }

    public java.util.Map<Integer, Answer> answers() {
        return java.util.Collections.unmodifiableMap(answers);
    }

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

    boolean giftGiven(int task) {
        return task < 0 || task >= Long.SIZE || (gifts & (1L << task)) != 0;
    }

    void restoreGifts(long flags) {
        gifts |= flags;
    }

    void setGiftGiven(int task) {
        if (task >= 0 && task < Long.SIZE)
            gifts |= 1L << task;
    }

    boolean migrateBeetSugarProduction() {
        if (progress.length != 1)
            return false;
        progress = new long[] {isCompleted() ? 1 : 0, progress[0]};
        return true;
    }

    boolean migrateDropFirstTask(int oldTasks) {
        if (progress.length != oldTasks || oldTasks < 2)
            return false;
        progress = Arrays.copyOfRange(progress, 1, progress.length);
        if (pooledTargets.length > 0)
            pooledTargets = Arrays.copyOfRange(pooledTargets, 1, pooledTargets.length);
        gifts >>>= 1;
        return true;
    }

    boolean migrateAddFirstTask(int oldTasks) {
        if (progress.length != oldTasks)
            return false;
        long[] moved = new long[oldTasks + 1];
        System.arraycopy(progress, 0, moved, 1, oldTasks);
        moved[0] = isCompleted() ? 1 : 0;
        progress = moved;
        if (pooledTargets.length > 0) {
            long[] targets = new long[pooledTargets.length + 1];
            System.arraycopy(pooledTargets, 0, targets, 1, pooledTargets.length);
            pooledTargets = targets;
        }
        gifts <<= 1;
        return true;
    }

    static QuestState migratedCompleted(long at, long day) {
        QuestState s = new QuestState(QuestStatus.COMPLETED, 0);
        s.completions = 1;
        s.completedAt = at;
        s.completedDay = day;
        s.claimed = true;
        return s;
    }

    boolean migrateToCompleted(long at, long day) {
        if (status == QuestStatus.COMPLETED)
            return false;
        status = QuestStatus.COMPLETED;
        if (completions < 1) completions = 1;
        completedAt = at;
        completedDay = day;
        claimed = true;
        heldRewards = 0;
        return true;
    }

    void migrateReopen(int tasksDone) {
        long[] done = new long[tasksDone];
        Arrays.fill(done, 1);
        migrateReopen(done, gifts);
    }

    void migrateReopen(long[] tasks, long giftFlags) {
        status = QuestStatus.ACTIVE;
        completions = 0;
        completedAt = -1;
        completedDay = -1;
        claimed = false;
        heldRewards = 0;
        progress = tasks.clone();
        gifts = giftFlags;
    }

    public java.util.Map<String, Integer> paidRewards() {
        return paid;
    }

    void setPaidRewards(java.util.Map<String, Integer> paid) {
        this.paid = paid.isEmpty() ? java.util.Map.of() : java.util.Map.copyOf(paid);
    }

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
