package dev.carb.frontierquests.api.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.quest.Codecs;
import java.util.List;
import java.util.Set;

public record Mission(String id, String title, List<String> goals, List<String> includes) {
    public static final Codec<Mission> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codecs.QUEST_ID_CODEC.fieldOf("id").forGetter(Mission::id),
            Codec.STRING.fieldOf("title").forGetter(Mission::title),
            Codecs.QUEST_ID_CODEC.listOf().fieldOf("goals").forGetter(Mission::goals),
            Codecs.QUEST_ID_CODEC.listOf().optionalFieldOf("includes", List.of()).forGetter(Mission::includes)
    ).apply(i, Mission::new));

    public static final Set<String> FIELDS = Set.of("id", "title", "goals", "includes");

    public Mission {
        goals = List.copyOf(goals);
        includes = List.copyOf(includes);
    }
}
