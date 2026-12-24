package dev.carb.frontierquests.api.client.ui;

import dev.carb.frontierquests.api.view.QuestView;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;

public interface QuestPane {
    void setGiverKnown(boolean giverKnown);

    void setBounds(int x, int y, int w, int h);

    void show(@Nullable QuestView view);

    void showChoice(dev.carb.frontierquests.api.view.OfferChoices.Group group, java.util.function.Consumer<String> onAnswer);

    void render(GuiGraphics g, int mx, int my);

    boolean mouseClicked(double mx, double my, int button);

    boolean mouseScrolled(double mx, double my, double delta);
}
