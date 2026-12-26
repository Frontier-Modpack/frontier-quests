package dev.carb.frontierquests.api.view;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The Album of a player's journal: the pages he has opened, in book order. Each page
 * is the quest that collects (its id, a page in the journal) with its pieces (their ids: the found ones are pages of
 * their own, the missing ones greyed with the label that says where they are found), the giver who keeps it, whether
 * every place is filled and waits to be shown to him, and whether it was shown (the prize taken).
 */
public record AlbumView(List<Page> pages) {
    public static final AlbumView NONE = new AlbumView(List.of());

    public AlbumView {
        pages = List.copyOf(pages);
    }

    /** The page of this collector, or null. */
    @org.jetbrains.annotations.Nullable
    public Page page(String id) {
        for (Page page : pages)
            if (page.id().equals(id))
                return page;
        return null;
    }

    /** The page this quest is a piece of, or null. */
    @org.jetbrains.annotations.Nullable
    public Page pageWithPiece(String id) {
        for (Page page : pages)
            if (page.pieces().contains(id))
                return page;
        return null;
    }

    /**
     * One page: the collector's id, the giver who keeps it ("" when none), its pieces, {@code full}: every place filled
     * and the prize not yet taken (show the album to the giver), {@code shown}: the prize was taken. {@code facts}, one per
     * piece in the same order: the English of the curiosity the giver tells about a piece on the shelf (the quest's
     * {@code fact}), "" for a piece not yet on the shelf or without one; the client translates it by the piece's key.
     * {@code icons}, one per piece: the item id of its icon ("" when none), drawn greyed in the cell of a
     * missing piece. {@code hints}, one per piece: the English of
     * where the giver says to look for a piece still missing, "" for a piece
     * found or without one; translated by the piece's key like the facts.
     */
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

        /** Without curiosities, icons or hints. */
        public Page(String id, String giver, List<String> pieces, boolean full, boolean shown) {
            this(id, giver, pieces, full, shown, java.util.Collections.nCopies(pieces.size(), ""),
                    java.util.Collections.nCopies(pieces.size(), ""), java.util.Collections.nCopies(pieces.size(), ""));
        }

        /** The item id of this piece's icon, "" when it has none. */
        public String icon(String piece) {
            int i = pieces.indexOf(piece);
            return i >= 0 && i < icons.size() ? icons.get(i) : "";
        }

        /** The English of where to look for this piece, "" when it is found or has none. */
        public String hint(String piece) {
            int i = pieces.indexOf(piece);
            return i >= 0 && i < hints.size() ? hints.get(i) : "";
        }

        /** The English of the curiosity about this piece, "" when it is not on the shelf or has none. */
        public String fact(String piece) {
            int i = pieces.indexOf(piece);
            return i >= 0 && i < facts.size() ? facts.get(i) : "";
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, AlbumView> CODEC = StreamCodec.composite(
            Page.CODEC.apply(ByteBufCodecs.list(256)), AlbumView::pages, AlbumView::new);
}
