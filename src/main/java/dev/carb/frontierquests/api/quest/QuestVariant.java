package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.api.task.CounterTask;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Another description of a quest, shown instead of the base one while its condition holds for the player:
 * <pre>
 * "variants": [ { "id": "mayor_dead", "when": { "counter": "mymod:story/mayor_dead", "scope": "world", "count": 1 },
 *                 "description": "..." },
 *               { "id": "carpenter_here", "when": { "quest": "carpenter/arrives" }, "description": "..." } ]
 * </pre>
 * The first variant whose condition holds wins; with none the base description stays. The choice is made on the
 * server (the client does not know the world's counters) and travels with the page ({@code QuestInfo#variant}).
 * Translation key: {@code quest.<ns>.<quest id>.variant.<variant id>.description}.
 */
public record QuestVariant(String id, When when, String description) {
    public static final Codec<QuestVariant> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(QuestVariant::id),
            When.CODEC.fieldOf("when").forGetter(QuestVariant::when),
            Codec.STRING.optionalFieldOf("description", "").forGetter(QuestVariant::description)
    ).apply(i, QuestVariant::new));

    /**
     * When a variant applies: a counter reached ({@code "counter"}), a quest the player completed ({@code "quest"}, written like a requirement, {@code "<id>#n"}
     * or {@code "<id>@active"}, it also holds for one task done or for the quest taken), or all of a list
     * ({@code "all"}). Another form gets its own record and joins
     * {@link #CODEC} (as an alternative told apart by its keys).
     */
    public sealed interface When permits CounterAtLeast, QuestDone, AllOf {
        Codec<When> CODEC = Codec.recursive("variant condition", self -> Codec.either(CounterAtLeast.CODEC,
                Codec.either(QuestDone.CODEC, AllOf.codec(self))).xmap(
                e -> e.map(c -> (When) c, rest -> rest.map(q -> (When) q, a -> (When) a)),
                w -> w instanceof CounterAtLeast c ? com.mojang.datafixers.util.Either.left(c)
                        : com.mojang.datafixers.util.Either.right(w instanceof QuestDone q
                        ? com.mojang.datafixers.util.Either.left(q) : com.mojang.datafixers.util.Either.right((AllOf) w))));

        /** Whether it holds for this player now. Server thread. */
        boolean test(ServerPlayer player);

        /** The counters it reads: a change of one of them may change the page the player sees. */
        Set<ResourceLocation> counters();

        /** Reports mistakes ({@code /fq validate} and the load of the book). */
        void validate(java.util.function.Consumer<String> error);
    }

    /**
     * The player completed this quest. A completion already refreshes the player's journal, so nothing else is
     * watched; {@code /fq validate} checks that the quest exists.
     */
    public record QuestDone(String quest) implements When {
        static final Codec<QuestDone> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("quest").forGetter(QuestDone::quest)
        ).apply(i, QuestDone::new));

        @Override
        public boolean test(ServerPlayer player) {
            Requirement requirement;
            try {
                requirement = Requirement.parse(quest);
            } catch (IllegalArgumentException e) {
                return false;                            // reported by validate
            }
            var status = dev.carb.frontierquests.progress.QuestStates.status(player, requirement.questId());
            if (status == dev.carb.frontierquests.api.quest.QuestStatus.COMPLETED)
                return true;
            if (requirement.taken())
                return status == dev.carb.frontierquests.api.quest.QuestStatus.ACTIVE;
            if (requirement.task() < 0)
                return false;
            Quest required = dev.carb.frontierquests.api.QuestLookup.quest(requirement.questId());
            return required != null && requirement.task() < required.tasks().size()
                    && dev.carb.frontierquests.api.QuestProgressApi.isTaskDone(player.server, player.getUUID(), required,
                    requirement.task());
        }

        /** The id of the quest named, without {@code #n} or {@code @active}. */
        public String questId() {
            try {
                return Requirement.parse(quest).questId();
            } catch (IllegalArgumentException e) {
                return quest;
            }
        }

        @Override
        public Set<ResourceLocation> counters() {
            return Set.of();
        }

        @Override
        public void validate(java.util.function.Consumer<String> error) {
            if (quest.isBlank())
                error.accept("the quest of the condition is blank");
            try {
                Requirement.parse(quest);
            } catch (IllegalArgumentException e) {
                error.accept("the quest of the condition '" + quest + "' is malformed");
            }
        }
    }

    /** Every condition of the list holds ({@code "all": [ ... ]}). */
    public record AllOf(java.util.List<When> all) implements When {
        static Codec<AllOf> codec(Codec<When> when) {
            return RecordCodecBuilder.create(i -> i.group(
                    when.listOf().fieldOf("all").forGetter(AllOf::all)
            ).apply(i, AllOf::new));
        }

        @Override
        public boolean test(ServerPlayer player) {
            for (When when : all)
                if (!when.test(player))
                    return false;
            return true;
        }

        @Override
        public Set<ResourceLocation> counters() {
            Set<ResourceLocation> out = new java.util.HashSet<>();
            for (When when : all)
                out.addAll(when.counters());
            return Set.copyOf(out);
        }

        @Override
        public void validate(java.util.function.Consumer<String> error) {
            if (all.isEmpty())
                error.accept("an \"all\" condition lists nothing: the variant would always be shown");
            for (When when : all)
                when.validate(error);
        }
    }

    /** A counter (the world's, or the player's with {@code scope: "player"}) has reached {@code count}. */
    public record CounterAtLeast(ResourceLocation counter, CounterTask.Scope scope, long count) implements When {
        static final Codec<CounterAtLeast> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("counter").forGetter(CounterAtLeast::counter),
                CounterTask.Scope.CODEC.optionalFieldOf("scope", CounterTask.Scope.GLOBAL).forGetter(CounterAtLeast::scope),
                Codec.LONG.optionalFieldOf("count", 1L).forGetter(CounterAtLeast::count)
        ).apply(i, CounterAtLeast::new));

        @Override
        public boolean test(ServerPlayer player) {
            return QuestProgress.get(player.server).counter(scope, player.getUUID(), counter) >= count;
        }

        @Override
        public Set<ResourceLocation> counters() {
            return Set.of(counter);
        }

        @Override
        public void validate(java.util.function.Consumer<String> error) {
            if (count < 1)
                error.accept("count " + count + " is below 1: the variant would always be shown");
        }
    }
}
