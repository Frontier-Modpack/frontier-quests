package dev.carb.frontierquests.api.view;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record AlbumView(List<Page> pages) {
    public static final AlbumView NONE = new AlbumView(List.of());

    public AlbumView {
        pages = List.copyOf(pages);
    }

    @org.jetbrains.annotations.Nullable
    public Page page(String id) {
        for (Page page : pages)
            if (page.id().equals(id))
                return page;
        return null;
    }

    @org.jetbrains.annotations.Nullable
    public Page pageWithPiece(String id) {
        for (Page page : pages)
            if (page.pieces().contains(id))
                return page;
        return null;
    }

    public record Page(String id, String giver, List<String> pieces, boolean full, boolean shown, List<String> facts,
                       List<String> icons, List<String> hints) {
        private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> STRINGS =
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(256));
        public static final StreamCodec<RegistryFriendlyByteBuf, Page> CODEC = StreamCodec.of(
                (buf, page) -> {
                    ByteBufCodecs.STRING_UTF8.encode(buf, page.id());
                    ByteBufCodecs.STRING_UTF8.encode(buf, page.giver());
                    STRINGS.encode(buf, page.pieces());
                    buf.writeBoolean(page.full());
                    buf.writeBoolean(page.shown());
                    STRINGS.encode(buf, page.facts());
                    STRINGS.encode(buf, page.icons());
                    STRINGS.encode(buf, page.hints());
                },
                buf -> new Page(ByteBufCodecs.STRING_UTF8.decode(buf), ByteBufCodecs.STRING_UTF8.decode(buf),
                        STRINGS.decode(buf), buf.readBoolean(), buf.readBoolean(), STRINGS.decode(buf), STRINGS.decode(buf),
                        STRINGS.decode(buf)));

        public Page {
            pieces = List.copyOf(pieces);
            facts = List.copyOf(facts);
            icons = List.copyOf(icons);
            hints = List.copyOf(hints);
        }

        public Page(String id, String giver, List<String> pieces, boolean full, boolean shown) {
            this(id, giver, pieces, full, shown, java.util.Collections.nCopies(pieces.size(), ""),
                    java.util.Collections.nCopies(pieces.size(), ""), java.util.Collections.nCopies(pieces.size(), ""));
        }

        public String icon(String piece) {
            int i = pieces.indexOf(piece);
            return i >= 0 && i < icons.size() ? icons.get(i) : "";
        }

        public String hint(String piece) {
            int i = pieces.indexOf(piece);
            return i >= 0 && i < hints.size() ? hints.get(i) : "";
        }

        public String fact(String piece) {
            int i = pieces.indexOf(piece);
            return i >= 0 && i < facts.size() ? facts.get(i) : "";
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, AlbumView> CODEC = StreamCodec.composite(
            Page.CODEC.apply(ByteBufCodecs.list(256)), AlbumView::pages, AlbumView::new);
}
