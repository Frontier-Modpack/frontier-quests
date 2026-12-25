package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.client.ui.Rows;
import dev.carb.frontierquests.api.client.ui.ScrollList;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import dev.carb.frontierquests.api.view.AlbumView;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.quest.QuestText;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

final class CollectionShelves {
    static final int INSIDE = 18, POST = 2, PLANK = 3;
    private static final int PITCH = INSIDE + POST;

    private static final int BACK = 0xFF2B1D10, BACK_SHADOW = 0xFF1E140A;
    private static final int FRAME = 0xFF4F3420, FRAME_LIGHT = 0xFF6A4A2C;
    private static final int PLANK_TOP = 0xFF8A6239, PLANK_FACE = 0xFF664528, PLANK_EDGE = 0xFF3A2614;
    private static final int SELECTED = Rows.GOLD, MATCH = 0xFFCFC9A0, HOVER = 0x30FFFFFF, SHADE = 0xB0201408,
            GREY = 0xC8645C52;

    private CollectionShelves() {}

    record Cell(String id, ItemStack icon, State state, @Nullable Component title, boolean match) {}

    enum State { EMPTY, FOUND, SHELVED }

    static int perRow(int width) {
        return Math.max(1, (width - 10 - POST) / PITCH);
    }

    static List<ScrollList.Row> shelf(List<Cell> cells, int width, Supplier<String> selected, Consumer<String> onSelect) {
        int per = perRow(width);
        List<ScrollList.Row> rows = new ArrayList<>();
        for (int i = 0; i < cells.size(); i += per)
            rows.add(new ShelfRow(cells.subList(i, Math.min(cells.size(), i + per)), per, i == 0, selected, onSelect));
        return rows;
    }

    private record ShelfRow(List<Cell> cells, int per, boolean top, Supplier<String> selected, Consumer<String> onSelect)
            implements ScrollList.Row {
        private static final int LEFT = 6;

        private int topRoom() {
            return top ? PLANK : 0;
        }

        @Override
        public int height() {
            return topRoom() + INSIDE + PLANK;
        }

        @Override
        public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
            int x0 = x + LEFT, x1 = x0 + POST + per * PITCH;
            int cy = y + topRoom();
            if (top)
                plank(g, x0, y, x1);
            g.fill(x0, cy, x1, cy + INSIDE, FRAME);
            g.fill(x0, cy, x0 + 1, cy + INSIDE, FRAME_LIGHT);
            String chosen = selected.get();
            for (int i = 0; i < per; i++) {
                int cx = x0 + POST + i * PITCH;
                g.fill(cx, cy, cx + INSIDE, cy + INSIDE, BACK);
                g.fill(cx, cy, cx + INSIDE, cy + 2, BACK_SHADOW);
                g.fill(cx + INSIDE, cy, cx + INSIDE + 1, cy + INSIDE, FRAME_LIGHT);
                if (i >= cells.size())
                    continue;
                Cell cell = cells.get(i);
                boolean over = hovered && mx >= cx && mx < cx + INSIDE && my >= cy && my < cy + INSIDE;
                if (!cell.icon.isEmpty()) {
                    g.renderItem(cell.icon, cx + 1, cy + 1);
                    if (cell.state == State.EMPTY) {
                        g.pose().pushPose();
                        g.pose().translate(0, 0, 200);
                        g.fill(cx, cy, cx + INSIDE, cy + INSIDE, GREY);
                        g.pose().popPose();
                    } else if (cell.state == State.FOUND) {
                        g.pose().pushPose();
                        g.pose().translate(0, 0, 200);
                        g.fill(cx, cy, cx + INSIDE, cy + INSIDE, SHADE);
                        g.pose().popPose();
                    }
                }
                if (over)
                    overlay(g, cx, cy, HOVER);
                if (cell.id.equals(chosen))
                    outline(g, cx, cy, SELECTED);
                else if (cell.match)
                    outline(g, cx, cy, MATCH);
                if (over && cell.title != null)
                    ScrollList.tooltip(font, cell.title, mx, my);
            }
            plank(g, x0, cy + INSIDE, x1);
        }

        @Override
        public boolean click(int button, int lx, int ly, int w) {
            int i = Math.floorDiv(lx - LEFT - POST, PITCH);
            int inCell = lx - LEFT - POST - i * PITCH;
            int cy = ly - topRoom();
            if (button != 0 || i < 0 || i >= cells.size() || inCell >= INSIDE || cy < 0 || cy >= INSIDE)
                return false;
            onSelect.accept(cells.get(i).id);
            return true;
        }

        private static void plank(GuiGraphics g, int x0, int y, int x1) {
            g.fill(x0 - 1, y, x1 + 1, y + PLANK, PLANK_FACE);
            g.fill(x0 - 1, y, x1 + 1, y + 1, PLANK_TOP);
            g.fill(x0 - 1, y + PLANK - 1, x1 + 1, y + PLANK, PLANK_EDGE);
        }

        private static void overlay(GuiGraphics g, int cx, int cy, int color) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(cx, cy, cx + INSIDE, cy + INSIDE, color);
            g.pose().popPose();
        }

        private static void outline(GuiGraphics g, int cx, int cy, int color) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.renderOutline(cx, cy, INSIDE, INSIDE, color);
            g.pose().popPose();
        }
    }

    static List<ScrollList.Row> factRows(Font font, QuestView piece, int width) {
        return keeperRows(font, piece, width, QuestText.FIELD_FACT, AlbumView.Page::fact);
    }

    static List<ScrollList.Row> hintRows(Font font, QuestView piece, int width) {
        return keeperRows(font, piece, width, QuestText.FIELD_HINT, AlbumView.Page::hint);
    }

    private static List<ScrollList.Row> keeperRows(Font font, QuestView piece, int width, String field,
                                                   java.util.function.BiFunction<AlbumView.Page, String, String> words) {
        AlbumView.Page page = ClientJournal.album().pageWithPiece(piece.id());
        if (page == null)
            return List.of();
        String english = words.apply(page, piece.id());
        if (english.isEmpty())
            return List.of();
        Component fact = Markup.parse(Texts.translate(QuestText.field(piece.info().keyBase(), field), english),
                ClientJournal.PAGE_CONTEXT);
        List<ScrollList.Row> rows = new ArrayList<>();
        rows.add(Rows.spacer(4));
        if (!page.giver().isEmpty())
            rows.add(speaker(new Rows.Face(ClientJournal.giverSkin(page.giver()), ClientJournal.giverIcon(page.giver())), ClientJournal.npc(page.giver())));
        rows.addAll(Rows.wrap(font, Component.literal("“").append(fact).append("”")
                .withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY), width - 8, 4, null));
        return rows;
    }

    private static final int FACE = 12;

    private static ScrollList.Row speaker(Rows.Face face, Component name) {
        FormattedCharSequence line = name.getVisualOrderText();
        return new ScrollList.Row() {
            @Override
            public int height() {
                return FACE + 4;
            }

            @Override
            public void render(GuiGraphics g, Font font, int x, int y, int w, boolean hovered, int mx, int my) {
                int tx = x + 4;
                if (face.skin() != null) {
                    PlayerFaceRenderer.draw(g, face.skin(), tx, y + 1, FACE);
                    tx += FACE + 4;
                } else if (!face.icon().isEmpty()) {
                    g.renderItem(face.icon(), tx - 2, y - 1);
                    tx += FACE + 4;
                }
                g.drawString(font, line, tx, y + 1 + (FACE - 8) / 2, Rows.TEXT, false);
            }
        };
    }
}
