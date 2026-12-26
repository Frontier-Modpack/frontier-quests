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

/**
 * A screen drawn a few GUI Scale steps bigger or smaller than the rest of the game, as if the GUI
 * Scale were higher or lower while it is open: the journal pages ({@link JournalPageScreen}) and the townsfolk's talk
 * window, each with its own {@link TextSize} in the client config. The step never goes below GUI Scale 1 nor above the
 * largest scale the window allows, so the page is never smaller than the game's own smallest GUI (320 x 240).
 * <p>
 * The page is laid out in its own "page space" ({@link #width} and {@link #height} are that space's size); drawing is
 * scaled by {@link #scale()} and every mouse position is divided by it before it reaches the page, so pages and their
 * widgets only ever see page coordinates. Pages override {@link #initPage}, {@link #renderPage} and the
 * {@code page...} mouse methods instead of the usual ones. Lists clip with {@link PoseScissor}; tooltips are drawn at
 * the normal size, where the mouse is. The size is read at every layout, so a change in the config shows the next
 * time the screen opens.
 */
public abstract class ScaledScreen extends Screen {
    private float scale = 1f;

    protected ScaledScreen(Component title) {
        super(title);
    }

    /** How much bigger or smaller this screen is drawn; read at every layout. */
    protected abstract TextSize textSize();

    /** The GUI Scale a {@code size} draws at: the game's, moved by its steps, between 1 and the window's largest. */
    public static int guiScaleFor(TextSize size) {
        Minecraft mc = Minecraft.getInstance();
        Window window = mc.getWindow();
        int gui = (int) Math.round(window.getGuiScale());
        if (size.steps == 0)
            return gui;
        int largest = window.calculateScale(0, mc.isEnforceUnicode());
        return Math.clamp(gui + size.steps, 1, Math.max(gui, largest));
    }

    /** Page space to screen for a {@code size}: below 1 when smaller, above 1 when bigger. */
    public static float factor(TextSize size) {
        return (float) (guiScaleFor(size) / Minecraft.getInstance().getWindow().getGuiScale());
    }

    /** The factor this page was laid out with. */
    protected final float scale() {
        return scale;
    }

    /** Lays the page out in page space; every rebuild (opening, resize, GUI scale change) passes here. */
    @Override
    protected final void init() {
        Window window = minecraft.getWindow();
        int gui = guiScaleFor(textSize());
        scale = (float) (gui / window.getGuiScale());
        if (scale != 1f) {      // the size the screen would have at that GUI Scale
            width = (int) Math.ceil(window.getWidth() / (double) gui);
            height = (int) Math.ceil(window.getHeight() / (double) gui);
        } else {
            width = window.getGuiScaledWidth();
            height = window.getGuiScaledHeight();
        }
        initPage();
    }

    /** The page's {@code init}: {@link #width} and {@link #height} are already the page space. */
    protected abstract void initPage();

    @Override
    public final void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1f);
        renderPage(g, pageMouse(mouseX, true), pageMouse(mouseY, false), partialTick);
        g.pose().popPose();
        ScrollList.flushTooltip(g, scale);     // at the normal size, outside the scaled pose
    }

    /** The page's {@code render}, in page space; the default draws the background and the widgets. */
    protected void renderPage(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
    }

    /**
     * The mouse in page space. The whole pixel the game passes would lose up to a page pixel once divided, so the
     * exact position is read from the mouse when it is the one passed (another screen drawing this one behind may not).
     */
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

    /**
     * Widget and page tooltips are drawn after {@link #render}, at the normal size and with the mouse on the screen:
     * their positioner is given the page space (where the widgets' rectangles are) and its answer is brought back.
     */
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

    // --- input: the mouse is brought into page space here, once, for the page and all its widgets ---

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

    /** {@code mouseClicked} in page space. */
    protected boolean pageMouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** {@code mouseReleased} in page space. */
    protected boolean pageMouseReleased(double mouseX, double mouseY, int button) {
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** {@code mouseDragged} in page space. */
    protected boolean pageMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    /** {@code mouseScrolled} in page space. */
    protected boolean pageMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** {@code mouseMoved} in page space. */
    protected void pageMouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY);
    }

    /** {@code isMouseOver} in page space. */
    protected boolean pageIsMouseOver(double mouseX, double mouseY) {
        return super.isMouseOver(mouseX, mouseY);
    }
}
