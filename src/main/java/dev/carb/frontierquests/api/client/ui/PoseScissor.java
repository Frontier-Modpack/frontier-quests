package dev.carb.frontierquests.api.client.ui;

import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * {@link GuiGraphics#enableScissor} takes screen coordinates and ignores the pose: a list drawn inside a scaled or
 * moved pose (a {@link ScaledScreen}, such as the journal) would be clipped in the wrong place. This
 * passes the rectangle through the current pose first; with the usual identity pose it is the same call.
 */
public final class PoseScissor {
    private PoseScissor() {}

    /** Clips to the rectangle given in the pose's coordinates; close with {@link GuiGraphics#disableScissor}. */
    public static void enable(GuiGraphics g, int minX, int minY, int maxX, int maxY) {
        Matrix4f pose = g.pose().last().pose();
        Vector3f from = pose.transformPosition(new Vector3f(minX, minY, 0));
        Vector3f to = pose.transformPosition(new Vector3f(maxX, maxY, 0));
        g.enableScissor(Math.round(Math.min(from.x, to.x)), Math.round(Math.min(from.y, to.y)),
                Math.round(Math.max(from.x, to.x)), Math.round(Math.max(from.y, to.y)));
    }
}
