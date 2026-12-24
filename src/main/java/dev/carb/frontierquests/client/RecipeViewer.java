package dev.carb.frontierquests.client;

import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

public interface RecipeViewer {
    RecipeViewer NONE = new RecipeViewer() {
        @Override
        public boolean available() {
            return false;
        }

        @Override
        public void showRecipes(ItemStack stack) {}

        @Override
        public void showUses(ItemStack stack) {}
    };

    boolean available();

    void showRecipes(ItemStack stack);

    void showUses(ItemStack stack);

    static RecipeViewer get() {
        return Holder.INSTANCE;
    }

    final class Holder {
        private static final RecipeViewer INSTANCE = ModList.get().isLoaded("emi") ? new EmiViewer() : NONE;

        private Holder() {}
    }
}
