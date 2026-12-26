package dev.carb.frontierquests.api.event;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.Event;

/** Fired by the mod that owns deposits (through the API) after a player successfully harvests one unit from a persistent deposit block. */
public final class DepositHarvestedEvent extends Event {
    private final ServerPlayer player;
    private final ServerLevel level;
    private final BlockPos pos;
    private final BlockState state;
    private final ItemStack tool;

    public DepositHarvestedEvent(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
        this.player = player;
        this.level = level;
        this.pos = pos.immutable();
        this.state = state;
        this.tool = tool.copy();
    }

    public ServerPlayer player() { return player; }
    public ServerLevel level() { return level; }
    public BlockPos pos() { return pos; }
    public BlockState state() { return state; }
    public ItemStack tool() { return tool; }
}
