package dev.carb.frontierquests.api;

import java.util.function.IntSupplier;

/**
 * Room that another mod's overlay takes in the top right corner of the screen, where the pinned quests list sits when it
 * is on the right ({@code client/QuestHud}). A map mod (or its compat) tells how far down its
 * minimap reaches, in GUI pixels; with nothing registered the list starts at the top. Read once per frame on the client.
 */
public final class HudLayout {
    private static volatile IntSupplier rightTop = () -> 0;

    private HudLayout() {}

    /** Sets what reports the bottom of the overlay in the top right corner (GUI pixels from the top, 0 for none). */
    public static void rightTop(IntSupplier bottom) {
        rightTop = bottom;
    }

    /** How far below the top edge the overlay in the top right corner reaches now (GUI pixels). */
    public static int rightTop() {
        return Math.max(0, rightTop.getAsInt());
    }
}
