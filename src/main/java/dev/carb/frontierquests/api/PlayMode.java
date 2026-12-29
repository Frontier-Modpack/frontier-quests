package dev.carb.frontierquests.api;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * How the players of one world go through the shared quests ({@code together}). It belongs to the world, not to a player,
 * and is saved with it; see {@link FrontierQuestsApi#playMode} and {@link FrontierQuestsApi#setPlayMode}. With one player
 * the two modes are the same.
 */
public enum PlayMode implements StringRepresentable {
    /**
     * A shared quest waits until every active player has taken it, and anybody's progress opens it for everybody. The
     * mode of a world until somebody chooses.
     */
    TOGETHER("together"),
    /**
     * Each player follows a story of their own: a shared quest waits for nobody (except in a chapter that always waits,
     * {@link dev.carb.frontierquests.api.story.Chapter#waitsForAll}) and opens with the player's own progress. The world
     * is still one: a choice made by the first player holds for all.
     */
    SEPARATE("separate");

    public static final Codec<PlayMode> CODEC = StringRepresentable.fromEnum(PlayMode::values);
    private final String id;

    PlayMode(String id) {
        this.id = id;
    }

    /** The mode with this id; {@link #TOGETHER} for one that is not known. */
    public static PlayMode byId(String id) {
        return SEPARATE.id.equals(id) ? SEPARATE : TOGETHER;
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
