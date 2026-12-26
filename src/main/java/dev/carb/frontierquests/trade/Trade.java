package dev.carb.frontierquests.trade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.quest.Quest;
import java.util.List;

/**
 * A trade of the pack as the journal shows it:
 * {@code data/<ns>/frontier_titles/<id>.json}, the same file that holds the titles of its grades, so a trade is
 * written in one place only. The translation
 * keys are {@code profession.<ns>.<id>} for its name and {@code title.<ns>.<grade id>} for a grade.
 *
 * @param id       the file name
 * @param namespace the namespace of the file
 * @param name     the English name
 * @param order    its place in the journal
 * @param giver    who opens the trade: it shows once the story has opened this giver
 * @param quests   its quests: whole ids, or {@code prefix/*}; a whole id wins over the prefixes of the other trades
 * @param freight  its long accounts of long standing: quests of
 *                 the trade that stay open for most of the game, so they show apart and say nothing on how the trade goes
 * @param givers   of the quests of a prefix, only those these givers give (empty: anybody's)
 * @param notGivers of the quests of a prefix, not those these givers give
 * @param notLines of the quests of a prefix, not those of these lines
 * @param grades   its grades in order, each earned with a quest; may be empty
 */
public record Trade(String id, String namespace, String name, int order, String giver, List<String> quests, List<String> freight,
                    List<String> givers, List<String> notGivers, List<String> notLines, List<Grade> grades) {

    /** A grade: the quest that earns it and its English name. */
    public record Grade(String id, String quest, String name) {
        static final Codec<Grade> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Grade::id),
                Codec.STRING.fieldOf("quest").forGetter(Grade::quest),
                Codec.STRING.fieldOf("name").forGetter(Grade::name)
        ).apply(i, Grade::new));
    }

    /** The fields of the file; the others (the forms of the titles) are read by the mod that gives the titles. */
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

    /** Whether an entry of {@link #quests} is a prefix ({@code farmer/*}) and not a whole id. */
    static boolean isPrefix(String entry) {
        return entry.endsWith("/*");
    }

    /**
     * Whether the trade names this quest by its whole id, outside its accounts: a job of somebody else's, such as a load taken
     * at the freight register, so it is asked of who gives it and not of the keeper of the trade.
     */
    public boolean names(String questId) {
        return quests.contains(questId);
    }

    /** Whether the quest falls under this prefix and passes the filters of the trade. */
    boolean takes(String prefix, Quest quest) {
        String giver = quest.giver().orElse("");
        return quest.id().startsWith(prefix.substring(0, prefix.length() - 1))
                && (givers.isEmpty() || givers.contains(giver)) && !notGivers.contains(giver)
                && (quest.line() == null || !notLines.contains(quest.line().getPath()));
    }
}
