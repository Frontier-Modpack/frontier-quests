package dev.carb.frontierquests.api.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class Codecs {
    private static final Pattern QUEST_ID = Pattern.compile("[a-z0-9_./-]+");

    public static final Codec<String> QUEST_ID_CODEC = Codec.STRING.validate(s ->
            QUEST_ID.matcher(s).matches() ? DataResult.success(s)
                    : DataResult.error(() -> "Not a valid quest id (use a-z 0-9 _ . / -): '" + s + "'"));

    public static final Codec<Integer> COUNT = Codec.intRange(1, Integer.MAX_VALUE);

    public static final MapCodec<Optional<Optional<String>>> GIVER = new MapCodec<>() {
        private static final String KEY = "giver";

        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.of(ops.createString(KEY));
        }

        @Override
        public <T> DataResult<Optional<Optional<String>>> decode(DynamicOps<T> ops, MapLike<T> input) {
            T value = input.get(KEY);
            if (value != null)
                return ops.getStringValue(value).map(s -> Optional.of(Optional.of(s)));
            boolean explicitNull = input.entries().anyMatch(e -> ops.getStringValue(e.getFirst()).result().filter(KEY::equals).isPresent());
            return DataResult.success(explicitNull ? Optional.of(Optional.empty()) : Optional.empty());
        }

        @Override
        public <T> RecordBuilder<T> encode(Optional<Optional<String>> giver, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            return giver.map(g -> prefix.add(KEY, g.map(ops::createString).orElseGet(ops::empty))).orElse(prefix);
        }
    };

    private Codecs() {}
}
