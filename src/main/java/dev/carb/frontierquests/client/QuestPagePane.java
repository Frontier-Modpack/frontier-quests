package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.client.QuestPageLinks;
import dev.carb.frontierquests.api.client.ui.Rows;
import dev.carb.frontierquests.api.client.ui.ScrollList;
import dev.carb.frontierquests.net.JournalActionPackets;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import dev.carb.frontierquests.api.view.QuestDyn;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.OfferChoices;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.RewardInfo;
import dev.carb.frontierquests.api.view.TaskInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.Objects;
import org.jetbrains.annotations.Nullable;

/**
 * The page of one quest in a scrolling rectangle: icon and title, subtitle, status, description (with the
 * markup), tasks with their progress, rewards with icons. The journal's right column is one, and Frontier Core's
 * NPC window can use the same class for its quest pages, so a quest reads the same everywhere. Clicks on an
 * {@code <item>} open the recipe viewer; a quest link calls {@code onQuest} with the quest id.
 */
@org.jetbrains.annotations.ApiStatus.Internal
public final class QuestPagePane implements dev.carb.frontierquests.api.client.ui.QuestPane {
    private final ScrollList list;
    private final @Nullable Consumer<String> onQuest;
    private @Nullable QuestView shown;
    private boolean snapshot;
    private List<JournalActionPackets.Entry> actions = List.of();
    private boolean giverKnown;
    private @Nullable IntConsumer onCheckmark;
    /** The answers of the choice shown ({@link #showChoice}); empty for a quest. */
    private List<OfferChoices.Group> choice = List.of();
    private @Nullable Consumer<String> onAnswer;

    public QuestPagePane(int x, int y, int w, int h, @Nullable Consumer<String> onQuest) {
        this.list = new ScrollList(x, y, w, h);
        this.onQuest = onQuest;
    }

    /** Shared pages show a fixed progress snapshot, without the recipient's repeat timer. */
    public void setSnapshot(boolean snapshot) {
        this.snapshot = snapshot;
    }

    /** In the giver's own window the status lines leave the giver out: the NPC is already talking. */
    public void setGiverKnown(boolean giverKnown) {
        this.giverKnown = giverKnown;
    }

    /** Lets the player tick a checkmark task by clicking its box; the callback gets the task index. */
    public void setOnCheckmark(@Nullable IntConsumer onCheckmark) {
        this.onCheckmark = onCheckmark;
    }

    public void setBounds(int x, int y, int w, int h) {
        boolean resized = w != list.width();
        list.setBounds(x, y, w, h);
        if (resized)
            rebuild(false); // the text wraps to the width
    }

    /** Shows a quest (or nothing); the scroll goes back to the top only if it is another quest than before. */
    public void show(@Nullable QuestView view) {
        boolean same = view != null && shown != null && shown.id().equals(view.id());
        shown = view;
        choice = List.of();
        onAnswer = null;
        rebuild(!same);
    }

    /**
     * Shows a choice offered as one: its page, the dilemma, then its answers, each a link that gives
     * the quest's id to {@code onAnswer} (the giver's window accepts it). The journal shows only those of a giver with no NPC.
     */
    @Override
    public void showChoice(OfferChoices.Group group, Consumer<String> onAnswer) {
        QuestView view = group.page();
        boolean same = shown != null && shown.id().equals(view.id());
        shown = view;
        choice = List.of(group);
        this.onAnswer = onAnswer;
        rebuild(!same);
    }

    /** Server-supplied actions, displayed only by the personal journal. */
    public void setActions(List<JournalActionPackets.Entry> actions) {
        this.actions = List.copyOf(actions);
        rebuild(false);
    }

    public ScrollList list() {
        return list;
    }

    public void render(GuiGraphics g, int mx, int my) {
        list.render(g, mx, my);
    }

    public boolean mouseClicked(double mx, double my, int button) {
        return list.mouseClicked(mx, my, button);
    }

    public boolean mouseScrolled(double mx, double my, double delta) {
        return list.mouseScrolled(mx, my, delta);
    }

    /** The badge of a shared quest, done all together. */
    private static final ResourceLocation TOGETHER_SPRITE = ResourceLocation.fromNamespaceAndPath("frontier_quests", "journal/together");

    private void rebuild(boolean resetScroll) {
        Font font = Minecraft.getInstance().font;
        List<ScrollList.Row> rows = new ArrayList<>();
        if (shown != null)
            build(font, shown, list.width(), rows);
        list.setRows(rows, resetScroll);
    }

