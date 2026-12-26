package dev.carb.frontierquests.api.reward;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardType;
import dev.carb.frontierquests.api.ValidationContext;
import net.minecraft.util.StringRepresentable;

/**
 * Runs a command (without the slash), as the console ({@code server}, default) or as the player.
 * <p>JSON fields: "command" (without the slash), "as" ("server" default, or "player").
 */
public record CommandReward(String command, RunAs runAs) implements RewardDef {
    public enum RunAs implements StringRepresentable {
        SERVER("server"), PLAYER("player");

        public static final Codec<RunAs> CODEC = StringRepresentable.fromEnum(RunAs::values);
        private final String id;

        RunAs(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final RewardType<CommandReward> TYPE = new RewardType<>(FrontierQuests.id("command"), RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("command").forGetter(CommandReward::command),
            RunAs.CODEC.optionalFieldOf("as", RunAs.SERVER).forGetter(CommandReward::runAs)
    ).apply(i, CommandReward::new)));

    @Override
    public RewardType<?> type() {
        return TYPE;
    }

    @Override
    public void validate(ValidationContext ctx) {
        if (command.isBlank())
            ctx.error("a command reward has an empty command");
        else if (command.startsWith("/"))
            ctx.warn("the command '" + command + "' starts with a slash (write it without)");
    }
}
