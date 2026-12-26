package dev.carb.frontierquests.condition;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.ConditionDef;
import dev.carb.frontierquests.api.ConditionType;
import net.minecraft.world.entity.Entity;

/**
 * The entity has this scoreboard tag ({@code /tag <entity> add <tag>}): a way to mark an entity for a quest.
 * <p>JSON fields: "tag" (scoreboard tag).
 */
public record TagCondition(String tag) implements ConditionDef {
    public static final ConditionType<TagCondition> TYPE = new ConditionType<>(FrontierQuests.id("tag"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("tag").forGetter(TagCondition::tag)
    ).apply(i, TagCondition::new)));

    @Override
    public ConditionType<?> type() {
        return TYPE;
    }

    @Override
    public boolean test(Entity entity) {
        return entity.getTags().contains(tag);
    }
}
