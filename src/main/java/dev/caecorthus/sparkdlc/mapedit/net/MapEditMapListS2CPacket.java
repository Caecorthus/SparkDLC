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
 * 服务端到客户端：管理员可编辑的地图列表，附当前共享每张地图编辑会话的编辑者名字（列表本身即可看出协作正在哪里发生）。
 * 应请求发送，以及编辑界面打开期间成员变化时发送。
 */
public record MapEditMapListS2CPacket(List<Entry> maps) implements CustomPayload {
    private static final int MAX_MAPS = 256;
    private static final int MAX_NAME_LENGTH = 256;
    private static final int MAX_EDITORS = 64;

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
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeVarInt(maps.size());
        for (Entry entry : maps) {
            buf.writeIdentifier(entry.mapId());
            buf.writeString(entry.displayName(), MAX_NAME_LENGTH);
            buf.writeVarInt(entry.editors().size());
            for (String editor : entry.editors()) {
                buf.writeString(editor, MAX_NAME_LENGTH);
            }
            MapEditNbtCodec.writeNbt(buf, entry.info());
        }
    }

    private static MapEditMapListS2CPacket read(PacketByteBuf buf) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_MAPS) {
            throw new IllegalArgumentException("map edit map list is too large");
        }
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
        return new MapEditMapListS2CPacket(maps);
    }
}
