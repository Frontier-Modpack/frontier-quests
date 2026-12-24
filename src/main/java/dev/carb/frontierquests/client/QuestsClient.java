package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.client.JournalTabs;
import dev.carb.frontierquests.api.client.JournalWheel;
import com.mojang.blaze3d.platform.InputConstants;
import dev.carb.frontierquests.config.QuestsConfig;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public final class QuestsClient {
    public static final String CATEGORY = "key.categories.frontier_quests";

    public static final KeyMapping OPEN_JOURNAL = new KeyMapping("key.frontier_quests.open_journal",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, CATEGORY);
    public static final KeyMapping TOGGLE_HUD = new KeyMapping("key.frontier_quests.toggle_hud",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);

    private static final int HOLD_TICKS = 5;
    private static Screen pendingWheel;
    private static int heldTicks;

    private QuestsClient() {}

    public static void openJournal() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null)
            JournalTabs.openLast();
    }

    static void sendPinPreference() {
        if (Minecraft.getInstance().getConnection() != null)
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                    new dev.carb.frontierquests.net.PinPreference(QuestsConfig.PIN_EVERY_QUEST.get()));
    }

    private static void handleJournalKey() {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN_JOURNAL.consumeClick()) {
            if (pendingWheel != null) continue;
            Screen wheel = mc.player == null ? null : JournalWheel.create();
            if (wheel == null) openJournal();
            else { pendingWheel = wheel; heldTicks = 0; }
        }
        if (pendingWheel == null) return;
        if (mc.screen != null || mc.player == null) { pendingWheel = null; return; }
        if (!OPEN_JOURNAL.isDown()) { pendingWheel = null; openJournal(); return; }
        if (++heldTicks >= HOLD_TICKS) {
            Screen wheel = pendingWheel;
            pendingWheel = null;
            mc.setScreen(wheel);
        }
    }

    static void handleKeys() {
        handleJournalKey();
        while (TOGGLE_HUD.consumeClick()) {
            QuestsConfig.HUD_VISIBLE.set(!QuestsConfig.HUD_VISIBLE.get());
            QuestsConfig.CLIENT_SPEC.save();
        }
    }
}
