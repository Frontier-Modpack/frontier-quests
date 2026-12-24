package dev.carb.frontierquests.api;

import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.runtime.QuestRuntime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class QuestItemSources {
    public interface Source {
        long count(Player player, ItemMatcher matcher);
        long take(ServerPlayer player, ItemMatcher matcher, long max);
    }

    public interface HandOverSource {
        List<Container> containers(ServerPlayer player);
    }

    public interface RemainderHandler {
        boolean keep(ServerPlayer player, ItemStack taken, ItemStack remainder, long amount);
    }

    private static final List<Source> SOURCES = new ArrayList<>();
    private static final List<RemainderHandler> REMAINDERS = new ArrayList<>();
    private static final List<HandOverSource> HAND_OVER = new ArrayList<>();
    private static ServerPlayer handOverPlayer;
    private static int handOverTick = -1;
    private static List<Container> handOverContainers = List.of();

    private QuestItemSources() {}

    public static void register(Source source) {
        SOURCES.add(Objects.requireNonNull(source));
    }

    public static void registerRemainderHandler(RemainderHandler handler) {
        REMAINDERS.add(Objects.requireNonNull(handler));
    }

    public static void registerHandOver(HandOverSource source) {
        HAND_OVER.add(Objects.requireNonNull(source));
    }

    public static List<Container> handOverContainers(ServerPlayer player) {
        int tick = player.server.getTickCount();
        if (player != handOverPlayer || tick != handOverTick) {
            List<Container> found = new ArrayList<>();
            for (HandOverSource source : HAND_OVER)
                found.addAll(source.containers(player));
            handOverPlayer = player;
            handOverTick = tick;
            handOverContainers = List.copyOf(found);
        }
        return handOverContainers;
    }

    public static void forgetHandOver() {
        handOverPlayer = null;
        handOverTick = -1;
        handOverContainers = List.of();
    }

    public static long countAtHandOver(ServerPlayer player, ItemMatcher matcher) {
        long total = count(player, matcher);
        for (Container container : handOverContainers(player))
            for (int i = 0; i < container.getContainerSize(); i++) {
                ItemStack stack = container.getItem(i);
                if (matcher.matches(stack))
                    total += stack.getCount();
            }
        return total;
    }

    public static long takeAtHandOver(ServerPlayer player, ItemMatcher matcher, long max) {
        long taken = take(player, matcher, max);
        long left = max - taken;
        for (Container container : handOverContainers(player)) {
            boolean changed = false;
            for (int i = 0; i < container.getContainerSize() && left > 0; i++) {
                ItemStack stack = container.getItem(i);
                if (!matcher.matches(stack))
                    continue;
                int amount = (int) Math.min(left, stack.getCount());
                ItemStack remainder = stack.getCraftingRemainingItem();
                ItemStack delivered = stack.copyWithCount(1);
                container.removeItem(i, amount);
                giveBack(player, delivered, remainder, amount);
                left -= amount;
                changed = true;
            }
            if (changed)
                container.setChanged();
            if (left == 0)
                break;
        }
        return max - left;
    }

    public static void giveBack(ServerPlayer player, ItemStack taken, ItemStack remainder, long amount) {
        if (remainder.isEmpty())
            return;
        for (RemainderHandler handler : REMAINDERS)
            if (handler.keep(player, taken, remainder, amount))
                return;
        giveNow(player, remainder, amount);
    }

    public static void giveNow(ServerPlayer player, ItemStack remainder, long amount) {
        for (long left = amount; left > 0; ) {
            int n = (int) Math.min(left, remainder.getMaxStackSize());
            player.getInventory().placeItemBackInInventory(remainder.copyWithCount(n));
            left -= n;
        }
    }

    public static long count(Player player, ItemMatcher matcher) {
        Inventory inventory = player.getInventory();
        long total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (matcher.matches(stack))
                total += stack.getCount();
        }
        for (Source source : SOURCES) {
            long extra = Math.max(0, source.count(player, matcher));
            total += Math.min(extra, Long.MAX_VALUE - total);
        }
        return total;
    }

    public static long take(ServerPlayer player, ItemMatcher matcher, long max) {
        if (max <= 0)
            return 0;
        Inventory inventory = player.getInventory();
        long left = max;
        for (int i = 0; i < inventory.getContainerSize() && left > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!matcher.matches(stack))
                continue;
            int amount = (int) Math.min(left, stack.getCount());
            ItemStack remainder = stack.getCraftingRemainingItem();
            ItemStack delivered = stack.copyWithCount(1);
            stack.shrink(amount);
            if (stack.isEmpty())
                inventory.setItem(i, ItemStack.EMPTY);
            giveBack(player, delivered, remainder, amount);
            left -= amount;
        }
        if (left < max) {
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
        }
        for (Source source : SOURCES) {
            if (left == 0)
                break;
            left -= Math.clamp(source.take(player, matcher, left), 0L, left);
        }
        if (left < max)
            changed(player);
        return max - left;
    }

    public static void changed(Player player) {
        QuestRuntime.markDirty(player);
    }
}
