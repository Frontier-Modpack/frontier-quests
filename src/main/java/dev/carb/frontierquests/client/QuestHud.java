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
import dev.carb.frontierquests.api.text.Markup;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public final class QuestHud {
    private static final int WIDTH = 120;
    private static final int TITLE_LINE = 8;
    private static final int TASK_LINE = 8;
    private static final float TITLE_SCALE = 0.8f;
    private static final float TASK_SCALE = 0.7f;
    private static final float ICON_SCALE = 0.8f;
    private static final int BOTTOM_MARGIN = 4;

    private static final int ICON = 9;
    private static final int HEADER = TITLE_LINE + 3;

    private record TaskLine(FormattedCharSequence text, ItemStack icon, String missing, boolean ready, boolean sub) {
        TaskLine(FormattedCharSequence text, ItemStack icon, String missing, boolean ready) {
            this(text, icon, missing, ready, false);
        }
    }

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
    private static long builtCarry;
    private static int carryCheckedAt = -1;
    private static int pinsCheckedAt = -1;

    private QuestHud() {}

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
        float scale = Math.min(QuestsConfig.HUD_SCALE.get().floatValue() * ScaledScreen.factor(QuestsConfig.hudTextSize()),
                (g.guiWidth() - 8f) / (WIDTH + 6));
        boolean right = QuestsConfig.HUD_SIDE.get() == QuestsConfig.HudSide.RIGHT;
        float x = right ? g.guiWidth() - (WIDTH + 6) * scale : 4;
        float y = 4 + (right ? topOffset() + effectsHeight(mc) : 0);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        header(g, mc.font, open);
        if (open)
            list(g, mc.font, (g.guiHeight() - BOTTOM_MARGIN - y) / scale);
        g.pose().popPose();
    }

    private static void refresh(Minecraft mc) {
        String language = mc.getLanguageManager().getSelected();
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

    private static void pinFirstMission() {
        if (!ClientJournal.pins().isEmpty())
            return;
        for (QuestView view : ClientJournal.quests())
            if (view.dyn().status() == QuestStatus.ACTIVE && view.dyn().mission() && !view.info().teaser() && !view.info().collection()) {
                PacketDistributor.sendToServer(new JournalPackets.Action(JournalPackets.ActionKind.PIN, view.info().id()));
                return;
            }
    }

    private static void list(GuiGraphics g, Font font, float fit) {
        int row = HEADER;
        for (Block block : blocks) {
            int room = (int) Math.floor(fit - row);
            if (room < TITLE_LINE + 3)
                break;
            int shown = Math.max(0, Math.min(block.tasks().size(), (room - TITLE_LINE - 3) / TASK_LINE));
            int height = TITLE_LINE + shown * TASK_LINE + 3;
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
            row += height;
            if (shown < block.tasks().size())
                break;
        }
    }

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
        g.pose().pushPose();
        g.pose().translate(tx, line + 1, 0);
        g.pose().scale(TASK_SCALE, TASK_SCALE, 1f);
        g.drawString(font, task.text(), 0, 0, task.ready() ? Rows.GREEN : task.sub() ? 0xFFB8B0A0 : 0xFFE0E0E0, true);
        g.pose().popPose();
        if (task.ready()) {
            g.pose().pushPose();
            g.pose().translate(WIDTH - 9 * TASK_SCALE, line + 1, 0);
            g.pose().scale(TASK_SCALE, TASK_SCALE, 1f);
            Rows.drawCheck(g, 0, 0, true);
            g.pose().popPose();
        } else if (!task.missing().isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(WIDTH - font.width(task.missing()) * TASK_SCALE, line + 1, 0);
            g.pose().scale(TASK_SCALE, TASK_SCALE, 1f);
            g.drawString(font, task.missing(), 0, 0, 0xFFFFE9A8, true);
            g.pose().popPose();
        }
    }

    private static void header(GuiGraphics g, Font font, boolean open) {
        g.fill(-2, -1, WIDTH + 2, HEADER - 2, 0x99000000);
        g.pose().pushPose();
        g.pose().scale(TITLE_SCALE, TITLE_SCALE, 1f);
        g.drawString(font, Component.translatable("frontier_quests.hud.header").withStyle(ChatFormatting.BOLD), 0, 0, Rows.GOLD, true);
        g.pose().popPose();
        Component hide = Component.translatable("frontier_quests.hud.key.hide");
        Component show = Component.translatable("frontier_quests.hud.key.show");
        float room = Math.max(font.width(hide), font.width(show)) * TASK_SCALE;
        float left = keyHint(g, font, QuestsClient.TOGGLE_HUD, open ? hide : show, room, WIDTH);
        Component journal = Component.translatable("frontier_quests.hud.key.open");
        keyHint(g, font, QuestsClient.OPEN_JOURNAL, journal, font.width(journal) * TASK_SCALE, left - 4);
    }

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
        g.fill(0, -1, w, h, 0xFF8F8878);
        g.fill(1, 0, w - 1, h - 1, 0xFF3A322A);
        g.pose().translate(2, 1, 0);
        g.pose().scale(TASK_SCALE, TASK_SCALE, 1f);
        g.drawString(font, cap, 0, 0, 0xFFE6E0D0, false);
        g.pose().popPose();
        return x;
    }

    private static int topOffset() {
        int configured = QuestsConfig.HUD_TOP_OFFSET.get();
        if (configured >= 0)
            return configured;
        return HudLayout.rightTop();
    }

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

    private static TaskLine line(Font font, QuestInfo info, QuestView view, int i) {
        TaskInfo task = info.tasks().get(i);
        long left = task.target() - Math.min(CarriedProgress.shown(task, view.dyn().progress(i)), task.target());
        boolean ready = left <= 0;
        String missing = ready || !task.showsCount() ? "" : "×" + Texts.number(left);
        Component words = words(info, i);
        int room = Math.round((WIDTH - 6 - (task.icon().isEmpty() ? 0 : ICON)
                - (ready ? 9 * TASK_SCALE + 4 : missing.isEmpty() ? 0 : font.width(missing) * TASK_SCALE + 4)) / TASK_SCALE);
        return new TaskLine(Rows.truncate(font, words, room), task.icon(), missing, ready);
    }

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

    private static Component words(QuestInfo info, int i) {
        return info.tasks().size() == 1 && !info.hud().isEmpty() ? info.hudText(ClientJournal.CONTEXT)
                : info.tasks().get(i).hudLabel(info.keyBase(), i, ClientJournal.CONTEXT);
    }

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
        for (dev.carb.frontierquests.api.client.HudNotes.Note note : dev.carb.frontierquests.api.client.HudNotes.all()) {
            List<TaskLine> lines = new ArrayList<>();
            for (Component text : note.lines())
                lines.add(new TaskLine(Rows.truncate(font, text, (int) ((WIDTH - 6) / TASK_SCALE)), ItemStack.EMPTY, "", false));
            out.add(new Block(Rows.truncate(font, note.title().copy().withStyle(ChatFormatting.BOLD), (int) (WIDTH / TITLE_SCALE)),
                    note.color(), lines));
            onlyNotes |= note.only();
        }
        if (onlyNotes) {
            blocks = List.copyOf(out);
            return;
        }
        for (String id : ClientJournal.pins()) {
            QuestView view = ClientJournal.quest(id);
            if (view == null || view.dyn().status() != QuestStatus.ACTIVE)
                continue;
            var info = view.info();
            Component title = info.titleText(ClientJournal.CONTEXT);
            boolean mission = view.dyn().mission();
            Component shown = mission ? Component.literal("★ ").append(title) : title;
            if (info.together())
                shown = Component.empty().append(Markup.parse("<together>")).append(" ").append(shown);
            List<TaskLine> tasks = new ArrayList<>();
            int current = -1;
            int readable = info.shownTasks(view.dyn());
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
            if (current < 0 && !info.tasks().isEmpty())
                tasks.add(new TaskLine(Component.translatable("frontier_quests.hud.ready").getVisualOrderText(), ItemStack.EMPTY, "", true));
            out.add(new Block(Rows.truncate(font, shown.copy().withStyle(ChatFormatting.BOLD),
                    (int) (WIDTH / TITLE_SCALE)), mission ? Rows.GOLD : 0xFFFFFFFF, tasks));
        }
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
