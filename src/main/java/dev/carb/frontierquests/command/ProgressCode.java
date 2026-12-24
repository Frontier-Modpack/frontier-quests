package dev.carb.frontierquests.command;

import dev.carb.frontierquests.progress.QuestState;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import org.jetbrains.annotations.Nullable;
import net.minecraft.server.level.ServerPlayer;

public final class ProgressCode {
    public static final String PREFIX = "FQ1";
    public static final int LOCKED = 0, OFFERED = 1, ACTIVE = 2, DONE = 3;
    private static final int MAX_STEP = 255;

    private ProgressCode() {}

    public record Entry(int state, int step) {
        public static final Entry NONE = new Entry(LOCKED, 0);
    }

    public record Decoded(String name, long day, Map<String, Entry> entries) {}

    public static List<String> sortedIds() {
        List<String> ids = new ArrayList<>();
        for (Quest quest : Quests.book().quests())
            ids.add(quest.id());
        ids.sort(null);
        return ids;
    }

    public static String fingerprint(Collection<String> ids) {
        List<String> sorted = new ArrayList<>(ids);
        sorted.sort(null);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(String.join("\n", sorted).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 4);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String of(ServerPlayer player, long day) {
        Map<String, Entry> entries = new HashMap<>();
        for (Quest quest : Quests.book().quests())
            entries.put(quest.id(), entry(player, quest));
        return encode(entries.keySet(), id -> entries.getOrDefault(id, Entry.NONE), player.getGameProfile().getName(), day);
    }

    private static Entry entry(ServerPlayer player, Quest quest) {
        QuestStatus status = QuestStates.status(player, quest);
        if (status == QuestStatus.ACTIVE) {
            int step = QuestStates.currentTask(player.server, player.getUUID(), quest);
            return new Entry(ACTIVE, Math.min(MAX_STEP, step < 0 ? quest.tasks().size() : step));
        }
        QuestState state = QuestStates.state(player, quest);
        if (status == QuestStatus.COMPLETED || state != null && state.completions() > 0)
            return new Entry(DONE, 0);
        return status == QuestStatus.OFFERED ? new Entry(OFFERED, 0) : Entry.NONE;
    }

    public static String encode(Collection<String> ids, Function<String, Entry> entryOf, String name, long day) {
        List<String> sorted = new ArrayList<>(ids);
        sorted.sort(null);
        byte[] states = new byte[(sorted.size() + 3) / 4];
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        ByteArrayOutputStream steps = new ByteArrayOutputStream();
        for (int i = 0; i < sorted.size(); i++) {
            Entry entry = entryOf.apply(sorted.get(i));
            states[i >> 2] |= (byte) (entry.state() << ((i & 3) * 2));
            if (entry.state() == ACTIVE)
                steps.write(Math.max(0, Math.min(MAX_STEP, entry.step())));
        }
        payload.writeBytes(states);
        payload.writeBytes(steps.toByteArray());
        writeVarint(payload, day);
        byte[] bytes = name.getBytes(StandardCharsets.UTF_8);
        writeVarint(payload, bytes.length);
        payload.writeBytes(bytes);
        return PREFIX + "-" + fingerprint(sorted) + "-"
                + Base64.getUrlEncoder().withoutPadding().encodeToString(deflate(payload.toByteArray()));
    }

    @Nullable
    public static Decoded decode(String code, Collection<String> ids) {
        List<String> sorted = new ArrayList<>(ids);
        sorted.sort(null);
        String[] parts = code.strip().split("-", 3);
        if (parts.length != 3 || !parts[0].equals(PREFIX) || !parts[1].equals(fingerprint(sorted)))
            return null;
        try {
            byte[] b = inflate(Base64.getUrlDecoder().decode(parts[2]));
            int[] at = {(sorted.size() + 3) / 4};
            if (b.length < at[0])
                return null;
            int[] states = new int[sorted.size()];
            for (int i = 0; i < states.length; i++)
                states[i] = (b[i >> 2] >> ((i & 3) * 2)) & 3;
            Map<String, Entry> entries = new HashMap<>();
            for (int i = 0; i < states.length; i++)
                entries.put(sorted.get(i), new Entry(states[i], states[i] == ACTIVE ? b[at[0]++] & 0xFF : 0));
            long day = readVarint(b, at);
            int length = (int) readVarint(b, at);
            if (length < 0 || at[0] + length > b.length)
                return null;
            return new Decoded(new String(b, at[0], length, StandardCharsets.UTF_8), day, entries);
        } catch (IllegalArgumentException | IndexOutOfBoundsException | IOException e) {
            return null;
        }
    }

    private static void writeVarint(ByteArrayOutputStream out, long value) {
        while (value >= 0x80) {
            out.write((int) (value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write((int) value);
    }

    private static long readVarint(byte[] b, int[] at) {
        long value = 0;
        for (int shift = 0; shift < 63; shift += 7) {
            int next = b[at[0]++] & 0xFF;
            value |= (long) (next & 0x7F) << shift;
            if ((next & 0x80) == 0)
                return value;
        }
        throw new IllegalArgumentException("varint too long");
    }

    private static byte[] deflate(byte[] data) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DeflaterOutputStream stream = new DeflaterOutputStream(out, deflater)) {
            stream.write(data);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            deflater.end();
        }
        return out.toByteArray();
    }

    private static byte[] inflate(byte[] data) throws IOException {
        Inflater inflater = new Inflater(true);
        try (InflaterInputStream stream = new InflaterInputStream(new java.io.ByteArrayInputStream(data), inflater)) {
            return stream.readAllBytes();
        } finally {
            inflater.end();
        }
    }
}
