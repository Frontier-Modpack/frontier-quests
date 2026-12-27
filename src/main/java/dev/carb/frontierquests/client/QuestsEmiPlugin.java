package dev.carb.frontierquests.client;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiExclusionArea;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.widget.Bounds;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;

/** Keeps the lists of EMI out of the pinned quests drawn beside a chest ({@link QuestHud#area}). Found and loaded by EMI only. */
@EmiEntrypoint
public final class QuestsEmiPlugin implements EmiPlugin {
    static final EmiExclusionArea<Screen> PINNED_QUESTS = (screen, out) -> {
        Rect2i area = QuestHud.area(screen);
        if (area != null)
            out.accept(new Bounds(area.getX(), area.getY(), area.getWidth(), area.getHeight()));
    };

    @Override
    public void register(EmiRegistry registry) {
        registry.addGenericExclusionArea(PINNED_QUESTS);
    }
}
