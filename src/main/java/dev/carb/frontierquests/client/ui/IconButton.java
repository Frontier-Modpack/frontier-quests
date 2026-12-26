package dev.carb.frontierquests.client.ui;

import dev.carb.frontierquests.api.client.ui.Rows;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * A small square button with a 12x12 sprite instead of text (sprites from {@code tools/gen_journal_icons.py}).
 * The message is only for narration: the name goes in the tooltip. {@code selected} draws a gold frame, for
 * toggles that are on (a pinned quest).
 */
public class IconButton extends Button {
    public static final int ICON = 12;
    private ResourceLocation icon;
    private boolean selected;

    public IconButton(int x, int y, int size, ResourceLocation icon, Component name, OnPress onPress) {
        super(x, y, size, size, name, onPress, DEFAULT_NARRATION);
        this.icon = icon;
    }

    public void setIcon(ResourceLocation icon) {
        this.icon = icon;
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderWidget(g, mouseX, mouseY, partialTick);
        if (selected)
            g.renderOutline(getX(), getY(), width, height, Rows.GOLD);
    }

    /** The icon where a button draws its text, dimmed when inactive. */
    @Override
    public void renderString(GuiGraphics g, Font font, int color) {
        float shade = active ? 1f : 0.45f;
        g.setColor(shade, shade, shade, alpha);
        g.blitSprite(icon, getX() + (width - ICON) / 2, getY() + (height - ICON) / 2, ICON, ICON);
        g.setColor(1f, 1f, 1f, 1f);
    }
}
