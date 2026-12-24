package dev.carb.frontierquests.api;

import dev.carb.frontierquests.runtime.QuestRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public final class RewardHold {
    public interface Gate {
        boolean accepts(ServerPlayer player, ItemStack stack);

        default void held(ServerPlayer player, ItemStack stack) {}

        default boolean redirect(ServerPlayer player, ItemStack stack) { return false; }
    }

    private static final List<Gate> GATES = new ArrayList<>();

    private RewardHold() {}

    public static void register(Gate gate) {
        GATES.add(Objects.requireNonNull(gate));
    }

    public static boolean accepts(ServerPlayer player, ItemStack stack) {
        for (Gate gate : GATES)
            if (!gate.accepts(player, stack))
                return false;
        return true;
    }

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

    public static void retry(ServerPlayer player) {
        QuestRuntime.grantHeld(player);
    }
}
