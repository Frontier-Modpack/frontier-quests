package dev.carb.frontierquests.api.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.quest.Codecs;
import java.util.List;
import java.util.Set;

public record Chapter(String id, String title, List<String> opens, List<Mission> missions) {
    public static final Codec<Chapter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codecs.QUEST_ID_CODEC.fieldOf("id").forGetter(Chapter::id),
            Codec.STRING.fieldOf("title").forGetter(Chapter::title),
            Codec.STRING.listOf().optionalFieldOf("opens", List.of()).forGetter(Chapter::opens),
            Mission.CODEC.listOf().fieldOf("missions").forGetter(Chapter::missions)
    ).apply(i, Chapter::new));

    public static final Set<String> FIELDS = Set.of("id", "title", "opens", "missions");

    public Chapter {
        opens = List.copyOf(opens);
        missions = List.copyOf(missions);
    }
}
