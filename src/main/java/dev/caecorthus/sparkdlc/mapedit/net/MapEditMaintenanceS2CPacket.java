package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Map maintenance result downstream. The {@code info} compound is the frozen UI contract:
 * {@code state} is one of {@code idle|scanning|queued|done|blocked|failed}, {@code message} a
 * human-readable string, {@code bytes} the reclaimable payload size, {@code reasons} a string
 * list (blocking reasons first, advisory notes after), an optional {@code scan} compound with the
 * {@code scanned|imported|failed|queued} tallies, and {@code sourceRetired} the durable flag.
 * The server echoes {@code requestId} and {@code operation} to keep late responses out of newer batches.
 * 地图维护结果下行。{@code info} 复合标签是冻结的 UI 契约：state 为 idle/scanning/queued/done/blocked/failed
 * 之一，message 可读说明，bytes 可回收载荷字节数，reasons 字符串列表（阻止原因在前、提示在后），
 * 可选 scan 复合含 scanned/imported/failed/queued 计数，sourceRetired 为持久标记。
 */
public record MapEditMaintenanceS2CPacket(Identifier mapId, NbtCompound info) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_maintenance_result");
    public static final Id<MapEditMaintenanceS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditMaintenanceS2CPacket> CODEC =
            PacketCodec.of(MapEditMaintenanceS2CPacket::write, MapEditMaintenanceS2CPacket::read);

    public MapEditMaintenanceS2CPacket {
        info = info.copy();
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }

    private void write(PacketByteBuf buf) {
        buf.writeIdentifier(mapId);
        buf.writeNbt(info);
    }

    private static MapEditMaintenanceS2CPacket read(PacketByteBuf buf) {
        Identifier mapId = buf.readIdentifier();
        if (!(buf.readNbt(NbtSizeTracker.of(512 * 1024L)) instanceof NbtCompound info)) {
            throw new IllegalArgumentException("map maintenance payload missing");
        }
        return new MapEditMaintenanceS2CPacket(mapId, info);
    }
}
