package dev.carb.frontierquests.client;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiStack;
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
}
