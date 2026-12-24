package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.api.TaskDef;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.match.Area;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.QuestBook;
import dev.carb.frontierquests.api.quest.QuestDrop;
import dev.carb.frontierquests.api.quest.Requirement;
import dev.carb.frontierquests.api.quest.StartTrigger;
import dev.carb.frontierquests.api.quest.Task;
import dev.carb.frontierquests.api.task.CounterTask;
import dev.carb.frontierquests.api.DeliveryTask;
import dev.carb.frontierquests.api.task.JoinTask;
import dev.carb.frontierquests.api.task.KillTask;
import dev.carb.frontierquests.api.task.LocationTask;
import dev.carb.frontierquests.api.task.RequirementsTask;
import dev.carb.frontierquests.api.task.TriggerTask;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

public final class ActiveTasks {
    public record Entry(UUID owner, Quest quest, int task) {
        public TaskDef def() {
            return quest.tasks().get(task).def();
        }
    }

    public record Start(Quest quest, double chance) {}

    public record EventStart(Quest quest, TaskDef def, double chance) {}

    public record Drop(UUID owner, Quest quest, QuestDrop def) {}

    private record Spot(Entry entry, Area area) {}

    private static final int MAX_CHUNKS_PER_AREA = 256;

    private final MinecraftServer server;
    private final QuestBook book;
    private final Map<TaskType<?>, Map<UUID, List<Entry>>> byType = new HashMap<>();
    private final Map<ResourceLocation, List<Entry>> byCounter = new HashMap<>();
    private final Map<UUID, List<Entry>> handOvers = new HashMap<>();
    private final Map<ResourceKey<Level>, Locations> locations = new HashMap<>();
    private final List<Start> joinStarts = new ArrayList<>();
    private final Map<ResourceLocation, List<Start>> triggerStarts = new HashMap<>();
    private final List<Start> requirementStarts = new ArrayList<>();
    private final Map<String, List<Start>> requirementStartsByRequired = new HashMap<>();
    private final Map<TaskType<?>, List<EventStart>> eventStarts = new HashMap<>();
    private final Map<EntityType<?>, List<EventStart>> killStarts = new HashMap<>();
    private final Map<UUID, List<Drop>> activeDrops = new HashMap<>();
    private final Map<EntityType<?>, List<Drop>> dropsByEntity = new HashMap<>();

    private static final class Locations {
        final Long2ObjectOpenHashMap<List<Spot>> chunks = new Long2ObjectOpenHashMap<>();
        List<Spot> wide = List.of();
    }

    ActiveTasks(MinecraftServer server, QuestBook book) {
        this.server = server;
        this.book = book;
        for (Quest quest : book.withStart())
            for (StartTrigger trigger : quest.start()) {
                eventStarts.computeIfAbsent(trigger.def().type(), k -> new ArrayList<>())
                        .add(new EventStart(quest, trigger.def(), trigger.chance()));
                if (trigger.def() instanceof JoinTask)
                    joinStarts.add(new Start(quest, trigger.chance()));
                else if (trigger.def() instanceof TriggerTask t)
                    triggerStarts.computeIfAbsent(t.id(), k -> new ArrayList<>()).add(new Start(quest, trigger.chance()));
                else if (trigger.def() instanceof RequirementsTask)
                    addRequirementStart(new Start(quest, trigger.chance()));
            }
        QuestProgress.get(server).forEachActive((owner, id, state) -> {
            Quest quest = book.quest(id);
            if (quest != null)
                add(owner, quest);
        });
    }

