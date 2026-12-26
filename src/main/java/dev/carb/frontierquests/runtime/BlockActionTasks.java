package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.event.DepositHarvestedEvent;
import dev.carb.frontierquests.api.CustomQuestHarvest;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.task.BreakBlockTask;
import dev.carb.frontierquests.api.task.PlaceBlockTask;
import dev.carb.frontierquests.api.task.UseBlockTask;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Runtime listeners for player block actions. */
public final class BlockActionTasks {
    private BlockActionTasks() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BlockEvent.BreakEvent.class, BlockActionTasks::broken);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BlockEvent.EntityPlaceEvent.class, BlockActionTasks::placed);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerInteractEvent.RightClickBlock.class, BlockActionTasks::used);
        NeoForge.EVENT_BUS.addListener(DepositHarvestedEvent.class, BlockActionTasks::depositHarvested);
    }

    private static void used(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getHand() != InteractionHand.MAIN_HAND
                || event.getUseBlock() == net.neoforged.neoforge.common.util.TriState.FALSE
                || !(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || event.getLevel().isClientSide)
            return;
        BlockPos pos = event.getPos();
        var state = event.getLevel().getBlockState(pos);
        var held = event.getItemStack();
        QuestRuntime.hit(player, UseBlockTask.TYPE, def -> matchesUse(def, state, pos, held), 1);
        QuestRuntime.startFromEvent(player, UseBlockTask.TYPE, def -> matchesUse(def, state, pos, held));
    }

    private static boolean matchesUse(TaskDef def, net.minecraft.world.level.block.state.BlockState state,
                                      BlockPos pos, net.minecraft.world.item.ItemStack held) {
        return def instanceof UseBlockTask task
                && task.block().matches(state.getBlock().builtInRegistryHolder())
                && task.pos().map(pos::equals).orElse(true)
                && task.item().map(m -> m.matches(held)).orElse(true);
    }

    private static void broken(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getPlayer() instanceof ServerPlayer player) || player instanceof FakePlayer
                || !(event.getLevel() instanceof ServerLevel))
            return;
        // Persistent deposits emit their own event after a yield unit is harvested. Their BreakEvent may be
        // canceled as part of the block's non-removal behavior, and counting an uncanceled one here would double it.
        if (event.getState().getBlock() instanceof CustomQuestHarvest)
            return;
        QuestRuntime.hit(player, BreakBlockTask.TYPE,
                def -> def instanceof BreakBlockTask task && task.block().matches(event.getState().getBlock().builtInRegistryHolder()), 1);
    }

    private static void depositHarvested(DepositHarvestedEvent event) {
        ServerPlayer player = event.player();
        if (player instanceof FakePlayer || player.level().isClientSide)
            return;
        QuestRuntime.hit(player, BreakBlockTask.TYPE,
                def -> def instanceof BreakBlockTask task && task.block().matches(event.state().getBlock().builtInRegistryHolder()), 1);
    }

    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || !(event.getLevel() instanceof ServerLevel level))
            return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            multi.getReplacedBlockSnapshots().forEach(snapshot -> countPlaced(player, level, snapshot.getPos()));
        } else {
            countPlaced(player, level, event.getPos());
        }
    }

    private static void countPlaced(ServerPlayer player, ServerLevel level, BlockPos pos) {
        var block = level.getBlockState(pos).getBlock().builtInRegistryHolder();
        var dimension = level.dimension();
        QuestRuntime.hit(player, PlaceBlockTask.TYPE,
                def -> def instanceof PlaceBlockTask task && task.block().matches(block) && task.contains(dimension, pos), 1);
    }
}
