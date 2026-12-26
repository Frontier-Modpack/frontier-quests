package dev.carb.frontierquests.api.client.ui;

import java.util.List;
import java.util.ArrayList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/**
 * A rectangle of rows that scrolls with the mouse wheel. Rows are built once (when the content changes), not per
 * frame; rendering walks them and clips to the rectangle. Used by the journal's three columns and by
 * {@link dev.carb.frontierquests.client.QuestPagePane}.
 */
public class ScrollList {
    /** One line of content. Heights are fixed when the row is built. */
    public interface Row {
        int height();

        /** Draws the row at (x, y) in a column {@code w} wide; {@code hovered}: the mouse is over it (mx, my in screen space). */
        void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my);

        /** A click at (lx, ly) relative to the row's top left; true if it did something. */
        default boolean click(int button, int lx, int ly, int w) {
            return false;
        }
    }

    /**
     * The tooltip asked for during this frame. Rows draw inside a scissor rectangle, which would clip it to the
     * column, and before the screen's buttons, which would cover it: rows only record it here and the screen
     * draws it with {@link #flushTooltip} at the very end of {@code render}.
     */
    private static List<FormattedCharSequence> pendingText;
    private static ItemStack pendingItem = ItemStack.EMPTY;
    private static Style pendingStyle;
    private static int pendingX, pendingY;

    /** The hover of a styled piece of text (an inline item, say): deferred like the other tooltips. */
    public static void hoverEffect(Style style, int mx, int my) {
        pendingText = null;
        pendingItem = ItemStack.EMPTY;
        pendingStyle = style;
        pendingX = mx;
        pendingY = my;
    }

    /** Queues a text tooltip, drawn by {@link #flushTooltip}. */
    public static void tooltip(Font font, Component text, int mx, int my) {
        pendingText = font.split(text, 200);
        pendingItem = ItemStack.EMPTY;
        pendingStyle = null;
        pendingX = mx;
        pendingY = my;
    }

    /** Queues an item tooltip, drawn by {@link #flushTooltip}. */
    public static void tooltip(ItemStack stack, int mx, int my) {
        pendingText = null;
        pendingStyle = null;
        pendingItem = stack;
        pendingX = mx;
        pendingY = my;
    }

    /** Draws the tooltip a row asked for this frame, on top of everything; call last in the screen's render. */
    public static void flushTooltip(GuiGraphics g) {
        flushTooltip(g, 1f);
    }

    /**
     * As above for rows laid out in a page drawn at {@code scale} ({@link ScaledScreen}, which calls it after the
     * scaled pose): the tooltip comes at the normal size, where the mouse is on the screen.
     */
    public static void flushTooltip(GuiGraphics g, float scale) {
        Font font = Minecraft.getInstance().font;
        if (scale != 1f) {
            pendingX = Math.round(pendingX * scale);
            pendingY = Math.round(pendingY * scale);
        }
        if (pendingText != null)
            g.renderTooltip(font, pendingText, pendingX, pendingY);
        else if (!pendingItem.isEmpty())
            itemTooltip(g, font, pendingItem, pendingX, pendingY);
        else if (pendingStyle != null) {
            HoverEvent hover = pendingStyle.getHoverEvent();
            HoverEvent.ItemStackInfo info = hover == null ? null : hover.getValue(HoverEvent.Action.SHOW_ITEM);
            if (info == null) {
                g.renderComponentHoverEffect(font, pendingStyle, pendingX, pendingY);
            } else {
                itemTooltip(g, font, info.getItemStack(), pendingX, pendingY);
            }
        }
        pendingStyle = null;
        pendingText = null;
        pendingItem = ItemStack.EMPTY;
    }

    private static void itemTooltip(GuiGraphics g, Font font, ItemStack stack, int mx, int my) {
        var lines = new ArrayList<>(Screen.getTooltipFromItem(Minecraft.getInstance(), stack));
        g.renderTooltip(font, lines, stack.getTooltipImage(), stack, mx, my);
    }

    private int x, y, w, h;
    private List<Row> rows = List.of();
    private int contentHeight;
    private int scroll;

    /** A list in this rectangle. */
    public ScrollList(int x, int y, int w, int h) {
        setBounds(x, y, w, h);
    }

    /** Moves and resizes the list. */
    public void setBounds(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        scroll = clamp(scroll);
    }

    /** Replaces the rows; the scroll position stays (clamped) unless {@code resetScroll}. */
    public void setRows(List<Row> rows, boolean resetScroll) {
        this.rows = List.copyOf(rows);
        int total = 0;
        for (Row row : rows)
            total += row.height();
        contentHeight = total;
        scroll = resetScroll ? 0 : clamp(scroll);
    }

    /** The scroll position in pixels, for screens that remember where the reader left them. */
    public int scroll() {
        return scroll;
    }

    /** Scrolls to a saved position (kept inside the content). */
    public void setScroll(int pixels) {
        scroll = clamp(pixels);
    }

    /** Width in pixels. */
    public int width() {
        return w;
    }

    /** Height in pixels. */
    public int height() {
        return h;
    }

    /** Whether the point is inside the list. */
    public boolean contains(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(value, Math.max(0, contentHeight - h)));
    }

    /** Draws the visible rows. */
    public void render(GuiGraphics g, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        PoseScissor.enable(g, x, y, x + w, y + h);
        int ry = y - scroll;
        boolean inside = contains(mx, my);
        for (Row row : rows) {
            int rh = row.height();
            if (ry + rh > y && ry < y + h)
                row.render(g, font, x, ry, w, inside && my >= ry && my < ry + rh, mx, my);
            ry += rh;
            if (ry >= y + h)
                break;
        }
        g.disableScissor();
        if (contentHeight > h) {
            int barH = Math.max(8, h * h / contentHeight);
            int barY = y + (int) ((long) (h - barH) * scroll / (contentHeight - h));
            g.fill(x + w - 2, y, x + w, y + h, 0x40000000);
            g.fill(x + w - 2, barY, x + w, barY + barH, 0xFFB08A48);
        }
    }

    /** Handles a click; true if it landed in a row that took it. */
    public boolean mouseClicked(double mx, double my, int button) {
        if (!contains(mx, my))
            return false;
        int ry = y - scroll;
        for (Row row : rows) {
            int rh = row.height();
            if (my >= ry && my < ry + rh)
                return row.click(button, (int) mx - x, (int) my - ry, w);
            ry += rh;
        }
        return false;
    }

    /** Scrolls the list; true when it moved. */
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (!contains(mx, my) || contentHeight <= h)
            return false;
        scroll = clamp(scroll - (int) Math.signum(delta) * 18);
        return true;
    }
}
