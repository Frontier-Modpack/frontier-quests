package dev.carb.frontierquests.api.client.ui;

import dev.carb.frontierquests.api.view.QuestView;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

/**
 * A scrolling rectangle that shows the page of one quest exactly as the journal does. Create one with
 * {@link dev.carb.frontierquests.api.client.QuestJournalClient#pagePane}. Client only.
 */
public interface QuestPane {
    /** Whether the giver of the shown quest is already known to the reader. */
    void setGiverKnown(boolean giverKnown);

    /** Moves and resizes the rectangle. */
    void setBounds(int x, int y, int w, int h);

    /** Shows this quest (or nothing, for null). */
    void show(@Nullable QuestView view);

    /**
     * Shows a choice offered as one ({@link dev.carb.frontierquests.api.view.OfferChoices.Group}): the dilemma and its
     * answers, each a link that passes its quest's id to {@code onAnswer}.
     */
    void showChoice(dev.carb.frontierquests.api.view.OfferChoices.Group group, java.util.function.Consumer<String> onAnswer);

    /** Draws the page. */
    void render(GuiGraphics g, int mx, int my);

    /** Forwards a click; true when the pane used it. */
    boolean mouseClicked(double mx, double my, int button);

    /** Forwards a scroll; true when the pane used it. */
    boolean mouseScrolled(double mx, double my, double delta);
}
