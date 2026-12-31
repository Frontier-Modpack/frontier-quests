package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.client.ui.Rows;
import dev.carb.frontierquests.api.text.Texts;
import dev.carb.frontierquests.net.JournalPackets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * The chapter card: when the player reaches a chapter of the story, "Chapter 5" small and the chapter's title
 * large come up on a dark band across the upper third of the screen, as a chapter opens in a film. It fades in, stays,
 * fades out, with one far toll of a bell; the game goes on underneath and nothing has to be pressed. Who closes the last
 * chapter of a story that has more to come reads "The story goes on" large instead, with "in the next update" under it.
 * <p>
 * It waits for a quiet screen: no screen open (dialogue, journal, pause), no cutscene or whatever else another mod
 * registered ({@link dev.carb.frontierquests.api.client.ChapterCards}), the player in the world for a few seconds (a
 * jump at login shows once the world is up). Then it waits {@link #SETTLE} ticks more, so a scene that starts right
 * after the quest that opened the chapter goes first. A card on the screen pauses, hidden, while a screen is open or a
 * scene plays, and goes on afterwards. Several chapters reached at once: only the last one shows (a later card arriving
 * before the first one came up takes its place). Client only, client thread; nothing runs while no card is waiting.
 */
public final class ChapterCard {
    /** Ticks of fading in, staying and fading out: 1.5 s, 4.5 s, 1.5 s. */
    private static final int FADE_IN = 30, STAY = 90, FADE_OUT = 30, TOTAL = FADE_IN + STAY + FADE_OUT;
    /** Quiet ticks before a card comes up (1.5 s). */
    private static final int SETTLE = 30;
    /** A player just in the world (login, respawn, another dimension) waits until he has been there this long (5 s). */
    private static final int JOINED = 100;
    /** Height of the dark band, and how dark it is at its middle. */
    private static final int BAND = 74;
    private static final int BAND_ALPHA = 0xA8;
    private static final float TITLE_SCALE = 2.5f;
    private static final int TITLE_COLOR = 0xFFE08A;
    /** The short gold rules on both sides of "Chapter 5": length and gap from the words. */
    private static final int RULE = 28, RULE_GAP = 6;

    private static final List<BooleanSupplier> WAITS = new ArrayList<>();
    @Nullable
    private static JournalPackets.ChapterToast pending;
    @Nullable
    private static JournalPackets.ChapterToast showing;
    private static int age;
    private static int quiet;

    private ChapterCard() {}

    /** See {@link dev.carb.frontierquests.api.client.ChapterCards#waitWhile}. */
    public static void waitWhile(BooleanSupplier busy) {
        WAITS.add(busy);
    }

    /** The server says the player reached a chapter: the card waits for a quiet screen. */
    public static void queue(JournalPackets.ChapterToast chapter) {
        pending = chapter;
        quiet = 0;
    }

    /** Leaving the world: nothing is shown in the next one. */
    static void clear() {
        pending = null;
        showing = null;
        age = 0;
        quiet = 0;
    }

    /** Every client tick: waits, brings the card up, ages it. */
    static void tick() {
        if (pending == null && showing == null)
            return;
        Minecraft mc = Minecraft.getInstance();
        boolean busy = busy(mc);
        if (showing != null) {
            if (!busy && ++age >= TOTAL) {
                showing = null;
                age = 0;
            }
            return;
        }
        if (busy || mc.player.tickCount < JOINED) {
            quiet = 0;
            return;
        }
        if (++quiet < SETTLE)
            return;
        showing = pending;
        pending = null;
        age = 0;
        quiet = 0;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BELL_BLOCK, 0.6f, 0.35f));
    }

    private static boolean busy(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.screen != null)
            return true;
        for (BooleanSupplier wait : WAITS)
            if (wait.getAsBoolean())
                return true;
        return false;
    }

    /** The GUI layer: the band, the chapter's number between two short rules, the title large under it. */
    static void render(GuiGraphics g, DeltaTracker delta) {
        JournalPackets.ChapterToast card = showing;
        if (card == null)
            return;
        Minecraft mc = Minecraft.getInstance();
        if (busy(mc))
            return;
        float alpha = alpha(age + delta.getGameTimeDeltaPartialTick(true));
        if (alpha <= 0)
            return;
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        int middle = Math.round(h * 0.32f);
        int top = middle - BAND / 2;
        int dark = Math.round(BAND_ALPHA * alpha) << 24;
        g.fillGradient(0, top, w, middle, 0, dark);
        g.fillGradient(0, middle, w, top + BAND, dark, 0);

        int textAlpha = Math.round(alpha * 255);
        if (textAlpha < 5)          // the font draws an alpha under 4 fully opaque
            return;
        if (card.moreToCome()) {
            large(g, font, Component.translatable("frontier_quests.card.more").getString(), middle - 20, textAlpha);
            betweenRules(g, font, Component.translatable("frontier_quests.card.more.when"), middle + 11, textAlpha);
            return;
        }
        betweenRules(g, font, card.number() == 0 ? Component.translatable("frontier_quests.card.prologue")
                : Component.translatable("frontier_quests.card.chapter", card.number()), middle - 24, textAlpha);
        large(g, font, Texts.translate(card.key(), card.title()), middle - 6, textAlpha);
    }

    /** A small gold line in the middle of the screen, with a short rule on both sides. */
    private static void betweenRules(GuiGraphics g, Font font, Component line, int y, int textAlpha) {
        int w = g.guiWidth(), lineW = font.width(line);
        g.drawString(font, line, (w - lineW) / 2, y, textAlpha << 24 | Rows.GOLD & 0xFFFFFF, true);
        int ruleY = y + font.lineHeight / 2 - 1;
        int ruleColor = Math.round(textAlpha * 0.7f) << 24 | Rows.GOLD & 0xFFFFFF;
        g.fill((w - lineW) / 2 - RULE_GAP - RULE, ruleY, (w - lineW) / 2 - RULE_GAP, ruleY + 1, ruleColor);
        g.fill((w + lineW) / 2 + RULE_GAP, ruleY, (w + lineW) / 2 + RULE_GAP + RULE, ruleY + 1, ruleColor);
    }

    /** The title, as large as the screen lets it be. */
    private static void large(GuiGraphics g, Font font, String title, int y, int textAlpha) {
        int w = g.guiWidth(), titleW = Math.max(1, font.width(title));
        float scale = Mth.clamp((w - 40f) / titleW, 1f, TITLE_SCALE);
        g.pose().pushPose();
        g.pose().translate(w / 2f, y, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, title, -titleW / 2, 0, textAlpha << 24 | TITLE_COLOR, true);
        g.pose().popPose();
    }

    /** 0 → 1 while fading in, 1 while staying, 1 → 0 while fading out; eased at both ends. */
    private static float alpha(float t) {
        float a;
        if (t < FADE_IN)
            a = t / FADE_IN;
        else if (t < FADE_IN + STAY)
            a = 1;
        else
            a = 1 - (t - FADE_IN - STAY) / FADE_OUT;
        a = Mth.clamp(a, 0, 1);
        return a * a * (3 - 2 * a);
    }
}
