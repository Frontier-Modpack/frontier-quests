package dev.carb.frontierquests.reward;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardHold;
import dev.carb.frontierquests.api.event.QuestItemRewardEvent;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.Gives;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.runtime.Notices;
import dev.carb.frontierquests.runtime.QuestRuntime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.common.NeoForge;
import dev.carb.frontierquests.api.reward.CommandReward;
import dev.carb.frontierquests.api.reward.ItemReward;
import dev.carb.frontierquests.api.reward.LootTableReward;
import dev.carb.frontierquests.api.reward.QuestReward;
import dev.carb.frontierquests.api.reward.TriggerReward;
import dev.carb.frontierquests.api.reward.UnlockReward;
import dev.carb.frontierquests.api.reward.XpReward;
import dev.carb.frontierquests.api.quest.GiveResult;

public final class Rewards {
    private static java.util.function.BiPredicate<ServerPlayer, ItemStack> ITEM_TELLER = (player, stack) -> false;
    private static final Map<ResourceLocation, List<BiConsumer<ServerPlayer, Quest>>> HANDLERS = new HashMap<>();
    private static final Set<ResourceLocation> WARNED = new HashSet<>();

    private Rewards() {}

    public static void onTrigger(ResourceLocation id, BiConsumer<ServerPlayer, Quest> handler) {
        HANDLERS.computeIfAbsent(id, k -> new ArrayList<>()).add(handler);
    }

    public static long grant(ServerPlayer player, Quest quest) {
        return grant(player, quest, Map.of());
    }

    public static long grant(ServerPlayer player, Quest quest, Map<String, Integer> paid) {
        return grant(player, quest, quest.rewards(), -1L, true, paid);
    }

    public static long grantHeld(ServerPlayer player, Quest quest, long held) {
        return grantHeld(player, quest, held, Map.of());
    }

    public static long grantHeld(ServerPlayer player, Quest quest, long held, Map<String, Integer> paid) {
        return grant(player, quest, quest.rewards(), held, false, paid);
    }

    public static String creditKey(RewardDef reward) {
        if (reward instanceof ItemReward item)
            return item.item().id().toString();
        if (reward instanceof TriggerReward trigger)
            return "trigger:" + trigger.id();
        return null;
    }

    public static void grantOnAccept(ServerPlayer player, Quest quest, boolean withItems) {
        List<RewardDef> rewards = withItems ? quest.onAccept()
                : quest.onAccept().stream().filter(r -> !handsOver(r)).toList();
        grant(player, quest, rewards, -1L, false, Map.of());
    }

    private static boolean handsOver(RewardDef reward) {
        return reward instanceof ItemReward || reward instanceof XpReward || reward instanceof LootTableReward;
    }

    private static long grant(ServerPlayer player, Quest quest, List<RewardDef> rewards, long which, boolean signHeld,
                              Map<String, Integer> paid) {
        long held = 0;
        Map<String, Integer> credit = new HashMap<>(paid);
        for (int i = 0; i < rewards.size(); i++) {
            RewardDef reward = credited(rewards.get(i), credit);
            if (reward == null || (i < Long.SIZE && (which & (1L << i)) == 0))
                continue;
            try {
                if (reward instanceof ItemReward item) {
                    ItemStack stack = item.item().toStack(item.count());
                    if (!stack.isEmpty() && !RewardHold.accepts(player, stack)) {
                        if (redirected(player, quest, stack))
                            continue;
                        if (i < Long.SIZE && rewards == quest.rewards()) {
                            held |= 1L << i;
                            if (signHeld)
                                RewardHold.held(player, stack);
                            continue;
                        }
                    }
                }
                give(player, quest, reward);
            } catch (RuntimeException e) {
                FrontierQuests.LOGGER.error("Reward {} of quest {} failed", reward.type().id(), quest.id(), e);
            }
        }
        return held;
    }

    private static RewardDef credited(RewardDef reward, Map<String, Integer> credit) {
        String key = creditKey(reward);
        Integer left = key == null ? null : credit.get(key);
        if (left == null)
            return reward;
        int count = reward instanceof ItemReward item ? item.count() : 1;
        int used = Math.min(left, count);
        if (used == left) credit.remove(key); else credit.put(key, left - used);
        if (used >= count)
            return null;
        return new ItemReward(((ItemReward) reward).item(), count - used);
    }

    public static void giveTaskItem(ServerPlayer player, Quest quest, Gives gives) {
        ItemStack stack = gives.item().toStack(gives.count());
        if (stack.isEmpty()) {
            FrontierQuests.LOGGER.warn("Task of quest {} gives no such item {}", quest.id(), gives.item().id());
            return;
        }
        dev.carb.frontierquests.item.MeantFor.markIfDelivered(quest, stack);
        giveStack(player, stack);
    }

