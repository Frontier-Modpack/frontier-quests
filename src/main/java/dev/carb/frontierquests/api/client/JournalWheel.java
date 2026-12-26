package dev.carb.frontierquests.api.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.carb.frontierquests.client.QuestsClient;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/**
 * Client extension point for holding the journal key: a quick tap opens the journal, holding it opens the screen
 * another mod registers here. Without a registration, or when the supplier
 * returns null (nothing to choose), the key only opens the journal.
 */
public final class JournalWheel {
    private static Supplier<Screen> wheel = () -> null;

    private JournalWheel() {}

    /** Register once during client setup; the supplier returns null when there is nothing to show. */
    public static void register(Supplier<Screen> supplier) {
        wheel = Objects.requireNonNull(supplier);
    }

    /** The screen to open while the journal key is held, or null. */
    public static Screen create() {
        return wheel.get();
    }

    /** True if the key event is the journal key (the wheel closes when it is released). */
    public static boolean isJournalKey(int key, int scan) {
        return QuestsClient.OPEN_JOURNAL.matches(key, scan);
    }

    /** True while the journal key is physically held, even with a screen open (key mappings ignore screens). */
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

    /** Opens the journal as a quick tap does. */
    public static void openJournal() {
        QuestsClient.openJournal();
    }
}
