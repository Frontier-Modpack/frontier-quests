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

public final class QuestItemTooltips {
    static final int MAX_LINES = 3;

    record Entry(String quest, String title, ItemMatcher matcher, TaskInfo task, long progress, long target) {}

    private static Map<Item, List<Entry>> lookup = Map.of();

    private QuestItemTooltips() {}

    static void rebuild(List<QuestView> quests, Markup.Context ctx) {
        Map<Item, List<Entry>> map = new HashMap<>();
        for (QuestView view : quests) {
            if (view.dyn().status() != QuestStatus.ACTIVE)
                continue;
            List<TaskInfo> tasks = view.info().tasks();
            String title = null;
            for (int i = 0, shown = view.info().shownTasks(view.dyn()); i < shown; i++) {
                TaskInfo task = tasks.get(i);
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
    }

    private static List<Item> itemsOf(ItemMatcher matcher) {
        if (matcher.item().isTag())
            return BuiltInRegistries.ITEM.getTag(matcher.item().tag())
                    .map(set -> set.stream().map(Holder::value).toList())
                    .orElse(List.of());
        return BuiltInRegistries.ITEM.getOptional(matcher.item().id()).map(List::of).orElse(List.of());
    }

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
