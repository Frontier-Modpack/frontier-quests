package dev.carb.frontierquests.api.quest;

import java.util.UUID;

public record ColonyMember(UUID id, String name, boolean online, long lastSeenMillis, boolean active) {}
