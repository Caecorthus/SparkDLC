package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Server to client: the full editing state of one map, pushed when a session opens and after every change any
 * collaborator makes. {@code baseline} is the published template's configuration, {@code draft} the shared draft
 * merged over it and {@code revision} the draft's monotonically increasing configuration revision the CAS write
 * expects. {@code editors} are the display names of everyone sharing the session. {@code lobbyVariables} is the
 * shared overworld's {@code MapVariables} in its flat form, the public ready area among it; it is absent for a
 * client whose server has no overworld (never in practice).
 * 服务端到客户端：一张地图的完整编辑状态，会话打开时以及任何协作者造成每次变更后推送。{@code baseline} 是已发布模板的配置，
 * {@code draft} 是合并其上的共享草稿，{@code revision} 是草稿配置单调递增的修订号，即 CAS 写入所期望的值。{@code editors} 是共享
 * 会话的每个人的显示名。{@code lobbyVariables} 是共享主世界的 {@code MapVariables} 扁平形态，公共准备区在其中；服务端没有主世界时
 * 缺失（实际不会发生）。
 */
public record MapEditStateS2CPacket(
        Identifier mapId,
        String displayName,
        NbtCompound baseline,
        NbtCompound draft,
        long revision,
        List<String> editors,
        NbtCompound lobbyVariables,
        boolean publishing,
        @org.jetbrains.annotations.Nullable String error,
        boolean simulating,
        boolean closing
) implements CustomPayload {
    public MapEditStateS2CPacket(Identifier mapId, String displayName, NbtCompound baseline, NbtCompound draft,
            long revision, List<String> editors, NbtCompound lobbyVariables, boolean publishing) {
        this(mapId, displayName, baseline, draft, revision, editors, lobbyVariables, publishing, null, false, false);
    }

    public MapEditStateS2CPacket(Identifier mapId, String displayName, NbtCompound baseline, NbtCompound draft,
            long revision, List<String> editors, NbtCompound lobbyVariables, boolean publishing,
            @org.jetbrains.annotations.Nullable String error) {
        this(mapId, displayName, baseline, draft, revision, editors, lobbyVariables, publishing, error, false, false);
    }

    public static MapEditStateS2CPacket failed(Identifier mapId, String error) {
        return new MapEditStateS2CPacket(mapId, mapId.toString(), new NbtCompound(), new NbtCompound(),
                0, List.of(), null, false, error.substring(0, Math.min(1024, error.length())));
    }

    private static final int MAX_EDITORS = 64;
    private static final int MAX_NAME_LENGTH = 64;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_state");
    public static final Id<MapEditStateS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditStateS2CPacket> CODEC =
            PacketCodec.of(MapEditStateS2CPacket::write, MapEditStateS2CPacket::read);

    public MapEditStateS2CPacket {
        baseline = baseline.copy();
        draft = draft.copy();
        lobbyVariables = lobbyVariables == null ? null : lobbyVariables.copy();
        editors = List.copyOf(editors);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(mapId);
        buf.writeString(displayName, MAX_NAME_LENGTH * 4);
        MapEditNbtCodec.writeNbt(buf, baseline);
        MapEditNbtCodec.writeNbt(buf, draft);
        buf.writeLong(revision);
        buf.writeVarInt(editors.size());
        for (String editor : editors) {
            buf.writeString(editor, MAX_NAME_LENGTH);
        }
        MapEditNbtCodec.writeOptionalNbt(buf, lobbyVariables);
        buf.writeBoolean(publishing);
        buf.writeBoolean(error != null);
        if (error != null) buf.writeString(error, 1024);
        buf.writeBoolean(simulating);
        buf.writeBoolean(closing);
    }

    private static MapEditStateS2CPacket read(PacketByteBuf buf) {
        Identifier mapId = buf.readIdentifier();
        String displayName = buf.readString(MAX_NAME_LENGTH * 4);
        NbtCompound baseline = MapEditNbtCodec.readNbt(buf);
        NbtCompound draft = MapEditNbtCodec.readNbt(buf);
        long revision = buf.readLong();
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_EDITORS) {
            throw new IllegalArgumentException("map edit editor list is too large");
        }
        List<String> editors = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            editors.add(buf.readString(MAX_NAME_LENGTH));
        }
        NbtCompound lobbyVariables = MapEditNbtCodec.readOptionalNbt(buf);
        boolean publishing = buf.readBoolean();
        String error = buf.readBoolean() ? buf.readString(1024) : null;
        return new MapEditStateS2CPacket(mapId, displayName, baseline, draft, revision, editors, lobbyVariables, publishing, error,
                buf.readBoolean(), buf.readBoolean());
    }
}
