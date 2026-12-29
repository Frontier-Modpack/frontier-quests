package dev.carb.frontierquests.api.view;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import dev.carb.frontierquests.api.quest.QuestStatus;

/**
 * What changes about a quest for one player: its status, how often it was completed, the wait before a
 * repeatable can be done again ({@link #NEVER}: not repeatable any more, 0: now), whether it is pinned and the
 * progress of each task. Two values are equal when the client would draw them the same: a positive wait
 * counts as one value (the client counts it down by itself), so a ticking wait does not make a resend.
 *
 * @param progress one entry per task, in the order of {@link QuestInfo#tasks()}
 * @param waiting  for an active {@code together} quest: the names of the players online who have not taken it yet
 * @param mission  a mission of the story for this player now: the yellow mark and the
 *                 star; the {@code main} field past the last chapter written and in a pack without a story
 * @param answers what townsfolk answered to the player's questions about the quest, until it is completed ({@link QuestAnswer})
 * @param needs   what open tasks still wait to be brought, for everybody (a building site's crate, {@link QuestNeed})
 * @param takenBy for an OFFERED {@code together} quest the player can join from the journal: the names of the
 *                companions who have it under way; empty otherwise
 * @param behind  for a quest to join: it belongs to a chapter of the story the player has not reached
 * @param canGoAhead the player may choose to go on without those in {@code waiting}
 */
