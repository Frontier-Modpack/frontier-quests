package dev.carb.frontierquests.trade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.quest.Quest;
import java.util.List;

public record Trade(String id, String namespace, String name, int order, String giver, List<String> quests, List<String> freight,
                    List<String> givers, List<String> notGivers, List<String> notLines, List<Grade> grades) {
    public record Grade(String id, String quest, String name) {
        static final Codec<Grade> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Grade::id),
                Codec.STRING.fieldOf("quest").forGetter(Grade::quest),
                Codec.STRING.fieldOf("name").forGetter(Grade::name)
        ).apply(i, Grade::new));
    }

    static Codec<Trade> codec(String namespace, String id) {
        return RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("profession").forGetter(Trade::name),
                Codec.INT.optionalFieldOf("order", 0).forGetter(Trade::order),
                Codec.STRING.fieldOf("giver").forGetter(Trade::giver),
                Codec.STRING.listOf().fieldOf("quests").forGetter(Trade::quests),
                Codec.STRING.listOf().optionalFieldOf("freight", List.of()).forGetter(Trade::freight),
                Codec.STRING.listOf().optionalFieldOf("givers", List.of()).forGetter(Trade::givers),
                Codec.STRING.listOf().optionalFieldOf("not_givers", List.of()).forGetter(Trade::notGivers),
                Codec.STRING.listOf().optionalFieldOf("not_lines", List.of()).forGetter(Trade::notLines),
                Grade.CODEC.listOf().optionalFieldOf("titles", List.of()).forGetter(Trade::grades)
        ).apply(i, (name, order, giver, quests, freight, givers, notGivers, notLines, grades) ->
                new Trade(id, namespace, name, order, giver, quests, freight, givers, notGivers, notLines, grades)));
    }

    public Trade {
        quests = List.copyOf(quests);
        freight = List.copyOf(freight);
        givers = List.copyOf(givers);
        notGivers = List.copyOf(notGivers);
        notLines = List.copyOf(notLines);
        grades = List.copyOf(grades);
    }

    public String nameKey() {
        return "profession." + namespace + "." + id;
    }

    public String gradeKey(Grade grade) {
        return "title." + namespace + "." + grade.id();
    }

    static boolean isPrefix(String entry) {
        return entry.endsWith("/*");
    }

    public boolean names(String questId) {
        return quests.contains(questId);
    }

    boolean takes(String prefix, Quest quest) {
        String giver = quest.giver().orElse("");
        return quest.id().startsWith(prefix.substring(0, prefix.length() - 1))
                && (givers.isEmpty() || givers.contains(giver)) && !notGivers.contains(giver)
                && (quest.line() == null || !notLines.contains(quest.line().getPath()));
    }
}
