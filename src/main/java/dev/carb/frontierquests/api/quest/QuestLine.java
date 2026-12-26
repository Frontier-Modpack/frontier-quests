package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * A quest line: one JSON file, {@code data/<ns>/frontier_quests/<path>.json} is the line {@code <ns>:<path>}.
 * Its quests inherit the line's {@code giver} unless they set their own (an explicit {@code null} = none).
 * {@code choices}: quests of the line offered together as one choice ({@link QuestChoice}).
 */
public record QuestLine(ResourceLocation id, String title, Optional<String> giver, List<Quest> quests,
                        List<QuestChoice> choices) {
    /** A line without choices. */
    public QuestLine(ResourceLocation id, String title, Optional<String> giver, List<Quest> quests) {
        this(id, title, giver, quests, List.of());
    }

    /** The line's own fields; the loader reads the quests one by one so a broken quest does not lose the line. */
    public record Header(String title, Optional<String> giver) {
        public static final MapCodec<Header> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("title").forGetter(Header::title),
                Codec.STRING.optionalFieldOf("giver").forGetter(Header::giver)
        ).apply(i, Header::new));
    }

    /** The fields of the line object; others are reported as typos. */
    public static final Set<String> FIELDS = Set.of("line", "title", "giver", "quests", "choices");

    /** All-or-nothing codec of the file {@code id}: used to write a line out and to test round trips. */
    public static Codec<QuestLine> codec(ResourceLocation id) {
        return RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("line").forGetter(l -> Optional.of(l.id.getPath())),
                Header.CODEC.forGetter(l -> new Header(l.title, l.giver)),
                Quest.CODEC.listOf().optionalFieldOf("quests", List.of()).forGetter(QuestLine::quests),
                QuestChoice.CODEC.listOf().optionalFieldOf("choices", List.of()).forGetter(QuestLine::choices)
        ).apply(i, (line, header, quests, choices) -> new QuestLine(id, header.title(), header.giver(),
                quests.stream().map(q -> q.attach(id, header.giver())).toList(), choices)));
    }
}
