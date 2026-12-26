package dev.carb.frontierquests.api.quest;

/**
 * Where a quest stands for a player. Only ACTIVE and COMPLETED are stored; LOCKED and OFFERED are computed
 * (LOCKED = nothing can start it now: requirements not met, or only an event gives it).
 */
public enum QuestStatus {
    LOCKED, OFFERED, ACTIVE, COMPLETED
}
