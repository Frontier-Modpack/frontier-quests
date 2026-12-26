package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.client.ChapterCard;
import java.util.function.BooleanSupplier;

/**
 * The chapter card waits while a screen is open; another
 * mod tells it what else it must wait for, such as Frontier's cutscenes. Register once at client setup; the checks are
 * only asked while a card is waiting or showing. Client only, client thread.
 */
public final class ChapterCards {
    private ChapterCards() {}

    /** The card waits (and a card on the screen pauses, hidden) while {@code busy} says true. */
    public static void waitWhile(BooleanSupplier busy) {
        ChapterCard.waitWhile(busy);
    }
}
