package dev.carb.frontierquests.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.carb.frontierquests.api.client.ui.Rows;
import dev.carb.frontierquests.api.client.ui.ScrollList;
import dev.carb.frontierquests.api.text.Markup;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Text and full-width illustrations, with the original styles and links preserved. */
public final class IllustratedText {
    private IllustratedText() {}

    public static List<ScrollList.Row> rows(Font font, Component text, int width, int indent,
                                          @Nullable Consumer<String> onQuest) {
        List<ScrollList.Row> rows = new ArrayList<>();
        MutableComponent pending = Component.empty();
        text.visit((style, part) -> {
            String marker = style.getInsertion();
            if (marker != null && marker.startsWith(Markup.IMAGE_MARKER)) {
                if (!pending.getString().isEmpty())
                    rows.addAll(Rows.wrap(font, pending, width, indent, onQuest));
                pending.getSiblings().clear();
                ResourceLocation texture = ResourceLocation.tryParse(marker.substring(Markup.IMAGE_MARKER.length()));
                if (texture != null)
                    rows.add(new ImageRow(texture, Math.max(1, width - indent)));
            } else if (!part.isEmpty()) {
                pending.append(Component.literal(part).withStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);
        if (!pending.getString().isEmpty())
            rows.addAll(Rows.wrap(font, pending, width, indent, onQuest));
        return rows;
    }

    private static final class ImageRow implements ScrollList.Row {
        private final ResourceLocation texture;
        private final int sourceW, sourceH, drawW, drawH;
        private final boolean available;

        ImageRow(ResourceLocation texture, int width) {
            this.texture = texture;
            int sw = 1, sh = 1;
            boolean found = false;
            try (var stream = Minecraft.getInstance().getResourceManager().open(texture);
                 var image = NativeImage.read(stream)) {
                sw = image.getWidth();
                sh = image.getHeight();
                found = true;
            } catch (IOException | RuntimeException ignored) {
                // Missing art must not hide the text and objectives.
            }
            sourceW = sw;
            sourceH = sh;
            available = found;
            double scale = Math.min((double) width / sw, 160.0 / sh);
            drawW = Math.max(1, (int) Math.round(sw * scale));
            drawH = found ? Math.max(1, (int) Math.round(sh * scale)) : 20;
        }

        @Override
        public int height() { return drawH + 10; }

        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
            if (available) {
                drawImage(g, texture, x + (w - drawW) / 2, y + 5, drawW, drawH, sourceW, sourceH);
                if (hovered)
                    ScrollList.tooltip(font, Component.translatable("frontier_quests.gui.image.enlarge"), mx, my);
            } else {
                g.drawString(font, Rows.truncate(font, Component.translatable("frontier_quests.gui.image.missing"), w - 8),
                        x + 4, y + 5, Rows.MUTED, false);
                if (hovered)
                    ScrollList.tooltip(font, Component.literal(texture.toString()), mx, my);
            }
        }

        @Override
        public boolean click(int button, int lx, int ly, int w) {
            int left = (w - drawW) / 2;
            if (button != 0 || !available || lx < left || lx >= left + drawW || ly < 5 || ly >= 5 + drawH)
                return false;
            Minecraft.getInstance().pushGuiLayer(new ImageScreen(texture, sourceW, sourceH));
            return true;
        }
    }

    /** The drawings are brown ink on a clear ground: a sheet of paper behind them, or they vanish on the dark GUI. */
    private static final int PAPER = 0xFFE6D8B8, PAPER_EDGE = 0xFF8C7452;

    private static void drawImage(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h, int sourceW, int sourceH) {
        int pad = Math.max(2, Math.min(w, h) / 40);
        g.fill(x - pad - 1, y - pad - 1, x + w + pad + 1, y + h + pad + 1, PAPER_EDGE);
        g.fill(x - pad, y - pad, x + w + pad, y + h + pad, PAPER);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale((float) w / sourceW, (float) h / sourceH, 1);
        g.blit(texture, 0, 0, 0, 0, sourceW, sourceH, sourceW, sourceH);
        g.pose().popPose();
    }

    /** A GUI layer keeps the journal/NPC underneath, including its scroll position. */
    private static final class ImageScreen extends Screen {
        private final ResourceLocation texture;
        private final int sourceW, sourceH;

        ImageScreen(ResourceLocation texture, int sourceW, int sourceH) {
            super(Component.translatable("frontier_quests.gui.image.enlarge"));
            this.texture = texture;
            this.sourceW = sourceW;
            this.sourceH = sourceH;
        }

        @Override
        public boolean isPauseScreen() { return false; }

        @Override
        public void render(GuiGraphics g, int mx, int my, float partialTick) {
            g.fill(0, 0, width, height, 0xF8100E0A);
            double scale = Math.min((double) Math.max(1, width - 24) / sourceW,
                    (double) Math.max(1, height - 48) / sourceH);
            int w = Math.max(1, (int) Math.round(sourceW * scale));
            int h = Math.max(1, (int) Math.round(sourceH * scale));
            drawImage(g, texture, (width - w) / 2, (height - 16 - h) / 2, w, h, sourceW, sourceH);
            g.drawCenteredString(font, Component.translatable("frontier_quests.gui.image.close"), width / 2, height - 16, Rows.TEXT);
        }

        @Override
        public boolean mouseClicked(double mx, double my, int button) {
            if (button == 0) {
                onClose();
                return true;
            }
            return super.mouseClicked(mx, my, button);
        }

        @Override
        public void onClose() { Minecraft.getInstance().popGuiLayer(); }
    }
}
