package dev.carb.frontierquests.api;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

public interface DeliveryTask extends TaskDef {
    Optional<String> giver();
    default Optional<String> orGiver() { return Optional.empty(); }
    default boolean takenBy(String present) {
        return giver().filter(g -> Givers.answersFor(present, g)).isPresent()
                || orGiver().filter(g -> Givers.answersFor(present, g)).isPresent();
    }
    Optional<Boolean> consume();
    long count(ServerPlayer player);
    long take(ServerPlayer player, long max);
    default long deliver(ServerPlayer player, String quest, int task, long max, boolean consume) {
        return consume ? take(player, max) : Math.min(max, count(player));
    }
    default ItemStack icon() { return ItemStack.EMPTY; }
    default Component subject() { return Component.empty(); }
}