    private void addRequirementStart(Start start) {
        requirementStarts.add(start);
        List<String> named = new ArrayList<>(start.quest().requires());
        named.addAll(start.quest().requiresAny());
        for (String id : named) {
            try {
                List<Start> list = requirementStartsByRequired.computeIfAbsent(Requirement.parse(id).questId(), k -> new ArrayList<>());
                if (!list.contains(start))
                    list.add(start);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    boolean isFor(MinecraftServer server, QuestBook book) {
        return this.server == server && this.book == book;
    }

    public boolean has(TaskType<?> type) {
        return byType.containsKey(type);
    }

    public List<Entry> entries(TaskType<?> type, UUID owner) {
        Map<UUID, List<Entry>> owners = byType.get(type);
        if (owners == null)
            return List.of();
        return owners.getOrDefault(owner, List.of());
    }

    public List<Entry> all(TaskType<?> type) {
        Map<UUID, List<Entry>> owners = byType.get(type);
        if (owners == null)
            return List.of();
        List<Entry> out = new ArrayList<>();
        owners.values().forEach(out::addAll);
        return out;
    }

    public List<Entry> handOvers(UUID owner) {
        return handOvers.getOrDefault(owner, List.of());
    }

    public List<Entry> counterEntries(ResourceLocation id) {
        return byCounter.getOrDefault(id, List.of());
    }

    public boolean hasLocations() {
        return !locations.isEmpty();
    }

    public List<Start> joinStarts() {
        return joinStarts;
    }

    public List<Start> requirementStarts() {
        return requirementStarts;
    }

    public List<Start> requirementStarts(String requiredQuest) {
        return requirementStartsByRequired.getOrDefault(requiredQuest, List.of());
    }

    public List<Start> triggerStarts(ResourceLocation id) {
        return triggerStarts.getOrDefault(id, List.of());
    }

    public List<EventStart> starts(TaskType<?> type) {
        return eventStarts.getOrDefault(type, List.of());
    }

    public List<EventStart> killStarts(EntityType<?> type) {
        return killStarts.computeIfAbsent(type, key -> starts(KillTask.TYPE).stream()
                .filter(s -> ((KillTask) s.def()).entity().matches(key.builtInRegistryHolder())).toList());
    }

    public List<Drop> drops(EntityType<?> type) {
        return dropsByEntity.computeIfAbsent(type, key -> activeDrops.values().stream().flatMap(List::stream)
                .filter(d -> d.def().entity().matches(key.builtInRegistryHolder())).toList());
    }

    public void locationsAt(ResourceKey<Level> dimension, BlockPos pos, LocationVisitor visitor) {
        Locations dim = locations.get(dimension);
        if (dim == null)
            return;
        List<Spot> here = dim.chunks.get(ChunkPos.asLong(pos));
        if (here != null)
            for (Spot spot : here)
                if (spot.area.contains(pos))
                    visitor.visit(spot.entry);
        for (Spot spot : dim.wide)
            if (spot.area.contains(pos))
                visitor.visit(spot.entry);
    }

    public boolean mayHaveLocation(ResourceKey<Level> dimension, BlockPos pos) {
        Locations dim = locations.get(dimension);
        return dim != null && (!dim.wide.isEmpty() || dim.chunks.containsKey(ChunkPos.asLong(pos)));
    }

    @FunctionalInterface
    public interface LocationVisitor {
        void visit(Entry entry);
    }

    void add(UUID owner, Quest quest) {
        remove(owner, quest);
        if (!quest.drops().isEmpty()) {
            List<Drop> drops = new ArrayList<>(activeDrops.getOrDefault(owner, List.of()));
            for (QuestDrop drop : quest.drops())
                drops.add(new Drop(owner, quest, drop));
            activeDrops.put(owner, List.copyOf(drops));
            dropsByEntity.clear();
        }
        List<Task> tasks = quest.tasks();
        for (int i = 0; i < tasks.size(); i++) {
            if (Delivery.isDeliverable(quest, i)) {
                if (tasks.get(i).def() instanceof DeliveryTask d && d.giver().isPresent())
                    handOvers.merge(owner, List.of(new Entry(owner, quest, i)), ActiveTasks::append);
                continue;
            }
            TaskDef def = tasks.get(i).def();
            Entry entry = new Entry(owner, quest, i);
            byType.computeIfAbsent(def.type(), k -> new HashMap<>()).merge(owner, List.of(entry), ActiveTasks::append);
            if (def instanceof LocationTask loc)
                addLocation(new Spot(entry, loc.area()), loc);
            else if (def instanceof CounterTask counter)
                byCounter.merge(counter.id(), List.of(entry), ActiveTasks::append);
        }
    }

    private static <T> List<T> append(List<T> list, List<T> more) {
        List<T> out = new ArrayList<>(list);
        out.addAll(more);
        return List.copyOf(out);
    }

    void remove(UUID owner, Quest quest) {
        List<Drop> drops = activeDrops.get(owner);
        if (drops != null) {
            List<Drop> kept = drops.stream().filter(d -> !d.quest().id().equals(quest.id())).toList();
            if (kept.isEmpty()) activeDrops.remove(owner);
            else activeDrops.put(owner, kept);
            dropsByEntity.clear();
        }
        List<Entry> handed = handOvers.get(owner);
        if (handed != null) {
            List<Entry> kept = handed.stream().filter(e -> !e.quest.id().equals(quest.id())).toList();
            if (kept.isEmpty()) handOvers.remove(owner);
            else if (kept.size() != handed.size()) handOvers.put(owner, kept);
        }
        for (Task task : quest.tasks()) {
            TaskType<?> type = task.def().type();
            if (task.def() instanceof LocationTask loc)
                removeLocation(owner, quest, loc);
            else if (task.def() instanceof CounterTask counter)
                removeCounter(owner, quest, counter);
            Map<UUID, List<Entry>> owners = byType.get(type);
            if (owners == null)
                continue;
            List<Entry> list = owners.get(owner);
            if (list == null)
                continue;
            List<Entry> kept = list.stream().filter(e -> !e.quest.id().equals(quest.id())).toList();
            if (kept.isEmpty()) {
                owners.remove(owner);
                if (owners.isEmpty())
                    byType.remove(type);
            } else if (kept.size() != list.size()) {
                owners.put(owner, kept);
            }
        }
    }

    private void removeCounter(UUID owner, Quest quest, CounterTask counter) {
        List<Entry> list = byCounter.get(counter.id());
        if (list == null)
            return;
        List<Entry> kept = list.stream().filter(e -> !(e.owner.equals(owner) && e.quest.id().equals(quest.id()))).toList();
        if (kept.isEmpty())
            byCounter.remove(counter.id());
        else if (kept.size() != list.size())
            byCounter.put(counter.id(), kept);
    }

    private void addLocation(Spot spot, LocationTask loc) {
        Locations dim = locations.computeIfAbsent(loc.dimension(), k -> new Locations());
        Area a = spot.area;
        int x0 = a.min().getX() >> 4, x1 = a.max().getX() >> 4, z0 = a.min().getZ() >> 4, z1 = a.max().getZ() >> 4;
        if ((long) (x1 - x0 + 1) * (z1 - z0 + 1) > MAX_CHUNKS_PER_AREA) {
            List<Spot> wide = new ArrayList<>(dim.wide);
            wide.add(spot);
            dim.wide = List.copyOf(wide);
            return;
        }
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                dim.chunks.merge(ChunkPos.asLong(x, z), List.of(spot), ActiveTasks::append);
    }

    private void removeLocation(UUID owner, Quest quest, LocationTask loc) {
        Locations dim = locations.get(loc.dimension());
        if (dim == null)
            return;
        Predicate<Spot> ours = s -> s.entry.owner.equals(owner) && s.entry.quest.id().equals(quest.id());
        dim.wide = dim.wide.stream().filter(ours.negate()).toList();
        Area a = loc.area();
        int x0 = a.min().getX() >> 4, x1 = a.max().getX() >> 4, z0 = a.min().getZ() >> 4, z1 = a.max().getZ() >> 4;
        if ((long) (x1 - x0 + 1) * (z1 - z0 + 1) <= MAX_CHUNKS_PER_AREA)
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) {
                    long key = ChunkPos.asLong(x, z);
                    List<Spot> list = dim.chunks.get(key);
                    if (list == null)
                        continue;
                    List<Spot> kept = list.stream().filter(ours.negate()).toList();
                    if (kept.isEmpty())
                        dim.chunks.remove(key);
                    else
                        dim.chunks.put(key, kept);
                }
        if (dim.chunks.isEmpty() && dim.wide.isEmpty())
            locations.remove(loc.dimension());
    }

    public int count(TaskType<?> type) {
        Map<UUID, List<Entry>> owners = byType.get(type);
        return owners == null ? 0 : owners.values().stream().mapToInt(List::size).sum();
    }
}