    private void build(Font font, QuestView view, int w, List<ScrollList.Row> rows) {
        QuestInfo info = view.info();
        QuestDyn dyn = view.dyn();
        var ctx = ClientJournal.PAGE_CONTEXT;
        int inner = w - 8;

        MutableComponent title = Component.empty().append(info.titleText(ctx));
        boolean mission = dyn.mission();     // a mission of the story; the main field without a story file
        if (mission)
            title = Component.literal("★ ").append(title);
        title.withStyle(mission ? ChatFormatting.GOLD : ChatFormatting.WHITE, ChatFormatting.BOLD);
        rows.add(new TitleRow(font, info.iconOrDefault(), font.split(title, Math.max(20, inner - 22))));
        if (!info.subtitle().isEmpty())
            rows.addAll(Rows.wrap(font, Component.empty().append(info.subtitleText(ctx)).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), inner, 4, onQuest));
        if (info.together()) { // a shared quest: a word to do it all together, and who is missing
            rows.addAll(Rows.wrapWithSprite(font, TOGETHER_SPRITE, Component.translatable("frontier_quests.gui.together")
                    .withStyle(ChatFormatting.AQUA), inner, 4, onQuest));
            if (!dyn.waiting().isEmpty())
                rows.addAll(Rows.wrap(font, Component.translatable("frontier_quests.gui.together.waiting",
                        String.join(", ", dyn.waiting())).withStyle(ChatFormatting.YELLOW), inner, 4, onQuest));
        }
        if (!dyn.contributors().isEmpty())
            rows.addAll(Rows.wrap(font, Component.literal(String.join(", ", dyn.contributors()))
                    .withStyle(ChatFormatting.GRAY), inner, 4, onQuest));
        rows.add(Rows.spacer(3));
        rows.addAll(Rows.wrap(font, snapshot && dyn.status() == QuestStatus.COMPLETED
                ? Component.translatable("frontier_quests.gui.status.completed").withStyle(ChatFormatting.GREEN)
                : status(info, dyn, giverKnown), inner, 4, onQuest));
        if (dyn.behind())
            rows.addAll(Rows.wrap(font, Component.translatable("frontier_quests.gui.join.behind")
                    .withStyle(ChatFormatting.GOLD), inner, 4, onQuest));
        if (info.collection() && !snapshot && dyn.status() == QuestStatus.COMPLETED)   // a piece on the shelf: its keeper's curiosity
            rows.addAll(CollectionShelves.factRows(font, view, w));
        if (info.collection() && !snapshot && info.teaser())   // a piece still missing: where its keeper says to look
            rows.addAll(CollectionShelves.hintRows(font, view, w));

