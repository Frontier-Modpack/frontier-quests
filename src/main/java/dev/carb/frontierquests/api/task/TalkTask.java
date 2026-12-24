package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;

public record TalkTask(String giver, Optional<String> orGiver) implements TaskDef {
    public static final TaskType<TalkTask> TYPE = new TaskType<>(FrontierQuests.id("talk"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("giver").forGetter(TalkTask::giver),
            Codec.STRING.optionalFieldOf("or_giver").forGetter(TalkTask::orGiver)
    ).apply(i, TalkTask::new)));

    public TalkTask(String giver) {
        this(giver, Optional.empty());
    }

    public boolean answeredBy(MinecraftServer server, String present) {
        return Givers.answersFor(present, giver)
                || orGiver.isPresent() && Givers.answersFor(present, orGiver.get()) && Givers.away(server, giver);
    }

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public void validate(ValidationContext ctx) {
        ctx.giver(giver);
        orGiver.ifPresent(second -> validateSecond(ctx, giver, second));
    }

    static void validateSecond(ValidationContext ctx, String giver, String second) {
        ctx.giver(second);
        if (giver.isEmpty())
            ctx.error("or_giver needs a giver");
        else if (giver.equals(second))
            ctx.error("or_giver is the giver itself: " + second);
    }
}
