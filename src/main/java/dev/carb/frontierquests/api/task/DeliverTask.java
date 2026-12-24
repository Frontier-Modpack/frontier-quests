package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.DeliveryTask;
import dev.carb.frontierquests.api.QuestItemSources;
import net.minecraft.server.level.ServerPlayer;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.match.ItemPredicate;
import dev.carb.frontierquests.api.quest.Codecs;
import java.util.List;
import java.util.Map;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.api.match.WeekTime;
import dev.carb.frontierquests.progress.QuestStates;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.Optional;

public record DeliverTask(ItemMatcher item, int count, Optional<Boolean> consume, List<ItemPredicate> predicates,
                          Optional<String> giver, boolean madeBySelf, Optional<WeekTime.Hours> hours,
                          Optional<String> orGiver) implements DeliveryTask {
    public static final TaskType<DeliverTask> TYPE = new TaskType<>(FrontierQuests.id("deliver"), RecordCodecBuilder.mapCodec(i -> i.group(
            ItemMatcher.CODEC.fieldOf("item").forGetter(DeliverTask::item),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(DeliverTask::count),
            Codec.BOOL.optionalFieldOf("consume").forGetter(DeliverTask::consume),
            ItemPredicate.LIST_CODEC.optionalFieldOf("predicates", List.of()).forGetter(DeliverTask::predicates),
            Codec.STRING.optionalFieldOf("giver").forGetter(DeliverTask::giver),
            Codec.BOOL.optionalFieldOf("made_by_self", false).forGetter(DeliverTask::madeBySelf),
            WeekTime.Hours.CODEC.optionalFieldOf("hours").forGetter(DeliverTask::hours),
            Codec.STRING.optionalFieldOf("or_giver").forGetter(DeliverTask::orGiver)
    ).apply(i, DeliverTask::new)));

    public DeliverTask {
        predicates = List.copyOf(predicates);
    }

    public DeliverTask(ItemMatcher item, int count, Optional<Boolean> consume, List<ItemPredicate> predicates,
                       Optional<String> giver, boolean madeBySelf, Optional<WeekTime.Hours> hours) {
        this(item, count, consume, predicates, giver, madeBySelf, hours, Optional.empty());
    }

    public DeliverTask(ItemMatcher item, int count, Optional<Boolean> consume, List<ItemPredicate> predicates,
                       Optional<String> giver) {
        this(item, count, consume, predicates, giver, false, Optional.empty());
    }

    public DeliverTask(ItemMatcher item, int count, Optional<Boolean> consume, List<ItemPredicate> predicates) {
        this(item, count, consume, predicates, Optional.empty());
    }

    public DeliverTask(ItemMatcher item, int count, Optional<Boolean> consume) {
        this(item, count, consume, List.of());
    }

    public ItemMatcher matchingItems() {
        return item.withPredicates(predicates);
    }

    public DeliverTask(ItemMatcher item, int count) {
        this(item, count, Optional.empty());
    }

    @Override
    public long count(ServerPlayer player) {
        return onTime(player) ? carried(player) : 0;
    }

    public long carried(ServerPlayer player) {
        if (!madeBySelf)
            return QuestItemSources.countAtHandOver(player, matchingItems());
        long total = 0;
        for (Map.Entry<ResourceLocation, Long> made : QuestStates.madeItems(player).entrySet()) {
            ItemMatcher one = only(made.getKey());
            if (one != null)
                total += Math.min(made.getValue(), QuestItemSources.countAtHandOver(player, one));
        }
        return total;
    }

    @Override
    public long take(ServerPlayer player, long max) {
        if (!onTime(player))
            return 0;
        if (!madeBySelf)
            return QuestItemSources.takeAtHandOver(player, matchingItems(), max);
        long taken = 0;
        for (Map.Entry<ResourceLocation, Long> made : List.copyOf(QuestStates.madeItems(player).entrySet())) {
            ItemMatcher one = only(made.getKey());
            if (one == null || taken >= max)
                continue;
            long got = QuestItemSources.takeAtHandOver(player, one, Math.min(max - taken, made.getValue()));
            QuestStates.useMade(player, made.getKey(), got);
            taken += got;
        }
        return taken;
    }

    private boolean onTime(ServerPlayer player) {
        return hours.isEmpty() || WeekTime.holds(List.of(), hours, player.serverLevel().getDayTime());
    }

    private ItemMatcher only(ResourceLocation id) {
        Optional<Holder.Reference<Item>> holder = BuiltInRegistries.ITEM.getHolder(id);
        if (holder.isEmpty() || !item.item().matches(holder.get()))
            return null;
        ItemMatcher m = matchingItems();
        return new ItemMatcher(RegistryMatcher.of(Registries.ITEM, id), m.components(), m.predicates());
    }

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public long target() {
        return count;
    }

    @Override
    public void validate(ValidationContext ctx) {
        ctx.ref(item.item());
        giver.ifPresent(ctx::giver);
        orGiver.ifPresent(second -> TalkTask.validateSecond(ctx, giver.orElse(""), second));
    }
}
