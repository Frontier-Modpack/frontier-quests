package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.QuestItemSources;
import dev.carb.frontierquests.api.view.TaskInfo;
import net.minecraft.client.Minecraft;

final class CarriedProgress {
    private CarriedProgress() {}

    static long shown(TaskInfo task, long delivered) {
        if (task.pooled() || task.kind() != TaskInfo.Kind.DELIVER || task.match().isEmpty() || delivered >= task.target())
            return delivered;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null)
            return delivered;
        long carried = QuestItemSources.count(mc.player, task.match().get());
        long total = task.mode() == TaskInfo.DeliverMode.SHOWN ? Math.max(delivered, carried)
                : delivered + Math.min(carried, Long.MAX_VALUE - delivered);
        return Math.min(task.target(), total);
    }
}
