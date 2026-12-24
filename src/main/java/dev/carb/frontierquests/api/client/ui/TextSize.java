package dev.carb.frontierquests.api.client.ui;

public enum TextSize {
    SMALLEST(-2), SMALLER(-1), NORMAL(0), BIGGER(1), BIGGEST(2);

    public final int steps;

    TextSize(int steps) {
        this.steps = steps;
    }
}
