package dev.carb.frontierquests.api.client.ui;

import static dev.carb.frontierquests.api.client.ui.Rows.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** A task: a check box, its wrapped description, an optional item icon, the count at the right and grey hints under it. */
final class TaskRow implements ScrollList.Row {
    private final boolean done;
    private final ItemStack icon;
    private final @Nullable Component iconName;
    private final List<List<Glyph>> glyphs = new ArrayList<>();
    private final List<FormattedCharSequence> lines;
    private final List<FormattedCharSequence> hints;
    private final @Nullable String progress;
    private final @Nullable Consumer<String> onQuest;
    private final @Nullable Runnable onCheck;

    TaskRow(Font font, boolean done, List<FormattedCharSequence> lines, List<FormattedCharSequence> hints, ItemStack icon,
            @Nullable Component iconName, @Nullable String progress, @Nullable Consumer<String> onQuest, @Nullable Runnable onCheck) {
        this.onCheck = onCheck;
        this.done = done;
        this.icon = icon;
        this.iconName = iconName;
        for (FormattedCharSequence line : lines)
            glyphs.add(glyphs(font, line));
        this.lines = lines;
        this.hints = hints;
        this.progress = progress;
        this.onQuest = onQuest;
    }

    @Override
    public int height() {
        return Math.max(LINE, lines.size() * LINE) + hints.size() * (LINE - 1) + 3;
    }

    @Override
    public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
        drawCheck(g, x + 2, y, done);
        if (onCheck != null && hovered)
            g.fill(x + 3, y + 1, x + 10, y + 8, 0x40FFFFFF);
        int tx = x + 16 + textShift();
        int color = done ? GREEN : TEXT;
        if (!icon.isEmpty())
            drawIcon(g, icon, x + 16, y);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), tx, y + i * LINE, color, false);
            for (Glyph glyph : glyphs.get(i))
                drawIcon(g, glyph.stack(), tx + glyph.x() + 1, y + i * LINE);
        }
        if (progress != null)
            g.drawString(font, progress, x + w - 4 - font.width(progress), y, done ? GREEN : MUTED, false);
        int hy = y + Math.max(LINE, lines.size() * LINE);
        for (int i = 0; i < hints.size(); i++)
            g.drawString(font, hints.get(i), x + 16, hy + i * (LINE - 1), MUTED, false);
        if (hovered && !icon.isEmpty() && mx >= x + 16 && mx < x + 16 + TASK_ICON && my >= y && my < y + LINE) {
            // the item the task is about, named on hover
            if (iconName != null)
                ScrollList.tooltip(font, iconName, mx, my);
            else
                ScrollList.tooltip(icon, mx, my);
        } else if (hovered) {
            Style style = styleAt(font, mx - tx, my - y);
            if (style != null)
                ScrollList.hoverEffect(style, mx, my);
        }
    }

    private int textShift() {
        return icon.isEmpty() ? 0 : TASK_ICON;
    }

    @Nullable
    private Style styleAt(Font font, int lx, int ly) {
        int line = ly / LINE;
        return line >= 0 && line < lines.size() ? font.getSplitter().componentStyleAtWidth(lines.get(line), lx) : null;
    }

    @Override
    public boolean click(int button, int lx, int ly, int w) {
        if (button != 0)
            return false;
        // A link in the text (item, quest) keeps its own click; anywhere else on the row ticks a checkmark task.
        if (lx >= 14 && clickStyle(styleAt(Minecraft.getInstance().font, lx - 16 - textShift(), ly), Screen.hasShiftDown(), onQuest))
            return true;
        if (onCheck != null) {
            onCheck.run();
            return true;
        }
        return false;
    }
}
