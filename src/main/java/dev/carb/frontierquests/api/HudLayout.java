package dev.carb.frontierquests.api;

import java.util.function.IntSupplier;

public final class HudLayout {
    private static volatile IntSupplier rightTop = () -> 0;

    private HudLayout() {}

    public static void rightTop(IntSupplier bottom) {
        rightTop = bottom;
    }

    public static int rightTop() {
        return Math.max(0, rightTop.getAsInt());
    }
}
