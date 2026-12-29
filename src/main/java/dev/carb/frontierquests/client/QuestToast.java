package dev.carb.frontierquests.client;

import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * "Quest accepted", "Quest completed" and a task done: the quest's icon and title in the advancement toast's frame. Every toast has
 * the same size, one slot of the toast stack high: the
 * title stays on one line, and a title too long for it scrolls, as in the journal.
 */
public final class QuestToast implements Toast {
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("toast/advancement");
    private static final long SHOWN_FOR = 5000;

    /** Sprite is 160x32: 8 columns of frame left and right, a flat fill in between that tiles to any width. */
    private static final int SPRITE_W = 160;
    private static final int SPRITE_H = 32;
    private static final int EDGE = 8;
    /** Wider than vanilla's 160, so most titles fit; the height is one slot of the toast stack. */
    private static final int WIDTH = 200;
    private static final int HEIGHT = 32;
    /** Icon at x 8 (16 px), text from x 30 to 6 px before the right edge; header and title rows as vanilla's. */
    private static final int ICON_X = 8;
    private static final int TEXT_X = 30;
    private static final int TEXT_W = WIDTH - TEXT_X - 6;
    private static final int HEADER_Y = 7;
    private static final int TITLE_Y = 18;
    /** The title scrolls after this pause, at this pace, then waits at its end. */
    private static final long SCROLL_PAUSE = 1200;
    private static final int SCROLL_PX_PER_S = 30;

    private final JournalPackets.ToastKind kind;
    private final ItemStack icon;
    private FormattedCharSequence header;
    private int headerWidth;
    private FormattedCharSequence title;
    private int titleWidth;
    private final boolean main;
    private final JournalPackets.Toast source;
    private net.minecraft.locale.Language language;

    private QuestToast(JournalPackets.Toast toast) {
        this.source = toast;
        this.kind = toast.kind();
        this.icon = toast.icon().isEmpty() ? new ItemStack(Items.PAPER) : toast.icon();
        this.main = toast.main();
        layout();
    }

    private void layout() {
        Font font = Minecraft.getInstance().font;
        language = net.minecraft.locale.Language.getInstance();
        Component head = Component.translatable(switch (kind) {
            case COMPLETED -> "frontier_quests.toast.completed";
            case ACCEPTED -> "frontier_quests.toast.accepted";
            case FOUND -> "frontier_quests.toast.found";
            case PLACE -> "frontier_quests.toast.place";
            case TASK -> "frontier_quests.toast.task";
            case JOIN -> "frontier_quests.toast.join";
        }, source.companion());
        this.header = head.getVisualOrderText();
        this.headerWidth = font.width(head);
        Component text = Markup.parse(Texts.translate(source.textKey(), source.title()), ClientJournal.CONTEXT);
        this.title = text.getVisualOrderText();
        this.titleWidth = font.width(text);
    }

