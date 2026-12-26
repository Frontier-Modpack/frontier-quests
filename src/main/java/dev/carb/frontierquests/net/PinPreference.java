package dev.carb.frontierquests.net;

import dev.carb.frontierquests.FrontierQuests;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client → server: whether every accepted quest pins itself ({@code pinEveryQuest}) or only the main ones. */
public record PinPreference(boolean every) implements CustomPacketPayload {
    public static final Type<PinPreference> TYPE = new Type<>(FrontierQuests.id("pin_preference"));
    public static final StreamCodec<ByteBuf, PinPreference> CODEC =
            ByteBufCodecs.BOOL.map(PinPreference::new, PinPreference::every);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
