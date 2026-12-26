package dev.carb.frontierquests.api.view;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jetbrains.annotations.Nullable;

/**
 * The trades of a player's journal: each trade he has met, his grade in it, its quests he has, and how
 * to go on when none of them is under way. A quest he has not taken never travels: a step names only who to talk to,
 * the number of a chapter, or a quest already in his journal.
 */
public record TradesView(List<Entry> trades) {
    /** No trades in the pack, or none met yet. */
    public static final TradesView NONE = new TradesView(List.of());

    public TradesView {
        trades = List.copyOf(trades);
    }

    /** The trade that holds this quest of the journal, or null. */
    @Nullable
    public Entry withQuest(String questId) {
        for (Entry trade : trades)
            if (trade.quests().contains(questId))
                return trade;
        return null;
    }

    /** How to go on in a trade. */
    public enum Kind {
        /** A quest of it is under way: there is nothing to add. */
        NONE,
        /** {@link Step#givers} have work to offer that leads on. */
        TALK,
        /** {@link Step#quest}, under way, has to be finished first. */
        FINISH,
        /** Nothing before chapter {@link Step#chapter}. */
        WAIT,
        /** Nothing now, and the story does not say when. */
        NOTHING,
        /** Every quest of the trade is done (the jobs that repeat are not counted). */
        DONE
    }

    /** The next step; only the field its {@link Kind} names is filled. */
    public record Step(Kind kind, List<String> givers, String quest, int chapter) {
        public static final Step NONE = new Step(Kind.NONE, List.of(), "", 0);
        public static final Step NOTHING = new Step(Kind.NOTHING, List.of(), "", 0);
        public static final Step DONE = new Step(Kind.DONE, List.of(), "", 0);

        public Step {
            givers = List.copyOf(givers);
        }

        public static Step talk(List<String> givers) {
            return new Step(Kind.TALK, givers, "", 0);
        }

        public static Step finish(String quest) {
            return new Step(Kind.FINISH, List.of(), quest, 0);
        }

        public static Step waitFor(int chapter) {
            return new Step(Kind.WAIT, List.of(), "", chapter);
        }

        public static final StreamCodec<RegistryFriendlyByteBuf, Step> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(i -> Kind.values()[i], Kind::ordinal), Step::kind,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64)), Step::givers,
                ByteBufCodecs.STRING_UTF8, Step::quest,
                ByteBufCodecs.VAR_INT, Step::chapter,
                Step::new);
    }

    /** The grade held: from 1, 0 before the first; out of {@code of}, 0 for a trade without grades. Its name as key and English. */
    public record Grade(int number, int of, String key, String english) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Grade> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Grade::number,
                ByteBufCodecs.VAR_INT, Grade::of,
                ByteBufCodecs.STRING_UTF8, Grade::key,
                ByteBufCodecs.STRING_UTF8, Grade::english,
                Grade::new);
    }

    /**
     * One trade: its id, its name (translation key and English), the giver whose face it has, the grade held, the quests of
     * the journal that belong to it (under way and done, the missions of the story too), which of them are long accounts
     * of long standing (shown apart, they do not say the trade is going on) and the next step.
     */
    public record Entry(String id, String key, String english, String giver, Grade grade, List<String> quests,
                        List<String> freight, Step step) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Head::id, ByteBufCodecs.STRING_UTF8, Head::key,
                        ByteBufCodecs.STRING_UTF8, Head::english, ByteBufCodecs.STRING_UTF8, Head::giver, Head::new),
                entry -> new Head(entry.id(), entry.key(), entry.english(), entry.giver()),
                Grade.CODEC, Entry::grade,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(1024)), Entry::quests,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64)), Entry::freight,
                Step.CODEC, Entry::step,
                (head, grade, quests, freight, step) -> new Entry(head.id(), head.key(), head.english(), head.giver(), grade, quests, freight, step));

        private record Head(String id, String key, String english, String giver) {}

        public Entry {
            quests = List.copyOf(quests);
            freight = List.copyOf(freight);
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, TradesView> CODEC =
            Entry.CODEC.apply(ByteBufCodecs.list(64)).map(TradesView::new, TradesView::trades);
}
