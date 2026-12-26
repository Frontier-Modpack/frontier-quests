package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import dev.carb.frontierquests.api.view.TaskInfo;
import java.util.Optional;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The {@code {count}} placeholder of task titles: the counter's target, the shared one in a together quest. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public final class TaskCountGameTests {
    private static final String BASE = "quest.test_count.task";

    @GameTest(template = "empty")
    public static void titleCountFollowsTheTarget(GameTestHelper h) {
        TaskInfo task = new TaskInfo(TaskInfo.Kind.DELIVER, 8, Optional.of("Bring Corin {count} hay bales"),
                ItemStack.EMPTY, Component.empty(), "", Optional.empty(), TaskInfo.DeliverMode.TAKEN);
        h.assertValueEqual(task.label(BASE, 0, Markup.Context.NONE).getString(), "Bring Corin 8 hay bales",
                "a personal task shows its own count");
        h.assertValueEqual(task.withPool(12).label(BASE, 0, Markup.Context.NONE).getString(), "Bring Corin 12 hay bales",
                "a shared task shows the scaled target of the counter");

        TaskInfo tagged = new TaskInfo(TaskInfo.Kind.DELIVER, 4, Optional.of("Bring <item:minecraft:hay_block*{count}>"),
                ItemStack.EMPTY, Component.empty(), "", Optional.empty(), TaskInfo.DeliverMode.TAKEN).withPool(1500);
        String label = tagged.label(BASE, 0, Markup.Context.NONE).getString();
        h.assertTrue(label.contains("1500") || label.contains("1,500"), "the item tag takes plain digits: " + label);
        h.assertFalse(label.contains("{count}") || label.contains("<item"), "the tag is read, not left as text: " + label);

        h.assertValueEqual(Texts.withCount("Pick 1,000 beans", 3), "Pick 1,000 beans", "text without placeholder unchanged");
        h.assertValueEqual(Texts.withCount("Pick {count} beans", 1000), "Pick 1,000 beans", "English groups with a comma");
        h.assertValueEqual(Texts.withCount("<item:minecraft:wheat*{count}>", 1000), "<item:minecraft:wheat*1000>",
                "digits only inside an item tag");
        h.succeed();
    }
}
