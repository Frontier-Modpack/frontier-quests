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

    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together,
                     String variant, boolean collection, int guide, boolean allTasks, boolean finale) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, sequence, hud,
                together, variant, collection, guide, allTasks, finale, Optional.empty(), false);
    }

    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together,
                     String variant, boolean collection, int guide, boolean allTasks, boolean finale,
                     Optional<ChoiceInfo> choice) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, sequence, hud,
                together, variant, collection, guide, allTasks, finale, choice, false);
    }

    public QuestInfo withFixed(boolean on) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, guide, allTasks, finale, choice, on);
    }

    public QuestInfo withChoice(Optional<ChoiceInfo> of) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, guide, allTasks, finale, of, fixed);
    }

    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together,
                     String variant, boolean collection, int guide) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, sequence, hud,
                together, variant, collection, guide, false, false);
    }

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

    public QuestInfo withCollection(boolean inCollection) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, inCollection, guide, allTasks, finale, choice, fixed);
    }

    public QuestInfo withGuide(int place) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, place, allTasks, finale, choice, fixed);
    }

    public boolean isGuide() {
        return guide >= 0;
    }

    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards, boolean sequence, String hud, boolean together,
                     String variant) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, sequence, hud,
                together, variant, false, -1);
    }

    public QuestInfo withVariant(String variantId, String variantDescription) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, variantDescription, icon, tasks,
                rewards, sequence, hud, together, variantId, collection, guide, allTasks, finale, choice, fixed);
    }

    public QuestInfo(String id, String keyBase, Optional<String> giver, boolean main, boolean found, boolean repeatable,
                     boolean teaser, String title, String subtitle, String description, ItemStack icon,
                     List<TaskInfo> tasks, List<RewardInfo> rewards) {
        this(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks, rewards, false, "", false, "", false, -1);
    }

    public QuestInfo withAllTasks(boolean all) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, guide, all, finale, choice, fixed);
    }

    public QuestInfo withFinale(boolean last) {
        return new QuestInfo(id, keyBase, giver, main, found, repeatable, teaser, title, subtitle, description, icon, tasks,
                rewards, sequence, hud, together, variant, collection, guide, allTasks, last, choice, fixed);
    }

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

    public ItemStack iconOrDefault() {
        return icon.isEmpty() ? new ItemStack(Items.PAPER) : icon;
    }

    public Component titleText(Markup.Context ctx) {
        return Markup.parse(Texts.translate(dev.carb.frontierquests.quest.QuestText.field(keyBase, dev.carb.frontierquests.quest.QuestText.FIELD_TITLE), title), ctx);
    }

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

    public boolean abandonable() {
        return !main && !found && !fixed;
    }

    public boolean abandonable(QuestDyn dyn) {
        return !dyn.mission() && !found && !fixed;
    }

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
