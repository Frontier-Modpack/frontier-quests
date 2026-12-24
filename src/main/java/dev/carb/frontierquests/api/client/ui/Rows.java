package dev.carb.frontierquests.api.client.ui;

import dev.carb.frontierquests.client.RecipeViewer;
import dev.carb.frontierquests.api.text.Markup;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class Rows {
    public static final int LINE = 10;
    public static final int GOLD = 0xFFD8A838;
    public static final int TEXT = 0xFFE6E0D0;
    public static final int MUTED = 0xFF8F8878;
    public static final int GREEN = 0xFF6FD06F;

    private Rows() {}

    public static ScrollList.Row spacer(int height) {
        return new ScrollList.Row() {
            @Override
            public int height() {
                return height;
            }

            @Override
            public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {}
        };
    }

    static boolean clickStyle(@Nullable Style style, boolean shift, @Nullable Consumer<String> onQuest) {
        if (style == null)
            return false;
        ClickEvent click = style.getClickEvent();
        if (click != null && click.getAction() == ClickEvent.Action.CHANGE_PAGE && click.getValue().startsWith(Markup.QUEST_LINK)) {
            if (onQuest != null)
                onQuest.accept(click.getValue().substring(Markup.QUEST_LINK.length()));
            return onQuest != null;
        }
        HoverEvent hover = style.getHoverEvent();
        if (hover != null && hover.getAction() == HoverEvent.Action.SHOW_ITEM) {
            HoverEvent.ItemStackInfo info = hover.getValue(HoverEvent.Action.SHOW_ITEM);
            RecipeViewer viewer = RecipeViewer.get();
            if (info != null && viewer.available()) {
                ItemStack stack = info.getItemStack();
                if (shift)
                    viewer.showUses(stack);
                else
                    viewer.showRecipes(stack);
                return true;
            }
        }
        Screen screen = Minecraft.getInstance().screen;
        return screen != null && screen.handleComponentClicked(style);
    }

    public static List<ScrollList.Row> wrap(Font font, Component text, int width, int indent, @Nullable Consumer<String> onQuest) {
        List<ScrollList.Row> rows = new ArrayList<>();
        for (FormattedCharSequence line : font.split(text, Math.max(20, width - indent)))
            rows.add(new TextRow(font, line, indent, onQuest));
        return rows;
    }

    public static List<ScrollList.Row> wrapWithSprite(Font font, ResourceLocation sprite, Component text, int width, int indent,
            @Nullable Consumer<String> onQuest) {
        List<ScrollList.Row> rows = wrap(font, text, width, indent + SPRITE_NOTE + 3, onQuest);
        if (!rows.isEmpty()) {
            ScrollList.Row first = rows.get(0);
            rows.set(0, new ScrollList.Row() {
                @Override
                public int height() {
                    return first.height();
                }

                @Override
                public void render(GuiGraphics g, Font f, int x, int y, int w, boolean hovered, int mx, int my) {
                    g.blitSprite(sprite, x + indent, y - 1, SPRITE_NOTE, SPRITE_NOTE);
                    first.render(g, f, x, y, w, hovered, mx, my);
                }

                @Override
                public boolean click(int button, int lx, int ly, int w) {
                    return first.click(button, lx, ly, w);
                }
            });
        }
        return rows;
    }

    private static final int SPRITE_NOTE = 9;

    static boolean isEmpty(FormattedCharSequence seq) {
        boolean[] any = {false};
        seq.accept((i, style, cp) -> !(any[0] = true));
        return !any[0];
    }

    public record Glyph(int x, ItemStack stack) {}

    public static List<Glyph> glyphs(Font font, FormattedCharSequence line) {
        boolean[] any = {false};
        line.accept((i, style, cp) -> {
            any[0] |= cp == 0xE000 && Markup.ICON_FONT.equals(style.getFont());
            return !any[0];
        });
        if (!any[0])
            return List.of();
        List<Glyph> out = new ArrayList<>(2);
        int[] x = {0};
        line.accept((i, style, cp) -> {
            if (cp == 0xE000 && Markup.ICON_FONT.equals(style.getFont()) && style.getHoverEvent() != null
                    && style.getHoverEvent().getAction() == HoverEvent.Action.SHOW_ITEM) {
                HoverEvent.ItemStackInfo info = style.getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM);
                if (info != null)
                    out.add(new Glyph(x[0], info.getItemStack()));
            }
            x[0] += font.width(FormattedCharSequence.codepoint(cp, style));
            return true;
        });
        return List.copyOf(out);
    }

    private static void drawSmallIcon(GuiGraphics g, ItemStack stack, int x, int y, int size) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(size / 16f, size / 16f, 1f);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    public static void drawIcon(GuiGraphics g, ItemStack stack, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(9f / 16f, 9f / 16f, 1f);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    public static ScrollList.Row task(Font font, boolean done, Component label, @Nullable String progress, @Nullable Component hint,
                                      int width, @Nullable Consumer<String> onQuest) {
        return task(font, done, label, ItemStack.EMPTY, progress, hint, width, onQuest);
    }

    public static ScrollList.Row task(Font font, boolean done, Component label, ItemStack icon, @Nullable String progress,
                                      @Nullable Component hint, int width, @Nullable Consumer<String> onQuest) {
        return task(font, done, label, icon, progress, hint, width, onQuest, null);
    }

    public static ScrollList.Row task(Font font, boolean done, Component label, ItemStack icon, @Nullable String progress,
                                      @Nullable Component hint, int width, @Nullable Consumer<String> onQuest, @Nullable Runnable onCheck) {
        return task(font, done, label, icon, null, progress, hint, width, onQuest, onCheck);
    }

    public static ScrollList.Row task(Font font, boolean done, Component label, ItemStack icon, @Nullable Component iconName,
                                      @Nullable String progress, @Nullable Component hint, int width, @Nullable Consumer<String> onQuest,
                                      @Nullable Runnable onCheck) {
        int progressWidth = progress == null ? 0 : font.width(progress) + 6;
        int iconWidth = icon.isEmpty() ? 0 : TASK_ICON;
        List<FormattedCharSequence> lines = font.split(label, Math.max(30, width - 16 - iconWidth - progressWidth - 4));
        List<FormattedCharSequence> hints = hint == null ? List.of() : font.split(hint, Math.max(30, width - 16 - 4));
        return new TaskRow(font, done, lines, hints, icon, iconName, progress, onQuest, onCheck);
    }

    static final int TASK_ICON = 11;

    public static void drawCheck(GuiGraphics g, int x, int y, boolean done) {
        g.renderOutline(x, y, 9, 9, done ? GREEN : 0xFF9A8458);
        if (done) {
            int[][] tick = {{2, 4}, {3, 5}, {4, 6}, {5, 5}, {6, 4}, {7, 3}, {7, 2}};
            for (int[] p : tick)
                g.fill(x + p[0] - 1, y + p[1], x + p[0], y + p[1] + 1, GREEN);
        }
    }

    public static ScrollList.Row icons(List<ItemStack> stacks) {
        return new ScrollList.Row() {
            @Override
            public int height() {
                return 20;
            }

            @Override
            public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
                for (int i = 0; i < stacks.size(); i++) {
                    int ix = x + 2 + i * 19;
                    g.fill(ix - 1, y, ix + 17, y + 18, 0x40000000);
                    g.renderItem(stacks.get(i), ix, y + 1);
                    g.renderItemDecorations(font, stacks.get(i), ix, y + 1);
                    if (hovered && mx >= ix - 1 && mx < ix + 17)
                        ScrollList.tooltip(stacks.get(i), mx, my);
                }
            }

            @Override
            public boolean click(int button, int lx, int ly, int w) {
                int i = (lx - 1) / 19;
                if (button != 0 || i < 0 || i >= stacks.size() || !RecipeViewer.get().available())
                    return false;
                if (Screen.hasShiftDown())
                    RecipeViewer.get().showUses(stacks.get(i));
                else
                    RecipeViewer.get().showRecipes(stacks.get(i));
                return true;
            }
        };
    }

    public static int iconsPerRow(int width) {
        return Math.max(1, (width - 6) / 19);
    }

    public static ScrollList.Row header(Component text, int color, @Nullable Boolean open, @Nullable Runnable onClick) {
        Component shown = open == null ? text : Component.literal(open ? "[-] " : "[+] ").append(text);
        return new ScrollList.Row() {
            @Override
            public int height() {
                return LINE + 4;
            }

            @Override
            public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
                g.drawString(font, shown, x + 3, y + 3, hovered && onClick != null ? 0xFFFFE9A8 : color, false);
                g.fill(x + 2, y + LINE + 2, x + w - 4, y + LINE + 3, 0x60D8A838);
            }

            @Override
            public boolean click(int button, int lx, int ly, int w) {
                if (onClick == null || button != 0)
                    return false;
                onClick.run();
                return true;
            }
        };
    }

    public static ScrollList.Row header(ResourceLocation sign, Component text, int color) {
        return new ScrollList.Row() {
            @Override
            public int height() {
                return LINE + 4;
            }

            @Override
            public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
                g.blitSprite(sign, x + 3, y + 2, SPRITE_NOTE, SPRITE_NOTE);
                g.drawString(font, text, x + 3 + SPRITE_NOTE + 3, y + 3, color, false);
                g.fill(x + 2, y + LINE + 2, x + w - 4, y + LINE + 3, 0x60D8A838);
            }
        };
    }

    public static ScrollList.Row link(Font font, Component label, int width, Runnable onClick) {
        List<FormattedCharSequence> lines = font.split(Component.literal("» ").append(label).withStyle(ChatFormatting.UNDERLINE), Math.max(20, width - 4));
        return new ScrollList.Row() {
            @Override
            public int height() {
                return lines.size() * LINE + 2;
            }

            @Override
            public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
                int color = hovered ? 0xFFFFE9A8 : 0xFF000000 | Markup.QUEST_COLOR;
                for (int i = 0; i < lines.size(); i++)
                    g.drawString(font, lines.get(i), x + 4, y + 1 + i * LINE, color, false);
            }

            @Override
            public boolean click(int button, int lx, int ly, int w) {
                if (button != 0)
                    return false;
                onClick.run();
                return true;
            }
        };
    }

    public static ScrollList.Row entry(Font font, Component label, int color, boolean selected, @Nullable String badge,
                                       @Nullable Component tooltip, int width, Runnable onClick) {
        return entry(font, label, color, selected, badge, tooltip, width, null, onClick);
    }

    public record Face(@Nullable ResourceLocation skin, ItemStack icon) {}

    private static final int FACE = 8, FACE_ROOM = FACE + 3;

    public static ScrollList.Row entry(Font font, Component label, int color, boolean selected, @Nullable String badge,
                                       @Nullable Component tooltip, int width, @Nullable Face face, Runnable onClick) {
        return entry(font, label, color, selected, badge, null, tooltip, width, face, 0, onClick);
    }

    private static final int SPRITE_BADGE = 9;

    public static ScrollList.Row treeEntry(Font font, Component label, int color, boolean selected, @Nullable Face face,
                                           @Nullable String badge, @Nullable ResourceLocation badgeSprite,
                                           @Nullable Component tooltip, int width, int indent, Runnable onClick) {
        return entry(font, label, color, selected, badge, badgeSprite, tooltip, width, face, indent, onClick);
    }

    private static ScrollList.Row entry(Font font, Component label, int color, boolean selected, @Nullable String badge,
                                        @Nullable ResourceLocation badgeSprite, @Nullable Component tooltip, int width,
                                        @Nullable Face face, int indent, Runnable onClick) {
        int badgeWidth = badge != null ? font.width(badge) + 6 : badgeSprite != null ? SPRITE_BADGE + 6 : 0;
        boolean hasFace = face != null && (face.skin() != null || !face.icon().isEmpty());
        int lead = indent + (hasFace ? FACE_ROOM : 0);
        int room = Math.max(10, width - 8 - badgeWidth - 3 - lead);
        boolean truncated = font.width(label) > room;
        FormattedCharSequence line = truncate(font, label, room);
        int overflow = font.width(label) - room;
        return new ScrollList.Row() {
            private long hoverSince;

            @Override
            public int height() {
                return LINE + 3;
            }

            @Override
            public void render(GuiGraphics g, Font f, int x, int y, int w, boolean hovered, int mx, int my) {
                if (!hovered)
                    hoverSince = 0;
                else if (hoverSince == 0)
                    hoverSince = Util.getMillis();
                if (selected)
                    g.fill(x + 1, y, x + w - 3, y + LINE + 2, 0x50D8A838);
                else if (hovered)
                    g.fill(x + 1, y, x + w - 3, y + LINE + 2, 0x20FFFFFF);
                if (hasFace) {
                    if (face.skin() != null)
                        PlayerFaceRenderer.draw(g, face.skin(), x + 4 + indent, y + 2, FACE);
                    else
                        drawSmallIcon(g, face.icon(), x + 4 + indent, y + 2, FACE);
                }
                if (hovered && truncated) {
                    int tx = x + 4 + lead;
                    PoseScissor.enable(g, tx, y, tx + room, y + LINE + 2);
                    g.drawString(f, label.getVisualOrderText(), tx - marquee(overflow, Util.getMillis() - hoverSince), y + 2, color, false);
                    g.disableScissor();
                } else
                    g.drawString(f, line, x + 4 + lead, y + 2, color, false);
                if (badge != null)
                    g.drawString(f, badge, x + w - 3 - f.width(badge) - 3, y + 2, GOLD, false);
                else if (badgeSprite != null)
                    g.blitSprite(badgeSprite, x + w - 3 - SPRITE_BADGE - 3, y + (LINE + 3 - SPRITE_BADGE) / 2, SPRITE_BADGE, SPRITE_BADGE);
            }

            @Override
            public boolean click(int button, int lx, int ly, int w) {
                if (button != 0)
                    return false;
                onClick.run();
                return true;
            }
        };
    }

    public static ScrollList.Row sentence(Font font, Component label, int color, @Nullable Face face, int width, int indent, Runnable onClick) {
        boolean hasFace = face != null && (face.skin() != null || !face.icon().isEmpty());
        int lead = indent + (hasFace ? FACE_ROOM : 0);
        List<FormattedCharSequence> lines = font.split(label, Math.max(20, width - 8 - lead - 3));
        return new ScrollList.Row() {
            @Override
            public int height() {
                return lines.size() * LINE + 3;
            }

            @Override
            public void render(GuiGraphics g, Font f, int x, int y, int w, boolean hovered, int mx, int my) {
                if (hovered)
                    g.fill(x + 1, y, x + w - 3, y + height() - 1, 0x20FFFFFF);
                if (hasFace && face.skin() != null)
                    PlayerFaceRenderer.draw(g, face.skin(), x + 4 + indent, y + 2, FACE);
                else if (hasFace)
                    drawSmallIcon(g, face.icon(), x + 4 + indent, y + 2, FACE);
                for (int i = 0; i < lines.size(); i++)
                    g.drawString(f, lines.get(i), x + 4 + lead, y + 2 + i * LINE, color, false);
            }

            @Override
            public boolean click(int button, int lx, int ly, int w) {
                if (button != 0)
                    return false;
                onClick.run();
                return true;
            }
        };
    }

    private static int marquee(int overflow, long elapsed) {
        long pause = 900, slide = Math.max(600, overflow * 1000L / 30);
        long t = elapsed % (2 * pause + slide);
        if (t < pause)
            return 0;
        if (t < pause + slide)
            return (int) (overflow * (t - pause) / slide);
        return overflow;
    }

    public static void scrolling(GuiGraphics g, Font font, Component text, int x, int y, int width, int color) {
        int overflow = font.width(text) - width;
        if (overflow <= 0) {
            g.drawString(font, text, x, y, color, false);
            return;
        }
        PoseScissor.enable(g, x, y - 1, x + width, y + LINE);
        g.drawString(font, text, x - marquee(overflow, Util.getMillis()), y, color, false);
        g.disableScissor();
    }

    public static FormattedCharSequence truncate(Font font, Component text, int width) {
        if (font.width(text) <= width)
            return text.getVisualOrderText();
        FormattedText cut = font.substrByWidth(text, Math.max(0, width - font.width("...")));
        return FormattedCharSequence.composite(Language.getInstance().getVisualOrder(cut), FormattedCharSequence.forward("...", Style.EMPTY));
    }
}
