package dev.carb.frontierquests.api;

public final class OfferLines {
    private static volatile boolean onePerLine;
    private static volatile boolean onePerGiver;

    private OfferLines() {}

    public static void setOnePerLine(boolean on) {
        onePerLine = on;
    }

    public static boolean onePerLine() {
        return onePerLine;
    }

    public static void setOnePerGiver(boolean on) {
        onePerGiver = on;
    }

    public static boolean onePerGiver() {
        return onePerGiver;
    }
}