    public static boolean grantPooled(ServerPlayer player, Quest quest, RewardDef reward) {
        if (reward instanceof ItemReward item) {
            ItemStack stack = item.item().toStack(item.count());
            if (!RewardHold.accepts(player, stack))
                return redirected(player, quest, stack);
        }
        give(player, quest, reward);
        return true;
    }

    private static boolean redirected(ServerPlayer player, Quest quest, ItemStack stack) {
        ItemStack given = stack.copy();
        if (!RewardHold.redirect(player, stack))
            return false;
        NeoForge.EVENT_BUS.post(new QuestItemRewardEvent(player, quest, given));
        QuestRuntime.markDirty(player);
        return true;
    }

    private static void give(ServerPlayer player, Quest quest, RewardDef reward) {
        if (reward instanceof ItemReward item) {
            ItemStack stack = item.item().toStack(item.count());
            if (stack.isEmpty()) {
                FrontierQuests.LOGGER.warn("Reward of quest {}: no such item {}", quest.id(), item.item().id());
                return;
            }
            NeoForge.EVENT_BUS.post(new QuestItemRewardEvent(player, quest, stack));
            giveStack(player, stack);
        } else if (reward instanceof XpReward xp) {
            if (xp.levels())
                player.giveExperienceLevels(xp.amount());
            else
                player.giveExperiencePoints(xp.amount());
            Notices.xp(player, xp.amount(), xp.levels());
        } else if (reward instanceof LootTableReward loot) {
            ServerLevel level = player.serverLevel();
            LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, loot.table()));
            LootParams params = new LootParams.Builder(level)
                    .withParameter(LootContextParams.THIS_ENTITY, player)
                    .withParameter(LootContextParams.ORIGIN, player.position())
                    .create(LootContextParamSets.GIFT);
            table.getRandomItems(params).forEach(stack -> {
                NeoForge.EVENT_BUS.post(new QuestItemRewardEvent(player, quest, stack));
                giveStack(player, stack);
            });
        } else if (reward instanceof CommandReward command) {
            var source = player.createCommandSourceStack();
            if (command.runAs() == CommandReward.RunAs.SERVER)
                source = source.withPermission(2).withSuppressedOutput();
            player.server.getCommands().performPrefixedCommand(source, command.command());
        } else if (reward instanceof UnlockReward unlock) {
            List<ResourceLocation> items = new ArrayList<>();
            unlock.items().forEach(matcher -> {
                if (matcher.isTag())
                    BuiltInRegistries.ITEM.getTagOrEmpty(matcher.tag()).forEach(h -> h.unwrapKey().ifPresent(k -> items.add(k.location())));
                else
                    items.add(matcher.id());
            });
            if (QuestStates.unlock(player, items))
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "frontier_quests.reward.unlock", unlock.itemNames()), false);
        } else if (reward instanceof QuestReward next) {
            GiveResult result = QuestStates.give(player, next.id());
            if (result == GiveResult.UNKNOWN_QUEST)
                FrontierQuests.LOGGER.warn("Quest {} gives the quest {}, which does not exist", quest.id(), next.id());
        } else if (reward instanceof TriggerReward trigger) {
            fire(player, quest, trigger.id());
        } else {
            reward.grant(player, quest);
        }
    }

    public static void fire(ServerPlayer player, Quest quest, ResourceLocation id) {
        List<BiConsumer<ServerPlayer, Quest>> handlers = HANDLERS.get(id);
        if (handlers == null) {
            if (WARNED.add(id))
                FrontierQuests.LOGGER.warn("Quest {} gives the reward trigger {}, but nothing handles it", quest.id(), id);
            return;
        }
        for (BiConsumer<ServerPlayer, Quest> handler : List.copyOf(handlers))
            handler.accept(player, quest);
    }

    public static void onItemReward(java.util.function.BiPredicate<ServerPlayer, ItemStack> teller) {
        ITEM_TELLER = teller;
    }

    private static void giveStack(ServerPlayer player, ItemStack stack) {
        ItemStack shown = stack.copy();
        boolean dropped = false;
        while (!stack.isEmpty()) {
            ItemStack part = stack.split(Math.min(stack.getCount(), stack.getMaxStackSize()));
            if (!player.getInventory().add(part)) {
                player.drop(part, false);
                dropped = true;
            }
        }
        if (dropped || !ITEM_TELLER.test(player, shown))
            Notices.item(player, shown, dropped);
        QuestRuntime.markDirty(player);
    }
}
