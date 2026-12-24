package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.client.ChapterCard;
import java.util.function.BooleanSupplier;

public final class ChapterCards {
    private ChapterCards() {}

    public static void waitWhile(BooleanSupplier busy) {
        ChapterCard.waitWhile(busy);
    }
}
