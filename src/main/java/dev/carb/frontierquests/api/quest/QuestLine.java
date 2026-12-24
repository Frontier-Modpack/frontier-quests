package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

public record QuestLine(ResourceLocation id, String title, Optional<String> giver, List<Quest> quests,
                        List<QuestChoice> choices) {
    public QuestLine(ResourceLocation id, String title, Optional<String> giver, List<Quest> quests) {
        this(id, title, giver, quests, List.of());
    }

    public record Header(String title, Optional<String> giver) {
        public static final MapCodec<Header> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("title").forGetter(Header::title),
                Codec.STRING.optionalFieldOf("giver").forGetter(Header::giver)
        ).apply(i, Header::new));
    }

    public static final Set<String> FIELDS = Set.of("line", "title", "giver", "quests", "choices");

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
