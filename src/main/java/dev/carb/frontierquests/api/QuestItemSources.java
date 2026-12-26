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

/** Items available to quests, including storage supplied by other mods without a dependency on them. */
public final class QuestItemSources {
    /**
     * Additional storage, excluding stacks already present in the player's inventory. Implementations must
     * honor the complete matcher, including components. Count is read on both logical sides; the client must
     * use synchronized state. Take runs on the server thread and returns the amount actually removed, between
     * zero and max. Storage mutations must call {@link QuestItemSources#changed(Player)}.
     */
    public interface Source {
        long count(Player player, ItemMatcher matcher);
        long take(ServerPlayer player, ItemMatcher matcher, long max);
    }

    /**
     * Storage that counts only when the player hands items over (the Deliver button of a {@code deliver} task or of a
     * quest with the {@code deliver} field), never for carried items: the cart or the pack animal of the player standing
     * next to the giver, as another mod supplies them. Asked on the server only, once per server tick and player
     * however many tasks look at it. The containers are changed in place through {@link Container#removeItem}.
     */
    public interface HandOverSource {
        List<Container> containers(ServerPlayer player);
    }

    /**
     * Hears the empty containers of delivered goods before they go back to the player: returns true when it
     * keeps them to give back itself, later; false leaves
     * them to {@link #giveBack}, at once. Asked on the server only, once for each stack taken.
     */
    public interface RemainderHandler {
        boolean keep(ServerPlayer player, ItemStack taken, ItemStack remainder, long amount);
    }

    private static final List<Source> SOURCES = new ArrayList<>();
    private static final List<RemainderHandler> REMAINDERS = new ArrayList<>();
    private static final List<HandOverSource> HAND_OVER = new ArrayList<>();
    /** The last hand-over search: one per player and tick, so a click over many tasks searches once. */
    private static ServerPlayer handOverPlayer;
    private static int handOverTick = -1;
    private static List<Container> handOverContainers = List.of();

    private QuestItemSources() {}

    /** Registers one source during common setup, on both the client and dedicated server. */
    public static void register(Source source) {
        SOURCES.add(Objects.requireNonNull(source));
    }

    /** Registers a hearer of the containers left by delivered goods, during common setup. */
    public static void registerRemainderHandler(RemainderHandler handler) {
        REMAINDERS.add(Objects.requireNonNull(handler));
    }

    /** Registers storage counted at hand-overs only, during common setup. */
    public static void registerHandOver(HandOverSource source) {
        HAND_OVER.add(Objects.requireNonNull(source));
    }

    /** The hand-over containers next to the player now (see {@link HandOverSource}). */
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

    /**
     * Drops the last hand-over search, which holds a player and the containers next to them. Called by the runtime
     * when the server stops, so a closed world is not kept in memory until the next hand-over.
     */
    public static void forgetHandOver() {
        handOverPlayer = null;
        handOverTick = -1;
        handOverContainers = List.of();
    }

    /** As {@link #count}, plus what the hand-over storage next to the player holds (the Deliver button). */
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

    /** As {@link #take}, then from the hand-over storage next to the player: the pockets go first. */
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

    /**
     * The empty container of delivered goods: {@code amount}
     * copies of the delivered item's crafting remainder go into the player's inventory, or to the ground when it is full.
     * Does nothing for an item without a remainder. {@code taken} is one of the delivered items, for the
     * {@link RemainderHandler}s, which may keep the containers to give them back themselves.
     */
    public static void giveBack(ServerPlayer player, ItemStack taken, ItemStack remainder, long amount) {
        if (remainder.isEmpty())
            return;
        for (RemainderHandler handler : REMAINDERS)
            if (handler.keep(player, taken, remainder, amount))
                return;
        giveNow(player, remainder, amount);
    }

    /** The containers into the player's inventory, or to the ground when it is full. */
    public static void giveNow(ServerPlayer player, ItemStack remainder, long amount) {
        for (long left = amount; left > 0; ) {
            int n = (int) Math.min(left, remainder.getMaxStackSize());
            player.getInventory().placeItemBackInInventory(remainder.copyWithCount(n));
            left -= n;
        }
    }

    /** Counts matching items in the inventory and all registered additional storage. */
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

    /** Removes up to max matching items, using inventory stacks before additional storage. */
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

    /** Queues the existing inventory recount; safe during delivery or reward handling without reentry. */
    public static void changed(Player player) {
        QuestRuntime.markDirty(player);
    }
}
