package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.Codec;
import dev.carb.frontierquests.api.match.ItemSpec;

public record Gives(ItemSpec item, int count) {
    public static final Codec<Gives> CODEC = RecordCodecBuilder.create(i -> i.group(
            ItemSpec.CODEC.fieldOf("item").forGetter(Gives::item),
            Codecs.COUNT.optionalFieldOf("count", 1).forGetter(Gives::count)
    ).apply(i, Gives::new));
}
