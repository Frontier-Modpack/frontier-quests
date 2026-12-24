package dev.carb.frontierquests.api.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class PoseScissor {
    private PoseScissor() {}

    public static void enable(GuiGraphics g, int minX, int minY, int maxX, int maxY) {
        Matrix4f pose = g.pose().last().pose();
        Vector3f from = pose.transformPosition(new Vector3f(minX, minY, 0));
        Vector3f to = pose.transformPosition(new Vector3f(maxX, maxY, 0));
        g.enableScissor(Math.round(Math.min(from.x, to.x)), Math.round(Math.min(from.y, to.y)),
                Math.round(Math.max(from.x, to.x)), Math.round(Math.max(from.y, to.y)));
    }
}
