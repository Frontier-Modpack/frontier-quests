package dev.carb.frontierquests.config;

import dev.carb.frontierquests.api.client.ui.TextSize;
import net.neoforged.neoforge.common.ModConfigSpec;

/** The mod's settings: the common (server) options and the client options of the HUD tracker and the journal. */
public final class QuestsConfig {
    /** Where the HUD tracker sits. */
    public enum HudSide { LEFT, RIGHT }

    private static final ModConfigSpec.Builder COMMON = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue GIVE_JOURNAL_ON_FIRST_JOIN = COMMON
            .comment("Give every player a Quest Journal the first time they join the world.")
            .define("giveJournalOnFirstJoin", true);
    public static final ModConfigSpec.IntValue INACTIVE_DAYS = COMMON
            .comment("A player of the world (anyone who has logged in) who has not been seen for this many real days no longer",
                    "holds back the 'together' quests, which wait for every active player, offline ones included.")
            .defineInRange("inactiveDays", 7, 1, 3650);
    public static final ModConfigSpec COMMON_SPEC = COMMON.build();

    private static final ModConfigSpec.Builder CLIENT = new ModConfigSpec.Builder();
    public static final ModConfigSpec.EnumValue<HudSide> HUD_SIDE = CLIENT
            .comment("Side of the screen where the pinned quests are listed.")
            .defineEnum("hudSide", HudSide.LEFT);
    public static final ModConfigSpec.DoubleValue HUD_SCALE = CLIENT
            .comment("Size of the pinned quests list (1.0 = normal).")
            .defineInRange("hudScale", 1.0, 0.5, 2.0);
    public static final ModConfigSpec.BooleanValue HUD_VISIBLE = CLIENT
            .comment("Show the pinned quests list (the HUD key toggles it).")
            .define("hudVisible", true);
    public static final ModConfigSpec.BooleanValue HUD_IN_CONTAINERS = CLIENT
            .comment("Show the pinned quests list beside open chests, the inventory and the other screens with slots too,",
                    "at the bottom left, wherever there is room for it. The lists of EMI move out of its way.")
            .define("hudInContainers", true);
    public static final ModConfigSpec.IntValue HUD_TOP_OFFSET = CLIENT
            .comment("Distance from the top of the screen (GUI pixels) of the pinned quests list on the right side.",
                    "-1 = automatic: below the minimap when there is one, otherwise at the top.",
                    "0 or more = that exact offset.")
            .defineInRange("hudTopOffset", -1, -1, 4096);
    public static final ModConfigSpec.BooleanValue PIN_EVERY_QUEST = CLIENT
            .comment("Pin every quest you accept to the list by itself, not only the main ones.")
            .define("pinEveryQuest", false);
    public static final ModConfigSpec.EnumValue<TextSize> HUD_TEXT_SIZE = CLIENT
            .comment("Text size of the pinned quests list, in GUI Scale steps: as if the GUI Scale were one or two steps",
                    "lower (SMALLER, SMALLEST) or higher (BIGGER, BIGGEST). Applied on top of hudScale.")
            .defineEnum("hudTextSize", TextSize.NORMAL);
    public static final ModConfigSpec.EnumValue<TextSize> JOURNAL_TEXT_SIZE = CLIENT
            .comment("Text size of the journal (quests, Collections, library, holdings), in GUI Scale steps: as if the GUI",
                    "Scale were one or two steps lower (SMALLER, SMALLEST: more of a page fits) or higher (BIGGER, BIGGEST).",
                    "Never below GUI Scale 1 nor above the largest the window allows. Shows the next time the journal opens.")
            .defineEnum("journalTextSize", TextSize.SMALLER);
    public static final ModConfigSpec CLIENT_SPEC = CLIENT.build();

    private QuestsConfig() {}

    /** Real days without a login after which a colony member stops counting (14 until the config is loaded). */
    public static int inactiveDays() {
        return COMMON_SPEC.isLoaded() ? INACTIVE_DAYS.get() : 14;
    }

    /** The journal's text size: one step smaller until the config is loaded. */
    public static TextSize journalTextSize() {
        return CLIENT_SPEC.isLoaded() ? JOURNAL_TEXT_SIZE.get() : TextSize.SMALLER;
    }

    /** The pinned quests list's text size: normal until the config is loaded. */
    public static TextSize hudTextSize() {
        return CLIENT_SPEC.isLoaded() ? HUD_TEXT_SIZE.get() : TextSize.NORMAL;
    }

    /** Whether to give the journal: true until the config is loaded (a test server may not have loaded it). */
    public static boolean giveJournal() {
        return !COMMON_SPEC.isLoaded() || GIVE_JOURNAL_ON_FIRST_JOIN.get();
    }
}
