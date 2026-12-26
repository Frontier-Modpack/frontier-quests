package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.Codec;
import dev.carb.frontierquests.api.match.ItemSpec;

/**
 * The {@code gives} of a task: {@code {"item": "<id>" or {"id", "components"}, "count": n}} (count 1 if missing). The
 * player who completes that task gets the item once per completion of the quest (see {@code QuestStates#setProgress}).
 */
public record Gives(ItemSpec item, int count) {
    public static final Codec<Gives> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemSpec.CODEC.fieldOf("item").forGetter(Gives::item),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(Gives::count)
    ).apply(i, Gives::new));
}
