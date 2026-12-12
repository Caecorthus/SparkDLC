package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Client to server: stage or explicitly save the editor's working copy into the shared draft. {@code save=false}
 * stages changes into the live shared session only; {@code save=true} commits the session snapshot to durable storage.
 * {@code baseTag} is the draft tree the working copy started from (what the client last received), {@code config} the working copy itself. The server
 * reads the current draft, merges the editor-owned fields three ways — a field the user changed relative to
 * {@code baseTag} keeps the user's value, everything else follows the current draft — and writes it back under the
 * CAS revision, retrying on the rare same-tick race. {@code lobbyVariables}, when present, is the flat overworld
 * {@code MapVariables} with a changed ready area; the server copies only the ready area out of it.
 * 客户端到服务端：把编辑者的工作副本保存进共享草稿。{@code baseTag} 是工作副本所基于的草稿树（客户端最近一次收到的），
 * {@code config} 是工作副本本身。服务端读取当前草稿，把编辑器负责的字段做三路合并——用户相对 {@code baseTag} 改过的字段保留
 * 用户的值，其余跟随当前草稿——并在 CAS 修订号下写回，罕见的同 tick 竞争时重试。{@code lobbyVariables} 存在时是扁平的主世界
 * {@code MapVariables}（准备区有改动）；服务端只从中复制准备区。
 */
public record MapEditApplyC2SPacket(@Nullable Identifier mapId, @Nullable NbtCompound baseTag,
                                    @Nullable NbtCompound config, @Nullable NbtCompound lobbyVariables, boolean save, long requestId)
        implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_apply");
    public static final Id<MapEditApplyC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditApplyC2SPacket> CODEC =
            PacketCodec.of(MapEditApplyC2SPacket::write, MapEditApplyC2SPacket::read);

    public MapEditApplyC2SPacket(@Nullable Identifier mapId, @Nullable NbtCompound baseTag,
                                 @Nullable NbtCompound config, @Nullable NbtCompound lobbyVariables) {
        this(mapId, baseTag, config, lobbyVariables, true);
    }

    public MapEditApplyC2SPacket(@Nullable Identifier mapId, @Nullable NbtCompound baseTag,
                                 @Nullable NbtCompound config, @Nullable NbtCompound lobbyVariables, boolean save) {
        this(mapId, baseTag, config, lobbyVariables, save, 0L);
    }

    public MapEditApplyC2SPacket {
        baseTag = baseTag == null ? null : baseTag.copy();
        config = config == null ? null : config.copy();
        lobbyVariables = lobbyVariables == null ? null : lobbyVariables.copy();
    }

    /** A lobby-only save: no session fields, just the changed overworld variables. / 纯大厅保存：不含会话字段，只有改过的大世界变量。 */
    public static MapEditApplyC2SPacket lobbyOnly(NbtCompound lobbyVariables) {
        return new MapEditApplyC2SPacket(null, null, null, lobbyVariables, true);
    }

    public static MapEditApplyC2SPacket working(Identifier mapId, NbtCompound baseTag, NbtCompound config) {
        return new MapEditApplyC2SPacket(mapId, baseTag, config, null, false);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeNullable(mapId, PacketByteBuf::writeIdentifier);
        MapEditNbtCodec.writeOptionalNbt(buf, baseTag);
        MapEditNbtCodec.writeOptionalNbt(buf, config);
        MapEditNbtCodec.writeOptionalNbt(buf, lobbyVariables);
        buf.writeBoolean(save);
        if (requestId > 0) buf.writeVarLong(requestId);
    }

    private static MapEditApplyC2SPacket read(PacketByteBuf buf) {
        return new MapEditApplyC2SPacket(
                buf.readNullable(PacketByteBuf::readIdentifier),
                MapEditNbtCodec.readOptionalNbt(buf),
                MapEditNbtCodec.readOptionalNbt(buf),
                MapEditNbtCodec.readOptionalNbt(buf),
                buf.readBoolean(), buf.isReadable() ? buf.readVarLong() : 0L
        );
    }
}
