package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.HudLayout;
import dev.carb.frontierquests.api.client.ui.Rows;
import dev.carb.frontierquests.api.client.ui.ScaledScreen;
import dev.carb.frontierquests.config.QuestsConfig;
import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.text.Texts;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.TaskInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import dev.carb.frontierquests.api.text.Markup;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The pinned quests on the screen, under a "Journal" heading with the keys that open the journal and hide the list:
 * up to five, each a title and only what is left to do now (the current task of a
 * sequence, the unfinished ones otherwise) in a few words, with the item's icon and how many are still missing. With
 * nothing pinned the first mission under way is pinned
 * ({@link #pinFirstMission}); without one only the heading shows. The HUD key hides the list and leaves the same
 * heading. Hidden with F1, with F3 (the debug screen), with the HUD key and while a screen is open, except beside the
 * screens with slots (a chest, the inventory), where it stands at the bottom left if there is room
 * ({@link #beside}). The lines are laid out when the journal
 * (or the language)
 * changes and only drawn after that, so a frame does no text work beyond drawing.
 */
public final class QuestHud {
    private static final int WIDTH = 120;
    private static final int TITLE_LINE = 8;
    private static final int TASK_LINE = 8;
    /** Text sizes relative to the normal GUI font, before the configurable overall HUD scale. */
    private static final float TITLE_SCALE = 0.8f;
    private static final float TASK_SCALE = 0.7f;
    private static final float ICON_SCALE = 0.8f;
    /** Empty space kept between the last line and the bottom of the screen (GUI pixels). */
    private static final int BOTTOM_MARGIN = 4;
    /** Beside a screen: the space kept around the list, the height of the recipe viewer's buttons in the corner. */
    private static final int SIDE_GAP = 4, CORNER_BUTTONS = 26;
    /** Beside a screen: below this scale the list cannot be read; at most this share of the height, the rest is the viewer's. */
    private static final float SMALLEST_BESIDE = 0.55f, SHARE_BESIDE = 0.6f;

    private static final int ICON = 9;
    /** Height of the "Journal" heading with its keys. */
    private static final int HEADER = TITLE_LINE + 3;

    /** At the end of a delivery's line when the player has it all with him. */
    private static final String TO_HAND_OVER = "▸";

    /**
     * One thing to do: its few words, the item drawn in front (or empty), "×12" still missing (or ""); {@code sub}: a
     * material still to bring to a site, set in under its task.
     */
    private record TaskLine(FormattedCharSequence text, ItemStack icon, String missing, boolean ready, boolean sub) {
        TaskLine(FormattedCharSequence text, ItemStack icon, String missing, boolean ready) {
            this(text, icon, missing, ready, false);
        }
    }

    /** At most this many lines of a site's materials under its task; past it, the last one says how many more. */
    private static final int NEEDS_SHOWN = 3;
    private static final int SUB_INDENT = 5;

    private record Block(FormattedCharSequence title, int titleColor, List<TaskLine> tasks) {
        int height() {
            return TITLE_LINE + tasks.size() * TASK_LINE + 3;
        }
    }

    private static List<Block> blocks = List.of();
    private static int builtVersion = -1;
    private static String builtLanguage = "";
    /** What the pinned delivery tasks showed as carried when the lines were laid out; rechecked every few ticks. */
    private static long builtCarry;
    private static int carryCheckedAt = -1;
    /** The journal version for which the pins were last looked at, so an empty list asks only once. */
    private static int pinsCheckedAt = -1;

    private QuestHud() {}

    /** Forces a re-layout at the next frame. */
    public static void invalidate() {
        builtVersion = -1;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || mc.player == null)
            return;
        boolean open = QuestsConfig.HUD_VISIBLE.get();
        if (!open && QuestsClient.TOGGLE_HUD.isUnbound())
            return;
        if (open)
            refresh(mc);
        // the list's size times its text size in GUI Scale steps; never wider than the screen
        float scale = Math.min(QuestsConfig.HUD_SCALE.get().floatValue() * ScaledScreen.factor(QuestsConfig.hudTextSize()),
                (g.guiWidth() - 8f) / (WIDTH + 6));
        boolean right = QuestsConfig.HUD_SIDE.get() == QuestsConfig.HudSide.RIGHT;
        float x = right ? g.guiWidth() - (WIDTH + 6) * scale : 4;
        float y = 4 + (right ? topOffset() + effectsHeight(mc) : 0);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        header(g, mc.font, open, true);
        if (open)   // the rows that fit between the top edge and the bottom of the screen, in the scaled space
            list(g, mc.font, (g.guiHeight() - BOTTOM_MARGIN - y) / scale);
        g.pose().popPose();
    }

    /** Where the list stands beside a screen with slots: its corner, its scale and its height before scaling. */
    private record Place(float x, float y, float scale, int height) {}

    /** Draws the list beside a screen with slots, under its slots and tooltips. */
    static void renderBeside(GuiGraphics g, AbstractContainerScreen<?> screen) {
        Place place = beside(screen);
        if (place == null)
            return;
        Font font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(place.x(), place.y(), 0);
        g.pose().scale(place.scale(), place.scale(), 1f);
        header(g, font, true, false);      // the keys do nothing while a screen is open
        list(g, font, place.height());
        g.pose().popPose();
    }

    /** The part of an open screen the list takes, or null: a recipe viewer keeps its own lists out of there. */
    static Rect2i area(Screen open) {
        if (!(open instanceof AbstractContainerScreen<?> screen))
            return null;
        Place place = beside(screen);
        if (place == null)
            return null;
        int left = (int) Math.floor(place.x() - 2 * place.scale()), top = (int) Math.floor(place.y() - place.scale());
        return new Rect2i(left, top, (int) Math.ceil((WIDTH + 4) * place.scale()) + 1,
                (int) Math.ceil(place.height() * place.scale()) + 1);
    }

    /**
     * Room for the list at the left of a screen, up from the bottom: clear of the screen itself, of what the recipe viewer
     * knows to stand beside it and of the viewer's buttons in the corner. It is drawn smaller when the room is narrow;
     * null when it would be too small to read, or when there is nothing to list.
     */
    private static Place beside(AbstractContainerScreen<?> screen) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !QuestsConfig.HUD_VISIBLE.get() || !QuestsConfig.HUD_IN_CONTAINERS.get())
            return null;
        if (screen instanceof RecipeUpdateListener book && book.getRecipeBookComponent().isVisible())
            return null;
        refresh(mc);
        if (blocks.isEmpty())
            return null;
        float wanted = QuestsConfig.HUD_SCALE.get().floatValue() * ScaledScreen.factor(QuestsConfig.hudTextSize());
        float scale = Math.min(wanted, (screen.getGuiLeft() - 2 * SIDE_GAP) / (float) (WIDTH + 4));
        if (scale < SMALLEST_BESIDE)
            return null;
        int right = (int) Math.ceil(SIDE_GAP + (WIDTH + 4) * scale);
        int top = SIDE_GAP, bottom = screen.height - CORNER_BUTTONS;
        for (Rect2i taken : RecipeViewer.get().obstacles(screen)) {
            int above = taken.getY() - SIDE_GAP, below = taken.getY() + taken.getHeight() + SIDE_GAP;
            if (taken.getX() >= right || taken.getX() + taken.getWidth() <= 0 || above >= bottom || below <= top)
                continue;
            if (bottom - below >= above - top)      // the larger of the two rooms it leaves
                top = below;
            else
                bottom = above;
        }
        float room = Math.min(bottom - top, screen.height * SHARE_BESIDE) / scale;
        int height = list(null, mc.font, room);
        if (height <= HEADER)
            return null;
        return new Place(SIDE_GAP + 2 * scale, bottom - height * scale, scale, height);
    }

    /** Lays the lines out again when the journal, the language or what the player carries has changed. */
    private static void refresh(Minecraft mc) {
        String language = mc.getLanguageManager().getSelected();
        // picking up or dropping a quest item changes the count without any message from the server
        if (builtVersion == ClientJournal.version() && mc.player.tickCount / 5 != carryCheckedAt) {
            carryCheckedAt = mc.player.tickCount / 5;
            if (carrySignature() != builtCarry)
                invalidate();
        }
        if (builtVersion != ClientJournal.version() || !language.equals(builtLanguage))
            layout(mc.font, language);
        if (pinsCheckedAt != ClientJournal.version()) {
            pinsCheckedAt = ClientJournal.version();
            pinFirstMission();
        }
    }

    /**
     * The list is shown and nothing is pinned: asks the server to pin the first mission under way, in the order of the
     * journal. Only quests already taken: what a giver still has to offer is never shown here.
     */
    private static void pinFirstMission() {
        if (!ClientJournal.pins().isEmpty())
            return;
        for (QuestView view : ClientJournal.quests())
            if (view.dyn().status() == QuestStatus.ACTIVE && view.dyn().mission() && !view.info().teaser() && !view.info().collection()) {
                PacketDistributor.sendToServer(new JournalPackets.Action(JournalPackets.ActionKind.PIN, view.info().id()));
                return;
            }
    }

    /** The pinned quests under the heading, as many as fit in {@code fit}; returns where they end. Without {@code g} it only measures. */
    private static int list(@Nullable GuiGraphics g, Font font, float fit) {
        int row = HEADER;
        for (Block block : blocks) {
            int room = (int) Math.floor(fit - row);
            if (room < TITLE_LINE + 3)
                break;
            // Title, then as many tasks as fit; a block cut short ends the list.
            int shown = Math.max(0, Math.min(block.tasks().size(), (room - TITLE_LINE - 3) / TASK_LINE));
            int height = TITLE_LINE + shown * TASK_LINE + 3;
            if (g != null)
                drawBlock(g, font, block, row, shown, height);
            row += height;
            if (shown < block.tasks().size())
                break;
        }
        return row;
    }

    private static void drawBlock(GuiGraphics g, Font font, Block block, int row, int shown, int height) {
        g.fill(-2, row - 1, WIDTH + 2, row + height - 2, 0x66000000);
        g.pose().pushPose();
        g.pose().translate(0, row, 0);
        g.pose().scale(TITLE_SCALE, TITLE_SCALE, 1f);
        g.drawString(font, block.title(), 0, 0, block.titleColor(), true);
        g.pose().popPose();
        int line = row + TITLE_LINE;
        for (int i = 0; i < shown; i++) {
            drawTask(g, font, block.tasks().get(i), line);
            line += TASK_LINE;
        }
    }

    /** One task line at {@code line}: the item icon, the description, then the tick or what is still missing at the right. */
    private static void drawTask(GuiGraphics g, Font font, TaskLine task, int line) {
        int tx = task.sub() ? 6 + SUB_INDENT : 6;
        if (!task.icon().isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(tx, line - 1, 0);
            g.pose().scale(ICON_SCALE, ICON_SCALE, 1f);
            Rows.drawIcon(g, task.icon(), 0, 0);
            g.pose().popPose();
            tx += ICON;
        }
        // the descriptions of the tasks are drawn smaller than the quest titles (more fits on a line)
        g.pose().pushPose();
        g.pose().translate(tx, line + 1, 0);
        g.pose().scale(TASK_SCALE, TASK_SCALE, 1f);
        g.drawString(font, task.text(), 0, 0, task.ready() ? Rows.GREEN : task.sub() ? 0xFFB8B0A0 : 0xFFE0E0E0, true);
        g.pose().popPose();
        if (task.ready() && task.missing().isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(WIDTH - 9 * TASK_SCALE, line + 1, 0);
            g.pose().scale(TASK_SCALE, TASK_SCALE, 1f);
            Rows.drawCheck(g, 0, 0, true);
            g.pose().popPose();
        } else if (!task.missing().isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(WIDTH - font.width(task.missing()) * TASK_SCALE, line + 1, 0);
            g.pose().scale(TASK_SCALE, TASK_SCALE, 1f);
            g.drawString(font, task.missing(), 0, 0, task.ready() ? Rows.GREEN : 0xFFFFE9A8, true);
            g.pose().popPose();
        }
    }

    /**
     * The heading: "Journal" on the left, and on the right the keys that open the journal and hide the
     * list, as the player has bound them (an unbound key is left out). With the list hidden it stays, the same size and
     * with the same keys in the same place, so the player remembers how to bring it back.
     */
    private static void header(GuiGraphics g, Font font, boolean open, boolean keys) {
        g.fill(-2, -1, WIDTH + 2, HEADER - 2, 0x99000000);
        g.pose().pushPose();
        g.pose().scale(TITLE_SCALE, TITLE_SCALE, 1f);
        g.drawString(font, Component.translatable("frontier_quests.hud.header").withStyle(ChatFormatting.BOLD), 0, 0, Rows.GOLD, true);
        g.pose().popPose();
        if (!keys)
            return;
        Component hide = Component.translatable("frontier_quests.hud.key.hide");
        Component show = Component.translatable("frontier_quests.hud.key.show");
        float room = Math.max(font.width(hide), font.width(show)) * TASK_SCALE;   // the keys do not move when it is toggled
        float left = keyHint(g, font, QuestsClient.TOGGLE_HUD, open ? hide : show, room, WIDTH);
        Component journal = Component.translatable("frontier_quests.hud.key.open");
        keyHint(g, font, QuestsClient.OPEN_JOURNAL, journal, font.width(journal) * TASK_SCALE, left - 4);
    }

    /** A key drawn as a small keycap followed by what it does, in {@code labelW} ending at {@code right}; returns where it starts. */
    private static float keyHint(GuiGraphics g, Font font, KeyMapping key, Component what, float labelW, float right) {
        if (key.isUnbound())
            return right;
        Component cap = key.getTranslatedKeyMessage();
        float capW = font.width(cap) * TASK_SCALE + 4;
        float x = right - labelW;
        g.pose().pushPose();
        g.pose().translate(x, 1, 0);
        g.pose().scale(TASK_SCALE, TASK_SCALE, 1f);
        g.drawString(font, what, 0, 0, 0xFFA8A090, true);
        g.pose().popPose();
        x -= capW + 2;
        g.pose().pushPose();
        g.pose().translate(x, 0, 0);
        int w = Math.round(capW), h = 7;
        g.fill(0, -1, w, h, 0xFF8F8878);           // the keycap's rim
        g.fill(1, 0, w - 1, h - 1, 0xFF3A322A);    // its face
        g.pose().translate(2, 1, 0);
        g.pose().scale(TASK_SCALE, TASK_SCALE, 1f);
        g.drawString(font, cap, 0, 0, 0xFFE6E0D0, false);
        g.pose().popPose();
        return x;
    }

    /**
     * How far below the top edge the list starts: the config value when set, otherwise (right side only, where the
     * minimap sits) below the minimap a map mod reports through {@link HudLayout} (Frontier Map's, from Frontier Core),
     * otherwise at the top.
     */
    private static int topOffset() {
        int configured = QuestsConfig.HUD_TOP_OFFSET.get();
        if (configured >= 0)
            return configured;
        return HudLayout.rightTop();
    }

    /** The potion icons sit in the top right corner: start below them. */
    private static int effectsHeight(Minecraft mc) {
        if (mc.player.getActiveEffects().isEmpty())
            return 0;
        boolean beneficial = false, harmful = false;
        for (MobEffectInstance effect : mc.player.getActiveEffects()) {
            if (effect.getEffect().value().isBeneficial())
                beneficial = true;
            else
                harmful = true;
        }
        return (beneficial ? 26 : 0) + (harmful ? 26 : 0);
    }

    /** The sum of the carried counts of the pinned active delivery tasks (cheap: a few inventory scans every 5 ticks). */
    private static long carrySignature() {
        long sum = 0;
        for (String id : ClientJournal.pins()) {
            QuestView view = ClientJournal.quest(id);
            if (view == null || view.dyn().status() != QuestStatus.ACTIVE)
                continue;
            var tasks = view.info().tasks();
            for (int i = 0; i < tasks.size(); i++)
                sum = sum * 31 + CarriedProgress.shown(tasks.get(i), view.dyn().progress(i));
        }
        return sum;
    }

    /**
     * One task still to do. The words: the quest's own {@code hud} when the quest is that one task, else the task's
     * short line ({@link TaskInfo#hudLabel}). The count is what is still missing, never a "step 2 of 2"; a delivery
     * whose items are all in the pockets shows green with an arrow (it only needs handing over): never a check, which
     * reads as handed over already.
     */
    private static TaskLine line(Font font, QuestInfo info, QuestView view, int i) {
        TaskInfo task = info.tasks().get(i);
        long left = task.target() - Math.min(CarriedProgress.shown(task, view.dyn().progress(i)), task.target());
        boolean ready = left <= 0;
        String missing = ready ? TO_HAND_OVER : !task.showsCount() ? "" : "×" + Texts.number(left);
        Component words = words(info, i);
        // the words are drawn at TASK_SCALE: what they may measure at full size is more than what is left of the line
        int room = Math.round((WIDTH - 6 - (task.icon().isEmpty() ? 0 : ICON)
                - (ready ? 9 * TASK_SCALE + 4 : missing.isEmpty() ? 0 : font.width(missing) * TASK_SCALE + 4)) / TASK_SCALE);
        return new TaskLine(Rows.truncate(font, words, room), task.icon(), missing, ready);
    }

    /**
     * A task's line and, when its few words do not say the item by name, a second one with the item exactly as Minecraft
     * calls it; the icon and the count then go with the name.
     */
    private static void addTask(Font font, QuestInfo info, QuestView view, int i, List<TaskLine> out) {
        TaskLine line = line(font, info, view, i);
        Component item = line.ready() ? null : info.tasks().get(i).requiredItem(false).orElse(null);
        Component words = words(info, i);
        if (item == null || words.getString().toLowerCase(Locale.ROOT).contains(item.getString().toLowerCase(Locale.ROOT))) {
            out.add(line);
            return;
        }
        out.add(new TaskLine(Rows.truncate(font, words, (int) ((WIDTH - 6) / TASK_SCALE)), ItemStack.EMPTY, "", false));
        int room = Math.round((WIDTH - 6 - SUB_INDENT - ICON - font.width(line.missing()) * TASK_SCALE - 4) / TASK_SCALE);
        out.add(new TaskLine(Rows.truncate(font, item, room), line.icon(), line.missing(), false, true));
    }

    /** The few words of a task: the quest's own {@code hud} when it is the only one, else the task's short line. */
    private static Component words(QuestInfo info, int i) {
        return info.tasks().size() == 1 && !info.hud().isEmpty() ? info.hudText(ClientJournal.CONTEXT)
                : info.tasks().get(i).hudLabel(info.keyBase(), i, ClientJournal.CONTEXT);
    }

    /**
     * The materials a site still asks for, under its task: a few lines, icon, name and how many; past
     * {@link #NEEDS_SHOWN} the last line says how many more there are, all of them listed in the journal.
     */
    private static void needLines(Font font, List<dev.carb.frontierquests.api.view.QuestNeed> needs, List<TaskLine> out) {
        int shown = needs.size() <= NEEDS_SHOWN ? needs.size() : NEEDS_SHOWN - 1;
        for (int n = 0; n < shown; n++) {
            var need = needs.get(n);
            ItemStack stack = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(need.item()));
            String missing = "×" + Texts.number(need.count());
            int room = Math.round((WIDTH - 6 - SUB_INDENT - ICON - font.width(missing) * TASK_SCALE - 4) / TASK_SCALE);
            out.add(new TaskLine(Rows.truncate(font, stack.getHoverName(), room), stack, missing, false, true));
        }
        if (shown < needs.size())
            out.add(new TaskLine(Rows.truncate(font, Component.translatable("frontier_quests.hud.site_more", needs.size() - shown),
                    (int) ((WIDTH - 6 - SUB_INDENT) / TASK_SCALE)), ItemStack.EMPTY, "", false, true));
    }

    private static void layout(Font font, String language) {
        builtVersion = ClientJournal.version();
        builtCarry = carrySignature();
        builtLanguage = language;
        List<Block> out = new ArrayList<>();
        boolean onlyNotes = false;
        // the notes of other mods first (for example a «Wanted» notice): a title and its lines, drawn like a quest
        for (dev.carb.frontierquests.api.client.HudNotes.Note note : dev.carb.frontierquests.api.client.HudNotes.all()) {
            List<TaskLine> lines = new ArrayList<>();
            for (Component text : note.lines())
                lines.add(new TaskLine(Rows.truncate(font, text, (int) ((WIDTH - 6) / TASK_SCALE)), ItemStack.EMPTY, "", false));
            out.add(new Block(Rows.truncate(font, note.title().copy().withStyle(ChatFormatting.BOLD), (int) (WIDTH / TITLE_SCALE)),
                    note.color(), lines));
            onlyNotes |= note.only();
        }
        if (onlyNotes) {                    // a fine to pay: nothing else can be done, so only its note shows
            blocks = List.copyOf(out);
            return;
        }
        for (String id : ClientJournal.pins()) {
            QuestView view = ClientJournal.quest(id);
            if (view == null || view.dyn().status() != QuestStatus.ACTIVE)
                continue;
            var info = view.info();
            Component title = info.titleText(ClientJournal.CONTEXT);
            boolean mission = view.dyn().mission();      // the main field without a story file
            Component shown = mission ? Component.literal("★ ").append(title) : title;
            if (info.together())
                shown = Component.empty().append(Markup.parse("<together>")).append(" ").append(shown);
            List<TaskLine> tasks = new ArrayList<>();
            int current = -1;
            int readable = info.shownTasks(view.dyn());   // a finale keeps its last task for its turn
            for (int i = 0; i < readable; i++) {
                if (view.dyn().progress(i) >= info.tasks().get(i).target())
                    continue;
                if (current < 0)
                    current = i;
                if (!info.sequence() || i == current) {
                    if (info.together() && info.tasks().get(i).pooled() && !Minecraft.getInstance().isSingleplayer())
                        tasks.add(new TaskLine(Rows.truncate(font, Component.translatable("frontier_quests.hud.pooled")
                                .withStyle(ChatFormatting.AQUA), (int) ((WIDTH - 6) / TASK_SCALE)), ItemStack.EMPTY, "", false));
                    addTask(font, info, view, i, tasks);
                    needLines(font, view.dyn().needs(i), tasks);
                }
                if (i == current && !ClientJournal.gatherNames(id).isEmpty())
                    tasks.add(new TaskLine(Rows.truncate(font, Component.translatable("frontier_quests.hud.gather",
                            String.join(", ", ClientJournal.gatherNames(id))), (int) (WIDTH / TASK_SCALE)),
                            ItemStack.EMPTY, "", false));
            }
            if (current < 0 && !info.tasks().isEmpty()) // all done, the quest closes in a moment
                tasks.add(new TaskLine(Component.translatable("frontier_quests.hud.ready").getVisualOrderText(), ItemStack.EMPTY, "", true));
            out.add(new Block(Rows.truncate(font, shown.copy().withStyle(ChatFormatting.BOLD),
                    (int) (WIDTH / TITLE_SCALE)), mission ? Rows.GOLD : 0xFFFFFFFF, tasks));
        }
        // a gathering for a quest not taken yet (its giver waits for everybody somewhere): its title and the wait
        String gathering = ClientJournal.gatherQuest();
        QuestView pending = gathering == null ? null : ClientJournal.quest(gathering);
        if (gathering != null && (pending == null || pending.dyn().status() != QuestStatus.ACTIVE
                || !ClientJournal.pins().contains(gathering))) {
            TaskLine wait = new TaskLine(Rows.truncate(font, Component.translatable("frontier_quests.hud.gather",
                    String.join(", ", ClientJournal.gatherNames(gathering))), (int) (WIDTH / TASK_SCALE)),
                    ItemStack.EMPTY, "", false);
            if (pending != null) {
                Component title = pending.info().titleText(ClientJournal.CONTEXT);
                boolean mission = pending.dyn().mission();
                Component shown = mission ? Component.literal("★ ").append(title) : title;
                out.add(new Block(Rows.truncate(font, shown.copy().withStyle(ChatFormatting.BOLD),
                        (int) (WIDTH / TITLE_SCALE)), mission ? Rows.GOLD : 0xFFFFFFFF, List.of(wait)));
            } else out.add(new Block(wait.text(), 0xFFFFFFFF, List.of()));
        }
        blocks = List.copyOf(out);
    }
}
