package dev.carb.frontierquests.api.client.ui;

import com.mojang.blaze3d.platform.Window;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Vector2i;

public abstract class ScaledScreen extends Screen {
    private float scale = 1f;

    protected ScaledScreen(Component title) {
        super(title);
    }

    protected abstract TextSize textSize();

    public static int guiScaleFor(TextSize size) {
        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();
        int gui = (int) Math.round(window.getGuiScale());
        if (size.steps == 0)
            return gui;
        int largest = window.calculateScale(0, mc.isEnforceUnicode());
        return Math.clamp(gui + size.steps, 1, Math.max(gui, largest));
    }

    public static float factor(TextSize size) {
        return (float) (guiScaleFor(size) / Minecraft.getInstance().getWindow().getGuiScale());
    }

    protected final float scale() {
        return scale;
    }

    @Override
    protected final void init() {
        Window window = minecraft.getWindow();
        int gui = guiScaleFor(textSize());
        scale = (float) (gui / window.getGuiScale());
        if (scale != 1f) {
            width = (int) Math.ceil(window.getWidth() / (double) gui);
            height = (int) Math.ceil(window.getHeight() / (double) gui);
        } else {
            width = window.getGuiScaledWidth();
            height = window.getGuiScaledHeight();
        }
        initPage();
    }

    protected abstract void initPage();

    @Override
    public final void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1f);
        renderPage(g, pageMouse(mouseX, true), pageMouse(mouseY, false), partialTick);
        g.pose().popPose();
        ScrollList.flushTooltip(g, scale);
    }

    protected void renderPage(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
    }

    private int pageMouse(int screen, boolean horizontal) {
        if (scale == 1f)
            return screen;
        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();
        double exact = horizontal
                ? mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth()
                : mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight();
        return (int) Math.floor((Math.floor(exact) == screen ? exact : screen) / scale);
    }

    @Override
    public void setTooltipForNextRenderPass(List<FormattedCharSequence> tooltip, ClientTooltipPositioner positioner, boolean override) {
        super.setTooltipForNextRenderPass(tooltip, scale == 1f ? positioner : inPageSpace(positioner), override);
    }

    private ClientTooltipPositioner inPageSpace(ClientTooltipPositioner positioner) {
        return (screenWidth, screenHeight, mouseX, mouseY, tooltipWidth, tooltipHeight) -> {
            var at = positioner.positionTooltip(width, height, (int) (mouseX / scale), (int) (mouseY / scale),
                    (int) Math.ceil(tooltipWidth / scale), (int) Math.ceil(tooltipHeight / scale));
            return new Vector2i(Math.round(at.x() * scale), Math.round(at.y() * scale));
        };
    }

    @Override
    public final boolean mouseClicked(double mouseX, double mouseY, int button) {
        return pageMouseClicked(mouseX / scale, mouseY / scale, button);
    }

    @Override
    public final boolean mouseReleased(double mouseX, double mouseY, int button) {
        return pageMouseReleased(mouseX / scale, mouseY / scale, button);
    }

    @Override
    public final boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return pageMouseDragged(mouseX / scale, mouseY / scale, button, dragX / scale, dragY / scale);
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return pageMouseScrolled(mouseX / scale, mouseY / scale, scrollX, scrollY);
    }

    @Override
    public final void mouseMoved(double mouseX, double mouseY) {
        pageMouseMoved(mouseX / scale, mouseY / scale);
    }

    @Override
    public final boolean isMouseOver(double mouseX, double mouseY) {
        return pageIsMouseOver(mouseX / scale, mouseY / scale);
    }

    protected boolean pageMouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button);
    }

    protected boolean pageMouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(mouseX, mouseY, button);
    }

    protected boolean pageMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    protected boolean pageMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    protected void pageMouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY);
    }

    protected boolean pageIsMouseOver(double mouseX, double mouseY) {
        return super.isMouseOver(mouseX, mouseY);
    }
}
