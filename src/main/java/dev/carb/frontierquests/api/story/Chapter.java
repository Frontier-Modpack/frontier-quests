package dev.carb.frontierquests.api.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.quest.Codecs;
import java.util.List;
import java.util.Set;

/**
 * One chapter of the story: two or three {@link Mission}s done in any order; when every goal of its missions is done
 * (or closed by a choice) the next chapter opens. Chapters are numbered by their place in the file, from 0 (the
 * prologue). {@code opens} lists the givers whose side quests open from this chapter on: a giver who comes to town
 * ({@code arrives_on} of the town manifest) is opened by the chapter of the arrival.
 * {@code waits_for_all}: the shared quests ({@code together}) of its missions wait for every active player also in a world
 * where each player follows their own story ({@link dev.carb.frontierquests.api.PlayMode#SEPARATE}), for a chapter whose
 * events happen once for everybody. The players there may choose to go on without those missing.
 * The id is unique in the story; the title is English, the translation key is {@code story.<namespace>.chapter.<id>}.
 */
public record Chapter(String id, String title, List<String> opens, List<Mission> missions, boolean waitsForAll) {
    public static final Codec<Chapter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codecs.QUEST_ID_CODEC.fieldOf("id").forGetter(Chapter::id),
            Codec.STRING.fieldOf("title").forGetter(Chapter::title),
            Codec.STRING.listOf().optionalFieldOf("opens", List.of()).forGetter(Chapter::opens),
            Mission.CODEC.listOf().fieldOf("missions").forGetter(Chapter::missions),
            Codec.BOOL.optionalFieldOf("waits_for_all", false).forGetter(Chapter::waitsForAll)
    ).apply(i, Chapter::new));

    /** The JSON fields of a chapter; anything else is reported as a typo by the loader. */
    public static final Set<String> FIELDS = Set.of("id", "title", "opens", "missions", "waits_for_all");

    /** A chapter that waits for nobody when each player follows their own story. */
    public Chapter(String id, String title, List<String> opens, List<Mission> missions) {
        this(id, title, opens, missions, false);
    }

    public Chapter {
        opens = List.copyOf(opens);
        missions = List.copyOf(missions);
    }
}