public record QuestDyn(QuestStatus status, int completions, long repeatWait, boolean pinned, long[] progress,
                       List<String> waiting, List<String> contributors, long lastDay, boolean mission,
                       List<QuestAnswer> answers, List<QuestNeed> needs, List<String> takenBy, boolean behind,
                       boolean canGoAhead) {
    public static final long NEVER = -1;

    public QuestDyn(QuestStatus status, int completions, long repeatWait, boolean pinned, long[] progress,
                    List<String> waiting, List<String> contributors, long lastDay, boolean mission, List<QuestAnswer> answers,
                    List<QuestNeed> needs, List<String> takenBy, boolean behind) {
        this(status, completions, repeatWait, pinned, progress, waiting, contributors, lastDay, mission, answers, needs,
                takenBy, behind, false);
    }

    public QuestDyn(QuestStatus status, int completions, long repeatWait, boolean pinned, long[] progress,
                    List<String> waiting, List<String> contributors, long lastDay, boolean mission, List<QuestAnswer> answers,
                    List<QuestNeed> needs) {
        this(status, completions, repeatWait, pinned, progress, waiting, contributors, lastDay, mission, answers, needs,
                List.of(), false);
    }

    public QuestDyn(QuestStatus status, int completions, long repeatWait, boolean pinned, long[] progress,
                    List<String> waiting, List<String> contributors, long lastDay, boolean mission, List<QuestAnswer> answers) {
        this(status, completions, repeatWait, pinned, progress, waiting, contributors, lastDay, mission, answers, List.of());
    }

    public QuestDyn(QuestStatus status, int completions, long repeatWait, boolean pinned, long[] progress,
                    List<String> waiting, List<String> contributors, long lastDay, boolean mission) {
        this(status, completions, repeatWait, pinned, progress, waiting, contributors, lastDay, mission, List.of());
    }

    public QuestDyn(QuestStatus status, int completions, long repeatWait, boolean pinned, long[] progress,
                    List<String> waiting, List<String> contributors, long lastDay) {
        this(status, completions, repeatWait, pinned, progress, waiting, contributors, lastDay, false);
    }

    /** {@code lastDay}: the last game day to finish an active quest with a deadline ({@code FrontierQuestsApi#deadline}), or -1. */
    public QuestDyn(QuestStatus status, int completions, long repeatWait, boolean pinned, long[] progress,
                    List<String> waiting, List<String> contributors) {
        this(status, completions, repeatWait, pinned, progress, waiting, contributors, -1);
    }

    public QuestDyn(QuestStatus status, int completions, long repeatWait, boolean pinned, long[] progress, List<String> waiting) {
        this(status, completions, repeatWait, pinned, progress, waiting, List.of());
    }

    public QuestDyn(QuestStatus status, int completions, long repeatWait, boolean pinned, long[] progress) {
        this(status, completions, repeatWait, pinned, progress, List.of());
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, QuestDyn> CODEC = StreamCodec.of(
            (buf, d) -> {
                buf.writeByte(d.status.ordinal());
                buf.writeVarInt(d.completions);
                buf.writeVarLong(d.repeatWait + 1);
                buf.writeBoolean(d.pinned);
                buf.writeVarInt(d.progress.length);
                for (long p : d.progress)
                    buf.writeVarLong(p);
                buf.writeVarInt(d.waiting.size());
                for (String name : d.waiting)
                    buf.writeUtf(name, 64);
                buf.writeVarInt(d.contributors.size());
                for (String name : d.contributors) buf.writeUtf(name, 128);
                buf.writeVarLong(d.lastDay + 1);
                buf.writeBoolean(d.mission);
                buf.writeVarInt(d.answers.size());
                for (QuestAnswer answer : d.answers)
                    QuestAnswer.CODEC.encode(buf, answer);
                buf.writeVarInt(d.needs.size());
                for (QuestNeed need : d.needs)
                    QuestNeed.CODEC.encode(buf, need);
                buf.writeVarInt(d.takenBy.size());
                for (String name : d.takenBy)
                    buf.writeUtf(name, 64);
                buf.writeBoolean(d.behind);
                buf.writeBoolean(d.canGoAhead);
            },
            buf -> {
                QuestStatus status = QuestStatus.values()[Math.min(buf.readByte(), QuestStatus.values().length - 1)];
                int completions = buf.readVarInt();
                long wait = buf.readVarLong() - 1;
                boolean pinned = buf.readBoolean();
                long[] progress = new long[Math.min(buf.readVarInt(), 256)];
                for (int i = 0; i < progress.length; i++)
                    progress[i] = buf.readVarLong();
                List<String> waiting = new ArrayList<>();
                for (int i = Math.min(buf.readVarInt(), 64); i > 0; i--)
                    waiting.add(buf.readUtf(64));
                List<String> contributors = new ArrayList<>();
                for (int i = Math.min(buf.readVarInt(), 3); i > 0; i--) contributors.add(buf.readUtf(128));
                long lastDay = buf.readVarLong() - 1;
                boolean mission = buf.readBoolean();
                List<QuestAnswer> answers = new ArrayList<>();
                for (int i = Math.min(buf.readVarInt(), 64); i > 0; i--)
                    answers.add(QuestAnswer.CODEC.decode(buf));
                List<QuestNeed> needs = new ArrayList<>();
                for (int i = Math.min(buf.readVarInt(), 256); i > 0; i--)
                    needs.add(QuestNeed.CODEC.decode(buf));
                List<String> takenBy = new ArrayList<>();
                for (int i = Math.min(buf.readVarInt(), 64); i > 0; i--)
                    takenBy.add(buf.readUtf(64));
                boolean behind = buf.readBoolean();
                return new QuestDyn(status, completions, wait, pinned, progress, List.copyOf(waiting), List.copyOf(contributors),
                        lastDay, mission, List.copyOf(answers), List.copyOf(needs), List.copyOf(takenBy), behind, buf.readBoolean());
            });

    /** This value as a quest the player can join: the companions who have it, and whether the player is behind. */
    public QuestDyn joinableWith(List<String> companions, boolean playerBehind) {
        return new QuestDyn(status, completions, repeatWait, pinned, progress, waiting, contributors, lastDay, mission,
                answers, needs, List.copyOf(companions), playerBehind, canGoAhead);
    }

    /** Offered from the journal because a companion has it under way. */
    public boolean joinable() {
        return !takenBy.isEmpty();
    }

    /** What was answered about this task, or null. */
    public QuestAnswer answer(int task) {
        for (QuestAnswer answer : answers)
            if (answer.task() == task)
                return answer;
        return null;
    }

    /** What this task still waits to be brought, in order (empty for most tasks). */
    public List<QuestNeed> needs(int task) {
        if (needs.isEmpty())
            return List.of();
        List<QuestNeed> out = new ArrayList<>();
        for (QuestNeed need : needs)
            if (need.task() == task)
                out.add(need);
        return out;
    }

    public long progress(int task) {
        return task >= 0 && task < progress.length ? progress[task] : 0;
    }

    private static int waitClass(long wait) {
        return wait < 0 ? -1 : wait == 0 ? 0 : 1;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof QuestDyn d && status == d.status && completions == d.completions && pinned == d.pinned
                && waitClass(repeatWait) == waitClass(d.repeatWait) && Arrays.equals(progress, d.progress)
                && waiting.equals(d.waiting) && contributors.equals(d.contributors) && mission == d.mission
                && answers.equals(d.answers) && needs.equals(d.needs) && takenBy.equals(d.takenBy) && behind == d.behind
                && canGoAhead == d.canGoAhead;
    }

    @Override
    public int hashCode() {
        return 31 * (31 * (31 * (31 * (31 * status.hashCode() + completions) + (pinned ? 1 : 0)) + waitClass(repeatWait))
                + Arrays.hashCode(progress)) + waiting.hashCode() + 31 * contributors.hashCode() + (mission ? 7 : 0) + 17 * answers.hashCode() + 13 * needs.hashCode()
                + 11 * takenBy.hashCode() + (behind ? 5 : 0) + (canGoAhead ? 3 : 0);
    }

    @Override
    public String toString() {
        return "QuestDyn[" + status + ", completions=" + completions + ", wait=" + repeatWait + ", pinned=" + pinned
                + ", progress=" + Arrays.toString(progress) + ", waiting=" + waiting + (mission ? ", mission" : "")
                + (joinable() ? ", takenBy=" + takenBy + (behind ? ", behind" : "") : "") + "]";
    }
}
