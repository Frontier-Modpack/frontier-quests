package dev.carb.frontierquests.client;

import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * The recipe viewer a click on an {@code <item>} in a quest text opens. The default does nothing (the hover
 * tooltip is all there is); {@link EmiViewer} is used when EMI is installed. Always goes through the viewer's
 * public API, never reflection; its classes are only touched after {@code ModList.isLoaded}.
 */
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

    /** Shows how the item is made. */
    void showRecipes(ItemStack stack);

    /** Shows what the item is used for. */
    void showUses(ItemStack stack);

    /** The viewer in use, chosen once. */
    static RecipeViewer get() {
        return Holder.INSTANCE;
    }

    /** Lazy holder: EmiViewer is only instantiated (and so its EMI references only linked) when EMI is there. */
    final class Holder {
        private static final RecipeViewer INSTANCE = ModList.get().isLoaded("emi") ? new EmiViewer() : NONE;

        private Holder() {}
    }
}
