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

public class ScrollList {
    public interface Row {
        int height();

        void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my);

        default boolean click(int button, int lx, int ly, int w) {
            return false;
        }
    }

    private static List<FormattedCharSequence> pendingText;
    private static ItemStack pendingItem = ItemStack.EMPTY;
    private static Style pendingStyle;
    private static int pendingX, pendingY;

    public static void hoverEffect(Style style, int mx, int my) {
        pendingText = null;
        pendingItem = ItemStack.EMPTY;
        pendingStyle = style;
        pendingX = mx;
        pendingY = my;
    }

    public static void tooltip(Font font, Component text, int mx, int my) {
        pendingText = font.split(text, 200);
        pendingItem = ItemStack.EMPTY;
        pendingStyle = null;
        pendingX = mx;
        pendingY = my;
    }

    public static void tooltip(ItemStack stack, int mx, int my) {
        pendingText = null;
        pendingStyle = null;
        pendingItem = stack;
        pendingX = mx;
        pendingY = my;
    }

    public static void flushTooltip(GuiGraphics g) {
        flushTooltip(g, 1f);
    }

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

    public ScrollList(int x, int y, int w, int h) {
        setBounds(x, y, w, h);
    }

    public void setBounds(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        scroll = clamp(scroll);
    }

    public void setRows(List<Row> rows, boolean resetScroll) {
        this.rows = List.copyOf(rows);
        int total = 0;
        for (Row row : rows)
            total += row.height();
        contentHeight = total;
        scroll = resetScroll ? 0 : clamp(scroll);
    }

    public int scroll() {
        return scroll;
    }

    public void setScroll(int pixels) {
        scroll = clamp(pixels);
    }

    public int width() {
        return w;
    }

    public int height() {
        return h;
    }

    public boolean contains(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(value, Math.max(0, contentHeight - h)));
    }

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

    public boolean mouseScrolled(double mx, double my, double delta) {
        if (!contains(mx, my) || contentHeight <= h)
            return false;
        scroll = clamp(scroll - (int) Math.signum(delta) * 18);
        return true;
    }
}