        if (info.teaser())
            return;
        if (!info.description().isEmpty()) {
            rows.add(Rows.spacer(4));
            rows.addAll(IllustratedText.rows(font, info.descriptionText(ctx), inner, 4, onQuest));
        }
        for (OfferChoices.Group group : choice) {
            rows.add(Rows.spacer(3));
            rows.add(Rows.header(Component.translatable("frontier_quests.gui.answers"), Rows.GOLD, null, null));
            for (QuestView answer : group.answers()) {
                Component label = answer.info().choice().map(c -> c.labelText(ctx)).orElse(answer.info().titleText(ctx));
                Consumer<String> pick = Objects.requireNonNull(onAnswer);
                rows.add(Rows.link(font, label, inner, () -> pick.accept(answer.id())));
            }
        }
        if (!snapshot) { // links other mods add (asked once per layout, not per frame)
            List<QuestPageLinks.Link> links = QuestPageLinks.of(info.id(), dyn.status());
            if (!links.isEmpty())
                rows.add(Rows.spacer(3));
            for (QuestPageLinks.Link link : links)
                rows.add(Rows.link(font, link.label(), inner, link.action()));
        }
        if (!snapshot && !actions.isEmpty()) {
            rows.add(Rows.spacer(3));
            rows.add(Rows.header(Component.translatable("frontier_quests.gui.actions"), Rows.GOLD, null, null));
            for (var entry : actions) {
                var action = entry.action();
                if (action.enabled())
                    rows.add(Rows.link(font, action.label(), inner, () ->
                            PacketDistributor.sendToServer(
                                    new JournalActionPackets.Click(info.id(), entry.provider(), action.id()))));
                else
                    rows.addAll(Rows.wrap(font, action.label().copy().withStyle(ChatFormatting.GRAY), inner, 4, null));
                if (!action.explanation().getString().isEmpty())
                    rows.addAll(Rows.wrap(font, action.explanation().copy().withStyle(ChatFormatting.GRAY), inner, 4, null));
            }
        }
        if (!info.tasks().isEmpty()) {
            rows.add(Rows.spacer(3));
            rows.add(Rows.header(Component.translatable("frontier_quests.gui.tasks"), Rows.GOLD, null, null));
            int tickable = snapshot || onCheckmark == null ? -1 : info.availableCheckmark(dyn);
            int shown = info.shownTasks(dyn);   // a sequence keeps its next tasks for their turn
            for (int i = 0; i < shown; i++) {
                final int index = i;
                TaskInfo task = info.tasks().get(i);
                if (dyn.status() == QuestStatus.ACTIVE)
                    gathered(font, info, dyn, i, shown, w, onQuest, rows);
                long have = dyn.status() == QuestStatus.ACTIVE ? CarriedProgress.shown(task, dyn.progress(i)) : dyn.progress(i);
                boolean inHand = dyn.status() == QuestStatus.ACTIVE && CarriedProgress.inHand(task, dyn.progress(i));
                boolean done = dyn.status() == QuestStatus.COMPLETED || have >= task.target() && !inHand;
                String progress = task.showsCount() && dyn.status() == QuestStatus.ACTIVE
                        ? Texts.number(Math.min(have, task.target())) + " / " + Texts.number(task.target()) : null;
                // the item's icon goes before its name in the text; a title that does not name it gets it in front
                Component label = info.taskLabel(i, ctx);
                ItemStack icon = Markup.hasIcon(label) ? ItemStack.EMPTY : task.icon();
                rows.add(Rows.task(font, done, label, icon, task.iconName().orElse(null), progress, inHand ? IN_HAND : hint(task), w, onQuest, i == tickable ? () -> onCheckmark.accept(index) : null));
                boolean named = Markup.hasIcon(label);
                if (!done && !inHand && !named)        // the words do not name the item: its exact name under them
                    task.requiredItem(true).ifPresent(item -> rows.addAll(Rows.wrap(font, counted(item, task.target()), inner, 14, onQuest)));
                if (info.together() && task.pooled() && !done)
                    rows.addAll(Rows.wrapWithSprite(font, TOGETHER_SPRITE, Component.translatable("frontier_quests.gui.pooled")
                            .withStyle(ChatFormatting.AQUA), inner, 14, onQuest));
                var answer = dyn.status() == QuestStatus.ACTIVE ? dyn.answer(i) : null;
                if (answer != null)     // what was answered when asked: there to read again until the quest is done
                    rows.addAll(Rows.wrap(font, answered(answer, ctx), inner, 14, onQuest));
                var needs = dyn.status() == QuestStatus.ACTIVE && !done ? dyn.needs(i) : List.<dev.carb.frontierquests.api.view.QuestNeed>of();
                if (!needs.isEmpty()) {     // what the site's crate still asks for, read from afar
                    rows.addAll(Rows.wrap(font, Component.translatable("frontier_quests.gui.site_bring")
                            .withStyle(ChatFormatting.GRAY), inner, 14, onQuest));
                    for (var need : needs)
                        rows.addAll(Rows.wrap(font, needed(need), inner, 18, onQuest));
                }
            }
        }
        List<RewardInfo> rewards = info.rewards();
        if (!rewards.isEmpty()) {
            rows.add(Rows.spacer(3));
            rows.add(Rows.header(Component.translatable("frontier_quests.gui.rewards"), Rows.GOLD, null, null));
            List<ItemStack> stacks = new ArrayList<>();
            for (RewardInfo reward : rewards)
                if (reward.isItem())
                    stacks.add(reward.stack());
            int per = Rows.iconsPerRow(w);
            for (int i = 0; i < stacks.size(); i += per)
                rows.add(Rows.icons(stacks.subList(i, Math.min(stacks.size(), i + per))));
            for (RewardInfo reward : rewards)
                if (!reward.isItem())
                    rows.addAll(Rows.wrap(font, Component.literal("+ ").append(reward.text()), inner, 4, null));
        }
        rows.add(Rows.spacer(4));
    }

    private static final Component IN_HAND = Component.translatable("frontier_quests.gui.hint.in_hand").withStyle(ChatFormatting.GREEN);

    /**
     * Before the first of several deliveries to the same giver, a line of its own that is ticked once the player has all
     * the things with him: having them and handing them over are two steps. Shared goals and tasks still to come are left out.
     */
    private static void gathered(Font font, QuestInfo info, QuestDyn dyn, int first, int shown, int w,
                                 @Nullable Consumer<String> onQuest, List<ScrollList.Row> rows) {
        TaskInfo task = info.tasks().get(first);
        if (info.sequence() || !toBring(task))
            return;
        int all = 0, had = 0;
        for (int i = 0; i < shown; i++) {
            TaskInfo other = info.tasks().get(i);
            if (!toBring(other) || !other.npc().equals(task.npc()) || !other.orNpc().equals(task.orNpc()))
                continue;
            if (i < first)
                return;
            all++;
            if (CarriedProgress.shown(other, dyn.progress(i)) >= other.target())
                had++;
        }
        if (all > 1)
            rows.add(Rows.task(font, had == all, Component.translatable("frontier_quests.gui.gathered", task.eitherNpc(ClientJournal::npc)),
                    ItemStack.EMPTY, null, had + " / " + all, null, w, onQuest, null));
    }

    private static boolean toBring(TaskInfo task) {
        return task.kind() == TaskInfo.Kind.DELIVER && !task.pooled() && task.match().isPresent();
    }

    /** «Name: “...”» in grey italics; the line's markup (bold, zone links) is read as in chat and the dialogue window. */
    private static Component answered(dev.carb.frontierquests.api.view.QuestAnswer answer, Markup.Context ctx) {
        return Component.empty().append(answer.who().copy().withStyle(style -> style.withColor(Markup.NPC_COLOR))).append(": ")
                .append(Component.literal("“").append(Markup.parse(answer.line().getString(), ctx)).append("”"))
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
    }

    /** «[icon] Oak Planks ×12»: the name in the item's colour (hover shows it, a click its recipes), the count in gold. */
    private static Component needed(dev.carb.frontierquests.api.view.QuestNeed need) {
        ItemStack stack = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(need.item()));
        return counted(Markup.itemName(stack, 1, true), need.count());
    }

    private static Component counted(Component item, long count) {
        return Component.empty().append(item)
                .append(Component.literal(" ×" + Texts.number(count)).withStyle(style -> style.withColor(Rows.GOLD)));
    }

    @Nullable
    private static Component hint(TaskInfo task) {
        return switch (task.mode()) {
            case TAKEN -> Component.translatable("frontier_quests.gui.hint.taken", task.eitherNpc(ClientJournal::npc));
            case SHOWN -> Component.translatable("frontier_quests.gui.hint.shown", task.eitherNpc(ClientJournal::npc));
            default -> null;
        };
    }

    /** "Active, given by Alden", "Available again in 12 min"... */
    private static Component status(QuestInfo info, QuestDyn dyn, boolean giverKnown) {
        if (info.teaser() && info.found() && dyn.status() == QuestStatus.LOCKED)   // a missing piece of the album
            return Component.translatable("frontier_quests.gui.status.not_found").withStyle(ChatFormatting.DARK_GRAY);
        if (info.collection() && !info.teaser()) {   // the Album: nobody gives a page, it is shown to its keeper
            Component album = albumStatus(info, dyn);
            if (album != null)
                return album;
        }
        Component giver = giverKnown || info.giver().filter(ClientJournal::isNobody).isPresent() ? null : info.giver().map(ClientJournal::npc).orElse(null);
        return switch (dyn.status()) {
            case ACTIVE -> withDeadline(dyn, giver == null ? Component.translatable("frontier_quests.gui.status.active").withStyle(ChatFormatting.GREEN)
                    : Component.translatable("frontier_quests.gui.status.active_from", giver).withStyle(ChatFormatting.GREEN));
            case OFFERED -> dyn.joinable()
                    ? Component.translatable("frontier_quests.gui.join.taken_by", String.join(", ", dyn.takenBy())).withStyle(ChatFormatting.YELLOW)
                    : giver == null ? Component.translatable("frontier_quests.gui.status.offered").withStyle(ChatFormatting.YELLOW)
                    : Component.translatable("frontier_quests.gui.status.offered_by", giver).withStyle(ChatFormatting.YELLOW);
            case COMPLETED -> completed(info, dyn, giver);
            case LOCKED -> giver == null ? Component.translatable("frontier_quests.gui.status.locked").withStyle(ChatFormatting.DARK_GRAY)
                    : Component.translatable("frontier_quests.gui.status.locked_from", giver).withStyle(ChatFormatting.DARK_GRAY);
        };
    }

    /**
     * The status of a page of the Album: "Full: show the album to Alden", "Shown to Alden", "Collected for
     * Alden", or the same without a name when no NPC keeps it; of a piece found and not yet in its place:
     * "Found"; null for the rest (a piece in its place).
     */
    @org.jetbrains.annotations.Nullable
    private static Component albumStatus(QuestInfo info, QuestDyn dyn) {
        var page = ClientJournal.album().page(info.id());
        if (page != null) {
            if (ClientJournal.isNobody(page.giver()))   // nobody to show it to
                return Component.translatable("frontier_quests.gui.album.status." + (page.full() ? "full" : page.shown() ? "shown" : "open") + ".nobody")
                        .withStyle(page.full() ? ChatFormatting.GOLD : ChatFormatting.GREEN);
            Component keeper = ClientJournal.npc(page.giver());
            if (page.full())
                return Component.translatable("frontier_quests.gui.album.status.full", keeper).withStyle(ChatFormatting.GOLD);
            if (page.shown())
                return Component.translatable("frontier_quests.gui.album.status.shown", keeper).withStyle(ChatFormatting.GREEN);
            return Component.translatable("frontier_quests.gui.album.status.open", keeper).withStyle(ChatFormatting.GREEN);
        }
        return dyn.status() == QuestStatus.ACTIVE
                ? Component.translatable("frontier_quests.gui.album.status.found").withStyle(ChatFormatting.GREEN) : null;
    }

    /** "Active · due tomorrow": the last day of a quest with a deadline, counted on the client's own clock. */
    private static Component withDeadline(QuestDyn dyn, Component status) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (dyn.lastDay() < 0 || level == null)
            return status;
        long left = dyn.lastDay() - Math.floorDiv(level.getDayTime(), 24000L);
        Component due = left <= 0 ? Component.translatable("frontier_quests.gui.status.due_today")
                : left == 1 ? Component.translatable("frontier_quests.gui.status.due_tomorrow")
                : Component.translatable("frontier_quests.gui.status.due_in", left);
        return Component.empty().append(status).append(Component.literal(" · "))
                .append(due.copy().withStyle(left <= 1 ? ChatFormatting.RED : ChatFormatting.GOLD));
    }

    private static Component completed(QuestInfo info, QuestDyn dyn, @Nullable Component giver) {
        Component done = Component.translatable("frontier_quests.gui.status.completed").withStyle(ChatFormatting.GREEN);
        if (!info.repeatable() || dyn.repeatWait() == QuestDyn.NEVER)
            return done;
        long left = ClientJournal.waitLeft(info.id());
        Component again = left > 0
                ? Component.translatable("frontier_quests.gui.status.again_in", duration(left))
                : giver == null ? Component.translatable("frontier_quests.gui.status.again_now")
                : Component.translatable("frontier_quests.gui.status.again_ask", giver);
        return Component.empty().append(done).append(Component.literal(" ")).append(again.copy().withStyle(ChatFormatting.YELLOW));
    }

    /** Ticks as real time: "45 s", "12 min", "1 h 5 min". */
    public static String duration(long ticks) {
        long seconds = Math.max(1, ticks / 20);
        if (seconds < 60)
            return seconds + " s";
        long minutes = (seconds + 59) / 60;
        if (minutes < 60)
            return minutes + " min";
        return (minutes / 60) + " h " + (minutes % 60) + " min";
    }

    /** Icon at the left, the title wrapped beside it. */
    private static final class TitleRow implements ScrollList.Row {
        private final ItemStack icon;
        private final List<FormattedCharSequence> lines;
        private final List<List<Rows.Glyph>> glyphs;

        TitleRow(Font font, ItemStack icon, List<FormattedCharSequence> lines) {
            this.icon = icon;
            this.lines = lines;
            this.glyphs = lines.stream().map(line -> Rows.glyphs(font, line)).toList();
        }

        @Override
        public int height() {
            return Math.max(20, lines.size() * Rows.LINE + 4);
        }

        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
            g.renderItem(icon, x + 3, y + 2);
            if (hovered && !icon.isEmpty() && mx >= x + 3 && mx < x + 19 && my >= y + 2 && my < y + 18)
                ScrollList.tooltip(icon, mx, my);
            int ty = y + (height() - lines.size() * Rows.LINE) / 2;
            for (int i = 0; i < lines.size(); i++) {
                g.drawString(font, lines.get(i), x + 24, ty + i * Rows.LINE, 0xFFFFFFFF, false);
                for (Rows.Glyph glyph : glyphs.get(i))
                    Rows.drawIcon(g, glyph.stack(), x + 25 + glyph.x(), ty + i * Rows.LINE);
                if (hovered && mx >= x + 24 && my >= ty + i * Rows.LINE && my < ty + (i + 1) * Rows.LINE) {
                    var style = font.getSplitter().componentStyleAtWidth(lines.get(i), mx - x - 24);
                    if (style != null)
                        ScrollList.hoverEffect(style, mx, my);
                }
            }
        }
    }
}
