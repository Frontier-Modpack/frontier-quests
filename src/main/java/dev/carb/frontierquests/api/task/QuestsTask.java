package dev.carb.frontierquests.api.task;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.quest.Requirement;
import java.util.List;

/**
 * Complete these other quests (the summary quest of a collection). An entry written like a requirement taken
 * ({@code "mines/pay_sacks@active"}) counts as soon as that quest is accepted (still under way, or completed): a
 * lead in the journal that closes by itself when the player takes the quest it points to.
 * <p>JSON fields: "quests" (list of quest ids, optionally with "@active").
 */
public record QuestsTask(List<String> quests) implements TaskDef {
    public static final TaskType<QuestsTask> TYPE = new TaskType<>(FrontierQuests.id("quests"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.listOf().fieldOf("quests").forGetter(QuestsTask::quests)
    ).apply(i, QuestsTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean announced() {
        return false;
    }

    @Override
    public long target() {
        return quests.size();
    }

    /**
     * The entry read as a requirement (quest id, and whether taking it is enough); null if it is malformed or names
     * one task ({@code #n}, which only {@code requires} knows).
     */
    public static Requirement entry(String value) {
        try {
            Requirement parsed = Requirement.parse(value);
            return parsed.task() >= 0 ? null : parsed;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public void validate(ValidationContext ctx) {
        if (quests.isEmpty())
            ctx.error("a quests task lists no quest");
        for (String value : quests) {
            Requirement parsed = entry(value);
            if (parsed == null)
                ctx.error("quests entry '" + value + "' is neither a quest id nor '<id>@active'");
            else
                ctx.quest(parsed.questId());
        }
    }
}
