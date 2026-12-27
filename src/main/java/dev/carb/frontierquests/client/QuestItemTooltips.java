package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.api.view.TaskInfo;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The "Quest item" lines of the tooltips: an item the player must still bring for an ACTIVE quest (an item or
 * deliver task that is not done) is marked with the quest's title and the progress. {@link #rebuild} runs when
 * the journal changes and maps each item to the tasks that may want it (tags are expanded there), so a tooltip
 * is one lookup and the component check of {@link ItemMatcher#matches}. Client thread only.
 */
public final class QuestItemTooltips {
    /** How many quests a tooltip names before it says "+N more". */
    static final int MAX_LINES = 3;

    /** One unfinished task of an active quest: its quest, the title as the journal shows it, the matcher and the progress. */
    record Entry(String quest, String title, ItemMatcher matcher, TaskInfo task, long progress, long target) {}

    private static Map<Item, List<Entry>> lookup = Map.of();
    /** The materials the sites of the active quests still wait for, and how many. */
    private static Map<Item, Integer> siteNeeds = Map.of();

    private QuestItemTooltips() {}

    /** Rebuilds the lookup from the journal's pages (titles translated with {@code ctx}, markup stripped). */
    static void rebuild(List<QuestView> quests, Markup.Context ctx) {
        Map<Item, List<Entry>> map = new HashMap<>();
        Map<Item, Integer> sites = new HashMap<>();
        for (QuestView view : quests) {
            if (view.dyn().status() != QuestStatus.ACTIVE)
                continue;
            List<TaskInfo> tasks = view.info().tasks();
            String title = null;
            for (int i = 0, shown = view.info().shownTasks(view.dyn()); i < shown; i++) {   // not the tasks kept for their turn
                TaskInfo task = tasks.get(i);
                for (var need : view.dyn().needs(i))
                    sites.merge(BuiltInRegistries.ITEM.get(need.item()), need.count(), Math::max);
                if (task.match().isEmpty())
                    continue;
                long progress = view.dyn().progress(i);
                if (progress >= task.target())
                    continue;
                if (title == null)
                    title = view.info().titleText(ctx).getString();
                Entry entry = new Entry(view.id(), title, task.match().get(), task, progress, task.target());
                for (Item item : itemsOf(entry.matcher()))
                    map.computeIfAbsent(item, k -> new ArrayList<>()).add(entry);
            }
        }
        lookup = map;
        siteNeeds = sites;
    }

    /** Whether an active quest still waits for more of this item than the player carries, a site's materials included. */
    public static boolean wanted(ItemStack stack) {
        for (Entry entry : lookup.getOrDefault(stack.getItem(), List.of()))
            if (entry.matcher().matches(stack) && CarriedProgress.shown(entry.task(), entry.progress()) < entry.target())
                return true;
        Integer site = siteNeeds.get(stack.getItem());
        var player = net.minecraft.client.Minecraft.getInstance().player;
        return site != null && player != null && player.getInventory().countItem(stack.getItem()) < site;
    }

    /** The items a matcher can name: the one item, or every item of its tag. */
    private static List<Item> itemsOf(ItemMatcher matcher) {
        if (matcher.item().isTag())
            return BuiltInRegistries.ITEM.getTag(matcher.item().tag())
                    .map(set -> set.stream().map(Holder::value).toList())
                    .orElse(List.of());
        return BuiltInRegistries.ITEM.getOptional(matcher.item().id()).map(List::of).orElse(List.of());
    }

    /** Adds the quest lines for {@code stack} to the end of a tooltip: one per quest, at most {@link #MAX_LINES}, then "+N more". */
    public static void addLines(ItemStack stack, List<Component> tooltip) {
        if (stack.isEmpty())
            return;
        List<Entry> entries = lookup.get(stack.getItem());
        if (entries == null)
            return;
        List<String> named = new ArrayList<>(MAX_LINES);
        int more = 0;
        for (Entry entry : entries) {
            if (named.contains(entry.quest()) || !entry.matcher().matches(stack))
                continue;
            if (named.size() < MAX_LINES) {
                named.add(entry.quest());
                tooltip.add(Component.translatable("frontier_quests.tooltip.quest_item", entry.title(),
                        Texts.number(CarriedProgress.shown(entry.task(), entry.progress())), Texts.number(entry.target())).withStyle(ChatFormatting.GOLD));
            } else {
                more++;
            }
        }
        if (more > 0)
            tooltip.add(Component.translatable("frontier_quests.tooltip.quest_item.more", Texts.number(more)).withStyle(ChatFormatting.GRAY));
    }
}
