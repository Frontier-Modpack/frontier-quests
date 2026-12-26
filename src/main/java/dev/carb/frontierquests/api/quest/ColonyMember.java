package dev.carb.frontierquests.api.quest;

import java.util.UUID;

/** A member of the world's player roster, called the colony (every real player who has logged in), as asked for: the stored data plus whether they are online now and still count. */
public record ColonyMember(UUID id, String name, boolean online, long lastSeenMillis, boolean active) {}
