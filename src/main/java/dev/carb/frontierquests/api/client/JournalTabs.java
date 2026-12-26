package dev.carb.frontierquests.api.client;

import dev.carb.frontierquests.client.Bookmarks;
import dev.carb.frontierquests.client.JournalScreen;
import com.google.gson.JsonObject;
import dev.carb.frontierquests.api.client.ui.Rows;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Client extension point: other mods can add journal pages without a dependency from quests to them. */
public final class JournalTabs {
    /** Height in pixels of the tab strip. */
    public static final int HEIGHT = 22;
    /** Id of the built-in quests tab. */
    public static final ResourceLocation QUESTS_ID = ResourceLocation.fromNamespaceAndPath("frontier_quests", "quests");
    /** Id of the built-in Album tab: the collections, out of the quests. */
    public static final ResourceLocation ALBUM_ID = ResourceLocation.fromNamespaceAndPath("frontier_quests", "album");
    private static final Map<ResourceLocation, Tab> TABS = new LinkedHashMap<>();

    static {
        register(QUESTS_ID, () -> Component.translatable("frontier_quests.gui.tab.quests"),
                () -> new ItemStack(Items.WRITABLE_BOOK), () -> new JournalScreen((String) null), () -> 0);
        register(ALBUM_ID, () -> Component.translatable("frontier_quests.gui.tab.album"),
                () -> new ItemStack(Items.BOOK), () -> new JournalScreen(null, true), () -> 0);
    }

    private static final String BOOKMARK = "journal_tab";

    private JournalTabs() {}

    /** Each journal page calls this when it closes, so the journal reopens on the page the reader left. */
    public static void remember(ResourceLocation id) {
        JsonObject state = new JsonObject();
        state.addProperty("tab", id.toString());
        Bookmarks.write(BOOKMARK, state);
    }

    /** Opens the journal on the page the reader last left (the quests if that page is gone or never chosen). */
    public static void openLast() {
        Minecraft mc = Minecraft.getInstance();
        String saved = GsonHelper.getAsString(Bookmarks.read(BOOKMARK), "tab", QUESTS_ID.toString());
        ResourceLocation id = ResourceLocation.tryParse(saved);
        Tab tab = id == null ? null : TABS.get(id);
        mc.setScreen(tab == null ? new JournalScreen((String) null) : tab.screen.get());
    }

    /** Register once during client setup. Suppliers run on the client thread; counts need no polling packets. */
    public static void register(ResourceLocation id, Supplier<Component> title, Supplier<ItemStack> icon,
                                Supplier<Screen> screen, IntSupplier unreadCount) {
        Tab tab = new Tab(Objects.requireNonNull(title), Objects.requireNonNull(icon),
                Objects.requireNonNull(screen), Objects.requireNonNull(unreadCount));
        if (TABS.putIfAbsent(Objects.requireNonNull(id), tab) != null)
            throw new IllegalArgumentException("Duplicate journal tab: " + id);
    }

    /** Pages add these widgets in init and reserve HEIGHT above their content. */
    public static List<Button> buttons(ResourceLocation selected, int x, int y, int width) {
        List<Button> buttons = new ArrayList<>();
        int index = 0;
        for (var entry : TABS.entrySet()) {
            int left = x + index * width / TABS.size();
            int right = x + (++index) * width / TABS.size();
            buttons.add(new TabButton(left, y, Math.max(1, right - left - 2), entry.getValue(),
                    entry.getKey().equals(selected)));
        }
        return buttons;
    }

    private record Tab(Supplier<Component> title, Supplier<ItemStack> icon, Supplier<Screen> screen,
                       IntSupplier unreadCount) {}

    private static final class TabButton extends Button {
        private final Tab tab;
        private final boolean selected;

        private TabButton(int x, int y, int width, Tab tab, boolean selected) {
            super(x, y, width, HEIGHT - 2, tab.title.get(),
                    button -> Minecraft.getInstance().setScreen(tab.screen.get()), DEFAULT_NARRATION);
            this.tab = tab;
            this.selected = selected;
            setTooltip(Tooltip.create(tab.title.get()));
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(graphics, mouseX, mouseY, partialTick);
            if (selected)
                graphics.renderOutline(getX(), getY(), width, height, Rows.GOLD);
        }

        @Override
        public void renderString(GuiGraphics graphics, Font font, int color) {
            int count = Math.max(0, tab.unreadCount.getAsInt());
            String badge = count == 0 ? "" : " (" + count + ")";
            String label = font.plainSubstrByWidth(tab.title.get().getString(),
                    Math.max(0, width - 26 - font.width(badge))) + badge;
            graphics.renderItem(tab.icon.get(), getX() + 3, getY() + 2);
            graphics.drawString(font, label, getX() + 22, getY() + (height - font.lineHeight) / 2,
                    selected ? Rows.GOLD : color, false);
        }
    }
}
