package dev.carb.frontierquests.api;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** An objective handed to an NPC through the normal delivery button, including mod-defined items. */
public interface DeliveryTask extends TaskDef {
    Optional<String> giver();
    /** A second NPC who takes the items in the place of {@link #giver} (JSON {@code or_giver}); only with a giver. */
    default Optional<String> orGiver() { return Optional.empty(); }
    /** Whether the task names its own NPC and {@code present} takes the items: that NPC, the second one or a stand-in of theirs. */
    default boolean takenBy(String present) {
        return giver().filter(g -> Givers.answersFor(present, g)).isPresent()
                || orGiver().filter(g -> Givers.answersFor(present, g)).isPresent();
    }
    Optional<Boolean> consume();
    long count(ServerPlayer player);
    /** Removes at most max matching items and returns how many were actually removed. */
    long take(ServerPlayer player, long max);
    /** Context of a successful hand-over, available to tasks that preserve what was actually accepted. */
    default long deliver(ServerPlayer player, String quest, int task, long max, boolean consume) {
        return consume ? take(player, max) : Math.min(max, count(player));
    }
    default ItemStack icon() { return ItemStack.EMPTY; }
    default Component subject() { return Component.empty(); }
}
