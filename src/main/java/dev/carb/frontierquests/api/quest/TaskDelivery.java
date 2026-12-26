package dev.carb.frontierquests.api.quest;

/** What one task received in one call. {@code taken}: items removed (or newly counted when the giver only looks). */
public record TaskDelivery(int task, long taken, long progress, long target) {}
