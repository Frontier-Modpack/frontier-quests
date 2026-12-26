package dev.carb.frontierquests.api;

import dev.carb.frontierquests.runtime.QuestRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * Lets another mod hold an item reward back until the player can take it (for example money beyond what a wallet holds).
 * A held reward stays on the quest state, is not given elsewhere and goes out by itself when {@link #retry} finds room;
 * the other rewards of the quest go out at once. A gate may instead hand a refused reward over another way at once;
 * the reward then counts as given.
 */
public final class RewardHold {
    public interface Gate {
        /** Whether the player can take this reward stack now. Server thread only. */
        boolean accepts(ServerPlayer player, ItemStack stack);

        /** Called once when a reward is held back, for a sign (a sound) without chat. */
        default void held(ServerPlayer player, ItemStack stack) {}

        /**
         * Called when this gate refuses a stack, before it is held: true if the gate has handed the whole reward to the
         * player another way (and told it), so it counts as given and is never held. Server thread only.
         */
        default boolean redirect(ServerPlayer player, ItemStack stack) { return false; }
    }

    private static final List<Gate> GATES = new ArrayList<>();

    private RewardHold() {}

    /** Registers one gate during common setup. */
    public static void register(Gate gate) {
        GATES.add(Objects.requireNonNull(gate));
    }

    /** True when every registered gate lets the player take the stack now. */
    public static boolean accepts(ServerPlayer player, ItemStack stack) {
        for (Gate gate : GATES)
            if (!gate.accepts(player, stack))
                return false;
        return true;
    }

    /** The first gate that refuses the stack may hand it over another way; true if it did (never give it again). */
    public static boolean redirect(ServerPlayer player, ItemStack stack) {
        for (Gate gate : GATES)
            if (!gate.accepts(player, stack))
                return gate.redirect(player, stack);
        return false;
    }

    public static void held(ServerPlayer player, ItemStack stack) {
        for (Gate gate : GATES)
            gate.held(player, stack);
    }

    /** Gives the held rewards that fit now (call it when the player gained room). Server thread only. */
    public static void retry(ServerPlayer player) {
        QuestRuntime.grantHeld(player);
    }
}