    public static void show(JournalPackets.Toast toast) {
        Minecraft mc = Minecraft.getInstance();
        mc.getToasts().addToast(new QuestToast(toast));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(
                toast.kind() == JournalPackets.ToastKind.COMPLETED ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.BOOK_PAGE_TURN, 1f, 1f));
    }

    /** "New quest" / "New quests": the giver's face (or the quest's icon) and the first title. */
    public static void showOffered(JournalPackets.OfferedToast toast) {
        Minecraft mc = Minecraft.getInstance();
        mc.getToasts().addToast(new Offered(toast));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f, 1.2f));
    }

    private static final class Offered implements Toast {
        private final ItemStack icon;
        private String header;
        private FormattedCharSequence title;
        private int titleWidth;
        private final String giver;
        private final int count;
        private final JournalPackets.OfferedToast source;
        private net.minecraft.locale.Language language;

        Offered(JournalPackets.OfferedToast toast) {
            this.source = toast;
            ItemStack giverIcon = ClientJournal.giverIcon(toast.giver());
            this.icon = !toast.icon().isEmpty() ? toast.icon() : !giverIcon.isEmpty() ? giverIcon : new ItemStack(Items.PAPER);
            this.giver = toast.giver();
            this.count = toast.count();
            layout();
        }

        private void layout() {
            Font font = Minecraft.getInstance().font;
            language = net.minecraft.locale.Language.getInstance();
            var toast = source;
            boolean named = !toast.giver().isEmpty();
            Component head;
            Component body;
            if (count > 1) {
                head = Component.translatable("frontier_quests.toast.offered_many");
                body = named ? Component.translatable("frontier_quests.toast.offered_many_body", count)
                        : Component.translatable("frontier_quests.toast.offered_see_journal");
            } else {
                head = Component.translatable("frontier_quests.toast.offered_one");
                body = Markup.parse(Texts.translate(dev.carb.frontierquests.quest.QuestText.field(toast.keyBase(), dev.carb.frontierquests.quest.QuestText.FIELD_TITLE), toast.title()), ClientJournal.CONTEXT);
            }
            this.header = ellipsize(font, head.getString(), TEXT_W);
            this.title = body.getVisualOrderText();
            this.titleWidth = font.width(body);
        }

        @Override
        public int width() {
            return WIDTH;
        }

        @Override
        public Visibility render(GuiGraphics graphics, ToastComponent toasts, long time) {
            if (language != net.minecraft.locale.Language.getInstance()) layout();
            drawFrame(graphics);
            Font font = toasts.getMinecraft().font;
            graphics.drawString(font, header, TEXT_X, HEADER_Y, 0xFFF0C040, false);
            drawLine(graphics, font, title, titleWidth, time, TITLE_Y, count > 1 ? 0xFFB0B0B0 : 0xFFFFFFFF);
            int iconY = (HEIGHT - 16) / 2;
            ResourceLocation skin = giver.isEmpty() ? null : ClientJournal.giverSkin(giver);
            if (skin != null)
                PlayerFaceRenderer.draw(graphics, skin, ICON_X, iconY, 16);
            else
                graphics.renderFakeItem(icon, ICON_X, iconY);
            return time >= SHOWN_FOR * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
        }
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public Visibility render(GuiGraphics graphics, ToastComponent toasts, long time) {
        if (language != net.minecraft.locale.Language.getInstance()) layout();
        drawFrame(graphics);
        Font font = toasts.getMinecraft().font;
        drawLine(graphics, font, header, headerWidth, time, HEADER_Y,
                kind == JournalPackets.ToastKind.COMPLETED ? 0xFFD8A838 : 0xFFA8D8F0);
        drawLine(graphics, font, title, titleWidth, time, TITLE_Y, main ? 0xFFFFE08A : 0xFFFFFFFF);
        graphics.renderFakeItem(icon, ICON_X, (HEIGHT - 16) / 2);
        return time >= SHOWN_FOR * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }

    /** Vanilla frame: left and right columns of the sprite, its flat middle repeated across. */
    private static void drawFrame(GuiGraphics graphics) {
        graphics.blitSprite(BACKGROUND, SPRITE_W, SPRITE_H, 0, 0, 0, 0, EDGE, HEIGHT);
        int fill = SPRITE_W - 2 * EDGE;
        for (int x = EDGE; x < WIDTH - EDGE; x += fill)
            graphics.blitSprite(BACKGROUND, SPRITE_W, SPRITE_H, EDGE, 0, x, 0, Math.min(fill, WIDTH - EDGE - x), HEIGHT);
        graphics.blitSprite(BACKGROUND, SPRITE_W, SPRITE_H, SPRITE_W - EDGE, 0, WIDTH - EDGE, 0, EDGE, HEIGHT);
    }

    /**
     * A text on its one line; a longer one waits, slides to its end, waits and starts again, inside the text room.
     * The scissor takes screen coordinates, so the toast's place on screen is read from the pose.
     */
    private static void drawLine(GuiGraphics graphics, Font font, FormattedCharSequence text, int width, long time, int y,
                                 int color) {
        int overflow = width - TEXT_W;
        if (overflow <= 0) {
            graphics.drawString(font, text, TEXT_X, y, color, false);
            return;
        }
        long slide = Math.max(600, overflow * 1000L / SCROLL_PX_PER_S);
        long t = time % (2 * SCROLL_PAUSE + slide);
        int shift = t < SCROLL_PAUSE ? 0 : t < SCROLL_PAUSE + slide ? (int) (overflow * (t - SCROLL_PAUSE) / slide) : overflow;
        var pose = graphics.pose().last().pose();
        int ox = Math.round(pose.m30()), oy = Math.round(pose.m31());
        graphics.enableScissor(ox + TEXT_X, oy + y - 1, ox + TEXT_X + TEXT_W, oy + y + 9);
        graphics.drawString(font, text, TEXT_X - shift, y, color, false);
        graphics.disableScissor();
    }

    /** Cuts {@code s} to {@code maxWidth} px, ending in "..." when it does not fit. */
    static String ellipsize(Font font, String s, int maxWidth) {
        if (font.width(s) <= maxWidth)
            return s;
        int dots = font.width("...");
        int end = s.length();
        while (end > 0 && font.width(s.substring(0, end)) + dots > maxWidth)
            end--;
        return s.substring(0, end).stripTrailing() + "...";
    }
}
