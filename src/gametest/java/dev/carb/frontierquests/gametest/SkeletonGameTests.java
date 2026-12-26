package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class SkeletonGameTests {
    /** The mod loads. */
    @GameTest(template = "empty")
    public static void modLoads(GameTestHelper helper) {
        helper.assertTrue(ModList.get().isLoaded(FrontierQuests.MODID), "frontier_quests is loaded");
        helper.succeed();
    }
}
