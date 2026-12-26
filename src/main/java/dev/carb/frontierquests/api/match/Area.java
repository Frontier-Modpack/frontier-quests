package dev.carb.frontierquests.api.match;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * A box of blocks, corners included. In JSON {@code "from": [x,y,z], "to": [x,y,z]} (any two opposite
 * corners) or {@code "pos": [x,y,z], "radius": 3}, a cube around a block; always written back as from/to.
 */
public record Area(BlockPos min, BlockPos max) {
    private static final MapCodec<Area> FROM_TO = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockPos.CODEC.fieldOf("from").forGetter(Area::min),
            BlockPos.CODEC.fieldOf("to").forGetter(Area::max)
    ).apply(i, Area::of));

    // only read: an Area is always written as from/to, so these getters never run
    private static final MapCodec<Area> POS_RADIUS = RecordCodecBuilder.mapCodec(i -> i.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(Area::min),
            Codec.intRange(0, 512).optionalFieldOf("radius", 3).forGetter(a -> 3)
    ).apply(i, Area::around));

    public static final MapCodec<Area> MAP_CODEC = Codec.mapEither(FROM_TO, POS_RADIUS).xmap(
            e -> e.map(a -> a, a -> a), Either::left);

    public static Area of(BlockPos a, BlockPos b) {
        return new Area(new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())),
                new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ())));
    }

    public static Area around(BlockPos center, int radius) {
        return new Area(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius));
    }

    public boolean contains(BlockPos pos) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX() && pos.getY() >= min.getY() && pos.getY() <= max.getY()
                && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }

    public AABB toAabb() {
        return new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
    }
}
