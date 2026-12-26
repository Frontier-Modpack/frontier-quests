package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.MapCodec;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardType;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.reward.Rewards;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * A reward type of another mod: the engine calls {@link RewardDef#grant} once when the quest's rewards are given. The
 * registry is frozen by now, so the type is only built here and the quest is a copy of a loaded one with that reward.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class CustomRewardGameTests {
    private record Badge(List<String> log) implements RewardDef {
        static final RewardType<Badge> TYPE = new RewardType<>(ResourceLocation.parse("test_custom:badge"), MapCodec.unit(() -> new Badge(new ArrayList<>())));

        @Override public RewardType<?> type() { return TYPE; }

        @Override public void grant(ServerPlayer player, Quest quest) {
            log.add(player.getGameProfile().getName() + "@" + quest.id());
        }
    }

    @GameTest(template = "empty")
    public static void customRewardIsGrantedOnce(GameTestHelper helper) {
        ServerPlayer a = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "cr-a"));
        a.setPos(helper.absoluteVec(new Vec3(1, 2, 1)));
        Quest base = Quests.book().quest("test_chain/hands_on");
        helper.assertTrue(base != null, "test quest loaded");
        Badge badge = new Badge(new ArrayList<>());
        Quest q = new Quest(base.id(), base.title(), base.subtitle(), base.description(), base.variants(), base.hud(), base.icon(),
                base.giverSpec(), base.markedMain(), base.pin(), base.requires(), base.requiresMode(), base.requiresAny(), base.excludes(),
                base.preview(), base.together(), base.event(), base.start(), base.drops(), base.tasks(), base.taskMode(), base.showAllTasks(),
                base.onAccept(), List.of(badge), base.poolRewards(), base.repeat(), base.deliver(), base.acceptAt(),
                base.requiresChange(), base.choiceLabel(), base.fixed(), base.hidden(), base.oneAtATime(), base.fact(), base.hint(), base.chapter(), base.find(), base.line(), base.giver());
        long held = Rewards.grant(a, q);
        helper.assertValueEqual(held, 0L, "nothing held");
        helper.assertValueEqual(badge.log(), List.of("cr-a@" + base.id()), "hook ran once, for the player and the quest");
        helper.succeed();
    }
}
