package dev.carb.frontierquests.api.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.carb.frontierquests.client.QuestsClient;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

public final class JournalWheel {
    private static Supplier<Screen> wheel = () -> null;

    private JournalWheel() {}

    public static void register(Supplier<Screen> supplier) {
        wheel = Objects.requireNonNull(supplier);
    }

    public static Screen create() {
        return wheel.get();
    }

    public static boolean isJournalKey(int key, int scan) {
        return QuestsClient.OPEN_JOURNAL.matches(key, scan);
    }

    public static boolean journalKeyDown() {
        InputConstants.Key key = QuestsClient.OPEN_JOURNAL.getKey();
        long window = Minecraft.getInstance().getWindow().getWindow();
        return switch (key.getType()) {
            case KEYSYM -> key.getValue() != InputConstants.UNKNOWN.getValue()
                    && InputConstants.isKeyDown(window, key.getValue());
            case MOUSE -> GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
            default -> false;
        };
    }

    public static void openJournal() {
        QuestsClient.openJournal();
    }
}
