package dev.carb.frontierquests.api.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;

public record Story(boolean partial, List<Chapter> chapters) {
    public static final Story EMPTY = new Story(false, List.of());
    public static final int NO_CHAPTER = -1;

    public static final Codec<Story> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("partial", false).forGetter(Story::partial),
            Chapter.CODEC.listOf().fieldOf("chapters").forGetter(Story::chapters)
    ).apply(i, Story::new));

    public static final Set<String> FIELDS = Set.of("partial", "chapters");

    public Story {
        chapters = List.copyOf(chapters);
    }

    public boolean isEmpty() {
        return chapters.isEmpty();
    }
}
