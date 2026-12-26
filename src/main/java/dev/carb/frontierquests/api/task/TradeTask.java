package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.quest.Codecs;
import java.util.Optional;

/**
 * Buy or sell items at a shop (any shop if none is named): reported by the mod that owns the shops.
 * <p>JSON fields: "shop" (optional), "item", "count"; types "buy" and "sell".
 */
public record TradeTask(boolean selling, Optional<String> shop, ItemMatcher item, int count) implements TaskDef {
    public static final TaskType<TradeTask> BUY = new TaskType<>(FrontierQuests.id("buy"), codec(false));
    public static final TaskType<TradeTask> SELL = new TaskType<>(FrontierQuests.id("sell"), codec(true));

    private static MapCodec<TradeTask> codec(boolean selling) {
        return RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.optionalFieldOf("shop").forGetter(TradeTask::shop),
                ItemMatcher.CODEC.fieldOf("item").forGetter(TradeTask::item),
                Codecs.COUNT.optionalFieldOf("count", 1).forGetter(TradeTask::count)
        ).apply(i, (shop, item, count) -> new TradeTask(selling, shop, item, count)));
    }

    @Override
    public TaskType<?> type() {
        return selling ? SELL : BUY;
    }

    @Override
    public long target() {
        return count;
    }

    @Override
    public void validate(ValidationContext ctx) {
        ctx.ref(item.item());
    }
}
