package dev.carb.frontierquests.api.view;

import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The part of a quest's page that does not depend on the player: texts, icon, tasks and rewards. The English
 * is in the record; {@code keyBase} ({@code quest.frontier.farmer.seed_hunting}) lets the client look for a
 * translation of each text ({@code .title}, {@code .subtitle}, {@code .description}, {@code .task.<n>}) and then
 * apply the {@link Markup}. A <em>teaser</em> (a greyed preview) has the title only; one of a collection also its subtitle,
 * the label of the album that says where the piece is found.
 * {@code variant}: the id of the description variant the server chose for this player ("" for the base description);
 * then {@code description} is that variant's English and its key is {@code .variant.<id>.description}.
 * {@code collection}: the quest is part of a collection ({@link dev.carb.frontierquests.api.quest.Quest#collection}); the
 * journal keeps it in the Collections part and does not count it among the quests under way.
 * {@code guide}: for a quest of the guide line ({@link dev.carb.frontierquests.api.quest.Quest#guide}), its place in that line
 * (0, 1, ...), else -1; the journal shows these first, under Information, in that order, read or not.
 * {@code allTasks}: a sequence that shows every task from the start ({@code show_all_tasks}); see {@link #shownTasks}.
 * {@code finale}: the quest's {@code task_mode} is {@code finale} (any order, the last task after the others); its last task
 * stays hidden until its turn, see {@link #shownTasks}.
 * {@code choice}: the choice the quest is one answer of, with its answer ({@link ChoiceInfo}); empty for most quests.
 */
public record QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                        boolean teaser, String title, String subtitle, String description, ItemStack icon,
                        List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together,
                        String variant, boolean collection, int guide, boolean allTasks, boolean finale,
                        Optional<ChoiceInfo> choice, boolean fixed) {
    private static final StreamCodec<RegistryFriendlyByteBuf, List<TaskInfo>> TASKS = TaskInfo.CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<RewardInfo>> REWARDS = RewardInfo.CODEC.apply(ByteBufCodecs.list());

    public static final StreamCodec<RegistryFriendlyByteBuf, QuestInfo> CODEC = StreamCodec.of(
            (buf, q) -> {
                buf.writeUtf(q.id);
                buf.writeUtf(q.keyBase);
                ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8).encode(buf, q.giver);
                int flags = (q.main ? 1 : 0) | (q.found ? 2 : 0) | (q.repeatable ? 4 : 0)
                        | (q.teaser ? 8 : 0) | (q.sequence ? 16 : 0) | (q.together ? 32 : 0) | (q.collection ? 64 : 0) | (q.allTasks ? 128 : 0) | (q.finale ? 256 : 0) | (q.fixed ? 512 : 0);
                buf.writeVarInt(flags);
                buf.writeUtf(q.title, 1024);
                buf.writeUtf(q.subtitle, 1024);
                buf.writeUtf(q.description, 32767);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, q.icon);
                TASKS.encode(buf, q.tasks);
                REWARDS.encode(buf, q.rewards);
                buf.writeUtf(q.hud, 256);
                buf.writeUtf(q.variant, 256);
                buf.writeVarInt(q.guide + 1);
                ChoiceInfo.OPTIONAL_CODEC.encode(buf, q.choice);
            },
            buf -> {
                String id = buf.readUtf();
                String keyBase = buf.readUtf();
                Optional<String> giver = ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8).decode(buf);
                int flags = buf.readVarInt();
                return new QuestInfo(id, keyBase, giver, (flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0, (flags & 8) != 0,
                        buf.readUtf(1024), buf.readUtf(1024), buf.readUtf(32767), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf),
                        TASKS.decode(buf), REWARDS.decode(buf), (flags & 16) != 0, buf.readUtf(256), (flags & 32) != 0,
                        buf.readUtf(256), (flags & 64) != 0, buf.readVarInt() - 1, (flags & 128) != 0, (flags & 256) != 0,
                        ChoiceInfo.OPTIONAL_CODEC.decode(buf), (flags & 512) != 0);
            });

    /** A page that is no answer of a choice. */
    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together,
                     String variant, boolean collection, int guide, boolean allTasks, boolean finale) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, sequence, hud,
                together, variant, collection, guide, allTasks, finale, Optional.empty(), false);
    }

    /** A page with a choice, not fixed on the HUD. */
    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together,
                     String variant, boolean collection, int guide, boolean allTasks, boolean finale,
                     Optional<ChoiceInfo> choice) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, sequence, hud,
                together, variant, collection, guide, allTasks, finale, choice, false);
    }

    /** The same page, pinned to the HUD for good ({@code pin: always}): it has no unpin button. */
    public QuestInfo withFixed(boolean on) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, guide, allTasks, finale, choice, on);
    }

    /** The same page, as one answer of this choice. */
    public QuestInfo withChoice(Optional<ChoiceInfo> of) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, guide, allTasks, finale, of, fixed);
    }

    /** A page that does not say whether a sequence shows all its tasks (it does not: {@code allTasks} false). */
    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together,
                     String variant, boolean collection, int guide) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, sequence, hud,
                together, variant, collection, guide, false, false);
    }

    /** A page with the base description (no variant). */
    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, sequence, hud,
                together, "", false, -1);
    }

    public QuestInfo withTasks(List<TaskInfo> tasks) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, guide, allTasks, finale, choice, fixed);
    }

    /** The same page, marked as part of a collection or not. */
    public QuestInfo withCollection(boolean inCollection) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, inCollection, guide, allTasks, finale, choice, fixed);
    }

    /** The same page with its place in the guide line (-1: not a guide quest). */
    public QuestInfo withGuide(int place) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, place, allTasks, finale, choice, fixed);
    }

    /** Whether the quest belongs to the guide line, shown first in the journal. */
    public boolean isGuide() {
        return guide >= 0;
    }

    /** A page with a variant's description, not part of a collection. */
    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together,
                     String variant) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, sequence, hud,
                together, variant, false, -1);
    }

    /** This page with the description of a variant instead. */
    public QuestInfo withVariant(String variantId, String variantDescription) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, variantDescription, icon, tasks,
                rewards, sequence, hud, together, variantId, collection, guide, allTasks, finale, choice, fixed);
    }

    /** Kept for existing callers that build a display page without sequencing metadata. */
    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, false, "", false, "", false, -1);
    }

    /** The same page, saying whether its sequence shows every task from the start ({@code show_all_tasks}). */
    public QuestInfo withAllTasks(boolean all) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, guide, all, finale, choice, fixed);
    }

    /** The same page, saying whether its last task waits for the others ({@code task_mode: finale}). */
    public QuestInfo withFinale(boolean last) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, guide, allTasks, last, choice, fixed);
    }

    /**
     * How many tasks, from the first, the player may read now. All of them, except in a sequence not finished
     * yet: there the tasks done and the
     * current one, so that the next ones (the answer of the NPC just asked, the place still to find) appear only at their
     * turn; a task reached once stays readable when its progress goes down again (items given away). A sequence with
     * {@code show_all_tasks} shows them all. A {@code finale} quest shows every task but the last until the others are
     * done (or the last has started), so the last one does not give away where the quest ends. Every view of the
     * tasks (journal page, search, item tooltips, the quest shared
     * in chat) reads only these; the pinned list already shows only the current task of a sequence.
     */
    public int shownTasks(QuestDyn dyn) {
        if (dyn.status() == dev.carb.frontierquests.api.quest.QuestStatus.COMPLETED)
            return tasks.size();
        if (finale && !sequence) {
            int last = tasks.size() - 1;
            if (last <= 0 || dyn.progress(last) > 0)
                return tasks.size();
            for (int i = 0; i < last; i++)
                if (dyn.progress(i) < tasks.get(i).target())
                    return last;
            return tasks.size();
        }
        if (!sequence || allTasks)
            return tasks.size();
        int shown = 0;
        for (int i = 0; i < tasks.size(); i++) {
            if (dyn.progress(i) > 0)
                shown = i + 1;
        }
        for (int i = 0; i < tasks.size(); i++)
            if (dyn.progress(i) < tasks.get(i).target())
                return Math.max(shown, i + 1);
        return tasks.size();
    }

    /** The icon to draw: the quest's own, or paper. */
    public ItemStack iconOrDefault() {
        return icon.isEmpty() ? new ItemStack(Items.PAPER) : icon;
    }

    public Component titleText(Markup.Context ctx) {
        return Markup.parse(Texts.translate(dev.carb.frontierquests.quest.QuestText.field(keyBase, dev.carb.frontierquests.quest.QuestText.FIELD_TITLE), title), ctx);
    }

    /** The very short text of the pinned list, or empty (then the pinned list shows the tasks). */
    public Component hudText(Markup.Context ctx) {
        return Markup.parse(Texts.translate(dev.carb.frontierquests.quest.QuestText.field(keyBase, dev.carb.frontierquests.quest.QuestText.FIELD_HUD), hud), ctx);
    }

    public Component subtitleText(Markup.Context ctx) {
        return Markup.parse(Texts.translate(dev.carb.frontierquests.quest.QuestText.field(keyBase, dev.carb.frontierquests.quest.QuestText.FIELD_SUBTITLE), subtitle), ctx);
    }

    public Component descriptionText(Markup.Context ctx) {
        String key = variant.isEmpty()
                ? dev.carb.frontierquests.quest.QuestText.field(keyBase, dev.carb.frontierquests.quest.QuestText.FIELD_DESCRIPTION)
                : dev.carb.frontierquests.quest.QuestText.variantDescriptionKey(keyBase, variant);
        return Markup.parse(Texts.translate(key, description), ctx);
    }

    public Component taskLabel(int index, Markup.Context ctx) {
        return tasks.get(index).label(keyBase, index, ctx);
    }

    /** Whether the player may drop it from the journal once it is active (optional, not given by an event). */
    public boolean abandonable() {
        return !main && !found && !fixed;
    }

    /**
     * Whether the player may drop it, with what changes for him: not a mission of the story ({@link QuestDyn#mission},
     * which is the {@code main} field without a story file), not found, not fixed. With a story file a side quest with
     * {@code main} goes too.
     */
    public boolean abandonable(QuestDyn dyn) {
        return !dyn.mission() && !found && !fixed;
    }

    /** The unfinished checkmark button target, respecting ordered quests. */
    public int availableCheckmark(QuestDyn dyn) {
        if (teaser || dyn.status() != dev.carb.frontierquests.api.quest.QuestStatus.ACTIVE)
            return -1;
        if (sequence) {
            for (int i = 0; i < tasks.size(); i++)
                if (dyn.progress(i) < tasks.get(i).target())
                    return tasks.get(i).kind() == TaskInfo.Kind.CHECKMARK ? i : -1;
            return -1;
        }
        for (int i = 0; i < tasks.size(); i++)
            if (tasks.get(i).kind() == TaskInfo.Kind.CHECKMARK && dyn.progress(i) < tasks.get(i).target())
                return i;
        return -1;
    }
}
