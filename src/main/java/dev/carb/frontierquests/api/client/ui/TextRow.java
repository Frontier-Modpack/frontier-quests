package dev.carb.frontierquests.api.client.ui;

import static dev.carb.frontierquests.api.client.ui.Rows.*;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

/** One wrapped line of text; inline item icons are drawn over their placeholder glyphs and styled links are clickable. */
final class TextRow implements ScrollList.Row {
    private final List<Glyph> glyphs;
    private final FormattedCharSequence line;
    private final int indent;
    private final int height;
    private final @Nullable Consumer<String> onQuest;

    TextRow(Font font, FormattedCharSequence line, int indent, @Nullable Consumer<String> onQuest) {
        this.line = line;
        this.glyphs = glyphs(font, line);
        this.indent = indent;
        this.onQuest = onQuest;
        this.height = isEmpty(line) ? LINE / 2 : LINE;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
        Style under = hovered ? font.getSplitter().componentStyleAtWidth(line, mx - x - indent) : null;
        if (under != null && under.getClickEvent() != null
                && under.getClickEvent().getAction() == net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND)
            highlightLink(g, font, under, x + indent, y);   // a link (a zone): a soft glow behind the whole word
        g.drawString(font, line, x + indent, y, TEXT, false);
        for (Glyph glyph : glyphs)
            drawIcon(g, glyph.stack(), x + indent + glyph.x() + 1, y);
        if (hovered) {
            Style style = font.getSplitter().componentStyleAtWidth(line, mx - x - indent);
            if (style != null)
                ScrollList.hoverEffect(style, mx, my);
        }
    }

    /** A translucent teal box behind the run of characters that share the hovered link's style. */
    private void highlightLink(GuiGraphics g, Font font, Style link, int x0, int y) {
        int[] span = {-1, 0, 0};    // start, end, running width
        line.accept((i, style, cp) -> {
            int w = font.width(FormattedCharSequence.codepoint(cp, style));
            if (style.equals(link)) {
                if (span[0] < 0) span[0] = span[2];
                span[1] = span[2] + w;
            }
            span[2] += w;
            return true;
        });
        if (span[0] >= 0)
            g.fill(x0 + span[0] - 1, y - 1, x0 + span[1] + 1, y + 9, 0x554FD6D0);
    }

    @Override
    public boolean click(int button, int lx, int ly, int w) {
        Style style = Minecraft.getInstance().font.getSplitter().componentStyleAtWidth(line, lx - indent);
        return button == 0 && clickStyle(style, Screen.hasShiftDown(), onQuest);
    }
}
