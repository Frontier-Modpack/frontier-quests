package dev.carb.frontierquests.api.match;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.quest.QuestLoader;
import dev.carb.frontierquests.api.task.DeliverTask;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Item predicates of matchers and deliver tasks, without any registered predicate type (those belong to other mods). */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public final class QualityDeliveryGameTests {
    /** A test-only predicate: the stack is renamed. Not registered, so it is used only in code, never through a codec. */
    private record Named() implements ItemPredicate {
        static final ItemPredicateType<Named> TYPE = new ItemPredicateType<>(FrontierQuests.id("test_named"), MapCodec.unit(new Named()));

        @Override
        public ItemPredicateType<?> type() {
            return TYPE;
        }

        @Override
        public boolean test(ItemStack stack) {
            return stack.has(DataComponents.CUSTOM_NAME);
        }
    }

    @GameTest(template = "empty")
    public static void predicatesAndFallback(GameTestHelper helper) {
        ItemMatcher wheat = ItemMatcher.of(net.minecraft.resources.ResourceLocation.parse("minecraft:wheat"));
        ItemStack plain = new ItemStack(Items.WHEAT);
        ItemStack named = new ItemStack(Items.WHEAT);
        named.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Prize"));
        helper.assertTrue(wheat.matches(plain), "a matcher without predicates accepts every stack of the item");
        ItemMatcher picky = wheat.withPredicates(List.of(new Named()));
        helper.assertTrue(!picky.matches(plain) && picky.matches(named), "a predicate filters the stacks");
        helper.assertValueEqual(picky.withPredicates(List.of(new Named())), picky, "the same predicate is not added twice");
        helper.assertTrue(wheat.withPredicates(List.of()) == wheat, "no predicates: the same matcher");
        helper.assertTrue(new DeliverTask(wheat, 2).predicates().isEmpty(), "short constructor has no predicates");
        DeliverTask task = new DeliverTask(wheat, 2, Optional.empty(), List.of(new Named()));
        helper.assertTrue(!task.matchingItems().matches(plain) && task.matchingItems().matches(named), "the task's predicates join the item's");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void predicateCodecAndValidation(GameTestHelper helper) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
        DeliverTask plain = DeliverTask.TYPE.codec().codec().parse(ops,
                JsonParser.parseString("{\"item\":\"minecraft:wheat\"}")).getOrThrow();
        helper.assertTrue(plain.predicates().isEmpty(), "existing JSON has no predicates");
        helper.assertTrue(!DeliverTask.TYPE.codec().codec().encodeStart(ops, plain).getOrThrow().getAsJsonObject().has("predicates"),
                "no predicates: the field is not written");
        var tagMatcher = new ItemMatcher(RegistryMatcher.ofTag(net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.parse("c:crops")), DataComponentPatch.EMPTY);
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            ItemMatcher.STREAM_CODEC.encode(buf, tagMatcher);
            helper.assertValueEqual(ItemMatcher.STREAM_CODEC.decode(buf), tagMatcher, "client matcher survives the network");
        } finally {
            buf.release();
        }
        for (String invalid : new String[] {"[{\"type\":\"nobody:unknown\"}]", "\"choice\"", "[1]"}) {
            var json = JsonParser.parseString("{\"item\":\"minecraft:wheat\",\"predicates\":" + invalid + "}");
            helper.assertTrue(DeliverTask.TYPE.codec().codec().parse(ops, json).error().isPresent(), "invalid predicates rejected: " + invalid);
            var item = JsonParser.parseString("{\"id\":\"minecraft:wheat\",\"predicates\":" + invalid + "}");
            helper.assertTrue(ItemMatcher.CODEC.parse(ops, item).error().isPresent(), "invalid item predicates rejected: " + invalid);
        }
        var line = JsonParser.parseString("""
                {"title":"Predicate validation", "giver":"test_rt_npc", "quests":[
                  {"id":"predicate_test/invalid", "title":"Invalid", "tasks":[
                    {"type":"deliver", "item":"minecraft:wheat", "predicates":[{"type":"nobody:unknown"}]}]}]}
                """);
        var book = QuestLoader.compose(Map.of(FrontierQuests.id("predicate_test"), line), ops);
        helper.assertTrue(book.report().errors().stream().anyMatch(issue -> issue.toString().contains("nobody:unknown")),
                "the loader report used by fq validate names the unknown predicate type");
        helper.succeed();
    }

    /** {@code hours} on a delivery: nothing to hand over outside them, and the items stay in the pocket. */
    @GameTest(template = "empty")
    public static void deliveryOnlyInItsHours(GameTestHelper helper) {
        var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
        DeliverTask early = DeliverTask.TYPE.codec().codec().parse(ops, JsonParser.parseString(
                "{\"item\":\"minecraft:wheat\",\"hours\":{\"from\":\"5:00\",\"to\":\"7:10\"}}")).getOrThrow();
        var hours = early.hours().orElseThrow();
        helper.assertTrue(hours.holds(WeekTime.minuteOfDay(0)), "six in the morning is in time");
        helper.assertTrue(hours.holds(WeekTime.minuteOfDay(1100)) && !hours.holds(WeekTime.minuteOfDay(1200)),
                "the window shuts at ten past seven");
        var player = helper.makeMockServerPlayerInLevel();
        player.getInventory().add(new ItemStack(Items.WHEAT, 3));
        boolean now = hours.holds(WeekTime.minuteOfDay(helper.getLevel().getDayTime()));
        DeliverTask closed = new DeliverTask(early.item(), 1, Optional.empty(), List.of(), Optional.empty(), false,
                Optional.of(now ? new WeekTime.Hours(hours.to(), hours.from()) : hours));
        helper.assertValueEqual(closed.count(player), 0L, "outside its hours there is nothing to hand over");
        helper.assertValueEqual(closed.take(player, 1), 0L, "and nothing is taken");
        helper.assertValueEqual(closed.carried(player), 3L, "but it is not lost: the giver does not hand over another");
        helper.assertValueEqual(new DeliverTask(early.item(), 1).count(player), 3L, "without hours it counts as always");
        player.discard();
        helper.succeed();
    }
}
