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

public final class ChapterCard {
    private static final int FADE_IN = 30, STAY = 90, FADE_OUT = 30, TOTAL = FADE_IN + STAY + FADE_OUT;
    private static final int SETTLE = 30;
    private static final int JOINED = 100;
    private static final int BAND = 74;
    private static final int BAND_ALPHA = 0xA8;
    private static final float TITLE_SCALE = 2.5f;
    private static final int TITLE_COLOR = 0xFFE08A;
    private static final int RULE = 28, RULE_GAP = 6;

    private static final List<BooleanSupplier> WAITS = new ArrayList<>();
    @Nullable
    private static JournalPackets.ChapterToast pending;
    @Nullable
    private static JournalPackets.ChapterToast showing;
    private static int age;
    private static int quiet;

    private ChapterCard() {}

    public static void waitWhile(BooleanSupplier busy) {
        WAITS.add(busy);
    }

    public static void queue(JournalPackets.ChapterToast chapter) {
        pending = chapter;
        quiet = 0;
    }

    static void clear() {
        pending = null;
        showing = null;
        age = 0;
        quiet = 0;
    }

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
        if (textAlpha < 5)
            return;
        Component header = card.number() == 0 ? Component.translatable("frontier_quests.card.prologue")
                : Component.translatable("frontier_quests.card.chapter", card.number());
        int headerY = middle - 24;
        int headerW = font.width(header);
        int gold = textAlpha << 24 | Rows.GOLD & 0xFFFFFF;
        g.drawString(font, header, (w - headerW) / 2, headerY, gold, true);
        int ruleY = headerY + font.lineHeight / 2 - 1;
        int ruleColor = Math.round(textAlpha * 0.7f) << 24 | Rows.GOLD & 0xFFFFFF;
        g.fill((w - headerW) / 2 - RULE_GAP - RULE, ruleY, (w - headerW) / 2 - RULE_GAP, ruleY + 1, ruleColor);
        g.fill((w + headerW) / 2 + RULE_GAP, ruleY, (w + headerW) / 2 + RULE_GAP + RULE, ruleY + 1, ruleColor);

        String title = Texts.translate(card.key(), card.title());
        int titleW = Math.max(1, font.width(title));
        float scale = Mth.clamp((w - 40f) / titleW, 1f, TITLE_SCALE);
        g.pose().pushPose();
        g.pose().translate(w / 2f, middle - 6, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, title, -titleW / 2, 0, textAlpha << 24 | TITLE_COLOR, true);
        g.pose().popPose();
    }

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
