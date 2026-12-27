package dev.carb.frontierquests.client;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiExclusionArea;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.registry.EmiExclusionAreas;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.item.ItemStack;

/** EMI through its API ({@code EmiApi.displayRecipes} / {@code displayUses}). Only loaded when EMI is installed. */
final class EmiViewer implements RecipeViewer {
    @Override
    public boolean available() {
        return true;
    }

    @Override
    public void showRecipes(ItemStack stack) {
        EmiApi.displayRecipes(EmiStack.of(stack));
    }

    @Override
    public void showUses(ItemStack stack) {
        EmiApi.displayUses(EmiStack.of(stack));
    }

    /** The exclusion areas every mod has given EMI for this screen, except the one of the pinned quests ({@link QuestsEmiPlugin}). */
    @Override
    public List<Rect2i> obstacles(Screen screen) {
        List<Rect2i> out = new ArrayList<>();
        for (EmiExclusionArea<?> area : EmiExclusionAreas.fromClass.getOrDefault(screen.getClass(), List.of()))
            collect(area, screen, out);
        for (EmiExclusionArea<?> area : EmiExclusionAreas.generic)
            if (area != QuestsEmiPlugin.PINNED_QUESTS)
                collect(area, screen, out);
        return out;
    }

    @SuppressWarnings("unchecked")      // EMI keeps each area under the class of its screen
    private static void collect(EmiExclusionArea<?> area, Screen screen, List<Rect2i> out) {
        ((EmiExclusionArea<Screen>) area).addExclusionArea(screen,
                taken -> out.add(new Rect2i(taken.x(), taken.y(), taken.width(), taken.height())));
    }
}
