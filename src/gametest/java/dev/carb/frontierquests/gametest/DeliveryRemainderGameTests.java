package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.QuestItemSources;
import dev.carb.frontierquests.api.match.ItemMatcher;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Delivered goods in a container give the empty container back. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public final class DeliveryRemainderGameTests {
    private static int count(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.Item item) {
        int total = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (player.getInventory().getItem(i).is(item)) total += player.getInventory().getItem(i).getCount();
        return total;
    }

    @GameTest(template = "empty")
    public static void takenGoodsGiveTheirContainerBack(GameTestHelper h) {
        var player = h.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(Items.HONEY_BOTTLE, 3));
        long taken = QuestItemSources.take(player, ItemMatcher.of(ResourceLocation.withDefaultNamespace("honey_bottle")), 2);
        h.assertValueEqual(taken, 2L, "two bottles of honey delivered");
        h.assertValueEqual(count(player, Items.HONEY_BOTTLE), 1, "one left");
        h.assertValueEqual(count(player, Items.GLASS_BOTTLE), 2, "the empty bottles come back");
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(Items.WHEAT, 4));
        QuestItemSources.take(player, ItemMatcher.of(ResourceLocation.withDefaultNamespace("wheat")), 4);
        h.assertValueEqual(count(player, Items.GLASS_BOTTLE), 0, "goods without a container give nothing back");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void fullInventoryDropsTheContainer(GameTestHelper h) {
        var player = h.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        for (int i = 0; i < player.getInventory().items.size(); i++)
            player.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        player.getInventory().items.set(0, new ItemStack(Items.HONEY_BOTTLE, 1));
        long taken = QuestItemSources.take(player, ItemMatcher.of(ResourceLocation.withDefaultNamespace("honey_bottle")), 1);
        h.assertValueEqual(taken, 1L, "the honey is delivered");
        boolean onTheGround = !player.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                player.getBoundingBox().inflate(3), e -> e.getItem().is(Items.GLASS_BOTTLE)).isEmpty();
        h.assertTrue(count(player, Items.GLASS_BOTTLE) > 0 || onTheGround, "the bottle is in the inventory or on the ground");
        h.succeed();
    }
}
