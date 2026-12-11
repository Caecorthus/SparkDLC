package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the maps an administrator may edit, with the names of the editors currently sharing each map's
 * session (so the list itself shows where collaboration is happening). Sent on request and whenever membership
 * changes while an editor screen is open.
 * <p>
 * The list goes to every online administrator at once, so it must never fail to encode or decode: the writer keeps
 * to the very limits the reader enforces. It writes at most {@link #MAX_MAPS} maps and stops earlier when the
 * payload would pass {@link #MAX_BYTES}, clamps every string to {@link #MAX_NAME_LENGTH} and every editor list to
 * {@link #MAX_EDITORS}, and tells the client how many maps it left out ({@link #omitted}) so the list can say so.
 * 服务端到客户端：管理员可编辑的地图列表，附当前共享每张地图编辑会话的编辑者名字（列表本身即可看出协作正在哪里发生）。
 * 应请求发送，以及编辑界面打开期间成员变化时发送。
 * <p>
 * 列表同时发给每名在线管理员，因此编码与解码都绝不能失败：写入端严格遵守读取端执行的上限。它最多写 {@link #MAX_MAPS} 张地图，
 * 负载将超过 {@link #MAX_BYTES} 时提前停止，把每个字符串截到 {@link #MAX_NAME_LENGTH}、每个编辑者列表截到
 * {@link #MAX_EDITORS}，并告诉客户端省略了多少张（{@link #omitted}），让列表可以如实显示。
 */
public record MapEditMapListS2CPacket(List<Entry> maps, int omitted) implements CustomPayload {
    public static final int MAX_MAPS = 256;
    public static final int MAX_NAME_LENGTH = 256;
    public static final int MAX_EDITORS = 64;
    /** Entry bytes one packet may carry; well inside vanilla's 1 MiB limit for a clientbound custom payload. / 单个包可携带的条目字节数；远在原版客户端方向自定义负载 1 MiB 上限之内。 */
    public static final int MAX_BYTES = 768 * 1024;

    public record Entry(Identifier mapId, String displayName, List<String> editors, net.minecraft.nbt.NbtCompound info) {
        public Entry(Identifier mapId, String displayName, List<String> editors) {
            this(mapId, displayName, editors, new net.minecraft.nbt.NbtCompound());
        }
        public Entry {
            editors = List.copyOf(editors);
            info = info.copy();
        }
        @Override public net.minecraft.nbt.NbtCompound info() { return info.copy(); }
    }

    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_map_list");
    public static final Id<MapEditMapListS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditMapListS2CPacket> CODEC =
            PacketCodec.of(MapEditMapListS2CPacket::write, MapEditMapListS2CPacket::read);

    public MapEditMapListS2CPacket {
        maps = List.copyOf(maps);
        omitted = Math.max(0, omitted);
    }

    /** The whole list as the server knows it; the writer decides what fits. / 服务端所知的完整列表；装得下多少由写入端决定。 */
    public MapEditMapListS2CPacket(List<Entry> maps) {
        this(maps, 0);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        PacketByteBuf entries = new PacketByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            int written = 0;
            for (Entry entry : maps) {
                if (written == MAX_MAPS) {
                    break;
                }
                int mark = entries.writerIndex();
                writeEntry(entries, entry);
                if (entries.writerIndex() > MAX_BYTES) {
                    entries.writerIndex(mark);
                    break;
                }
                written++;
            }
            buf.writeVarInt(written);
            buf.writeVarInt(omitted + maps.size() - written);
            buf.writeBytes(entries);
        } finally {
            entries.release();
        }
    }

    private static void writeEntry(PacketByteBuf buf, Entry entry) {
        buf.writeIdentifier(entry.mapId());
        buf.writeString(clamp(entry.displayName()), MAX_NAME_LENGTH);
        int editors = Math.min(entry.editors().size(), MAX_EDITORS);
        buf.writeVarInt(editors);
        for (int i = 0; i < editors; i++) {
            buf.writeString(clamp(entry.editors().get(i)), MAX_NAME_LENGTH);
        }
        MapEditNbtCodec.writeNbt(buf, entry.info());
    }

    /** At most {@link #MAX_NAME_LENGTH} UTF-16 units, never ending inside a surrogate pair. / 至多 {@link #MAX_NAME_LENGTH} 个 UTF-16 单元，且不在代理对中间截断。 */
    static String clamp(String text) {
        if (text.length() <= MAX_NAME_LENGTH) {
            return text;
        }
        int end = MAX_NAME_LENGTH - 1;
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end) + "\u2026";
    }

    private static MapEditMapListS2CPacket read(PacketByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_MAPS) {
            throw new IllegalArgumentException("map edit map list is too large");
        }
        int omitted = buf.readVarInt();
        List<Entry> maps = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            Identifier mapId = buf.readIdentifier();
            String displayName = buf.readString(MAX_NAME_LENGTH);
            int editorCount = buf.readVarInt();
            if (editorCount < 0 || editorCount > MAX_EDITORS) {
                throw new IllegalArgumentException("map edit editor list is too large");
            }
            List<String> editors = new ArrayList<>(editorCount);
            for (int j = 0; j < editorCount; j++) {
                editors.add(buf.readString(MAX_NAME_LENGTH));
            }
            maps.add(new Entry(mapId, displayName, editors, MapEditNbtCodec.readNbt(buf)));
        }
        return new MapEditMapListS2CPacket(maps, omitted);
    }
}
