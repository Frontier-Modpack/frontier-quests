package dev.carb.frontierquests.api.task;

import dev.carb.frontierquests.api.TaskDef;
import net.minecraft.server.level.ServerPlayer;

public interface PlaceTask extends TaskDef {
    boolean holds(ServerPlayer player);
}
