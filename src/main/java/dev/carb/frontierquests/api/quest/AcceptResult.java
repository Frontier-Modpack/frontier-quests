package dev.carb.frontierquests.api.quest;

/**
 * Result of {@link #accept}; {@code SERIES_FULL}: the block it is taken at has its quests under way already
 * ({@link dev.carb.frontierquests.progress.TakenAtLimit}); {@code SIDE_FULL}: a side quest, and the player already has
 * as many side quests under way as the limit allows ({@link dev.carb.frontierquests.progress.SideLimit}).
 */
public enum AcceptResult { OK, UNKNOWN_QUEST, ALREADY_ACTIVE, ALREADY_COMPLETED, NOT_OFFERED, SERIES_FULL, SIDE_FULL }
