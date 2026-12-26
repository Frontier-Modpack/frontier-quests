package dev.carb.frontierquests.api.client.ui;

/**
 * How much bigger or smaller than the rest of the game a window or the quest list is drawn, in GUI Scale steps: each
 * step is as if the GUI Scale were one higher or lower, within what the window allows.
 * Plain enum, safe to load on a server (the configs that hold it are read there too).
 */
public enum TextSize {
    SMALLEST(-2), SMALLER(-1), NORMAL(0), BIGGER(1), BIGGEST(2);

    /** GUI Scale steps: negative smaller, positive bigger. */
    public final int steps;

    TextSize(int steps) {
        this.steps = steps;
    }
}
