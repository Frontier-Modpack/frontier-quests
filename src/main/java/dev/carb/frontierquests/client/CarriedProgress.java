package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.QuestItemSources;
import dev.carb.frontierquests.api.view.TaskInfo;
import net.minecraft.client.Minecraft;

/**
 * What a delivery task shows as its count: what was already handed over plus what the player carries now (a task the
 * giver only looks at: the larger of the two), capped at the target. Without it the count stays 0 until Deliver is
 * pressed, though the items are in the pockets. Client thread only; the server counts the same way when delivering.
 */
final class CarriedProgress {
    private CarriedProgress() {}

    /** Whether the player has all this delivery still asks for, though the giver has not got it yet. */
    static boolean inHand(TaskInfo task, long delivered) {
        return task.kind() == TaskInfo.Kind.DELIVER && delivered < task.target() && shown(task, delivered) >= task.target();
    }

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
