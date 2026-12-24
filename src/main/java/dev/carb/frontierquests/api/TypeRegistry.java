package dev.carb.frontierquests.api;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.ResourceLocationException;
import net.minecraft.resources.ResourceLocation;

public final class TypeRegistry<T> {
    private final String kind;
    private final String defaultNamespace;
    private final Function<T, ResourceLocation> idOf;
    private final Map<ResourceLocation, T> types = new ConcurrentHashMap<>();
    private final Codec<T> codec;
    private volatile boolean frozen;

    public TypeRegistry(String kind, String defaultNamespace, Function<T, ResourceLocation> idOf) {
        this.kind = kind;
        this.defaultNamespace = defaultNamespace;
        this.idOf = idOf;
        Codec<ResourceLocation> idCodec = Codec.STRING.comapFlatMap(s -> {
            try {
                return DataResult.success(s.indexOf(':') >= 0 ? ResourceLocation.parse(s)
                        : ResourceLocation.fromNamespaceAndPath(defaultNamespace, s));
            } catch (ResourceLocationException e) {
                return DataResult.error(() -> "Not a valid " + kind + " type id: '" + s + "'");
            }
        }, id -> id.getNamespace().equals(defaultNamespace) ? id.getPath() : id.toString());
        this.codec = idCodec.flatXmap(id -> {
            T type = types.get(id);
            return type != null ? DataResult.success(type)
                    : DataResult.error(() -> "Unknown " + kind + " type '" + id + "' (known: " + ids() + ")");
        }, type -> DataResult.success(idOf.apply(type)));
    }

    public void register(T type) {
        ResourceLocation id = idOf.apply(type);
        if (frozen)
            throw new IllegalStateException("The " + kind + " type " + id + " was registered too late: register in the mod constructor or common setup");
        if (types.putIfAbsent(id, type) != null)
            throw new IllegalStateException("Duplicate " + kind + " type " + id);
    }

    public void freeze() {
        frozen = true;
    }

    public boolean isFrozen() {
        return frozen;
    }

    public T get(ResourceLocation id) {
        return types.get(id);
    }

    public Collection<T> all() {
        return types.values();
    }

    public List<ResourceLocation> ids() {
        return types.keySet().stream().sorted().toList();
    }

    public Codec<T> codec() {
        return codec;
    }
}
