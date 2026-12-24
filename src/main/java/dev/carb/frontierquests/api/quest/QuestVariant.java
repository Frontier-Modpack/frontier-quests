package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.api.task.CounterTask;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public record QuestVariant(String id, When when, String description) {
    public static final Codec<QuestVariant> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(QuestVariant::id),
            When.CODEC.fieldOf("when").forGetter(QuestVariant::when),
            Codec.STRING.optionalFieldOf("description", "").forGetter(QuestVariant::description)
    ).apply(i, QuestVariant::new));

    public sealed interface When permits CounterAtLeast, QuestDone, AllOf {
        Codec<When> CODEC = Codec.recursive("variant condition", self -> Codec.either(CounterAtLeast.CODEC,
                Codec.either(QuestDone.CODEC, AllOf.codec(self))).xmap(
                e -> e.map(c -> (When) c, rest -> rest.map(q -> (When) q, a -> (When) a)),
                w -> w instanceof CounterAtLeast c ? com.mojang.datafixers.util.Either.left(c)
                        : com.mojang.datafixers.util.Either.right(w instanceof QuestDone q
                        ? com.mojang.datafixers.util.Either.left(q) : com.mojang.datafixers.util.Either.right((AllOf) w))));

        boolean test(ServerPlayer player);

        Set<ResourceLocation> counters();

        void validate(java.util.function.Consumer<String> error);
    }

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
                return false;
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
