package dev.caecorthus.sparkdlc.mapedit.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Map maintenance requests: scan imports, inventory source directories, inspect or clean source files.
 * The request id correlates replies across targets, timeouts and retries.
 * The action constants are part of the protocol the maintenance UI
 * builds against; {@code confirmation} is bounded at the codec level and must be the exact string
 * form of the map id for {@link #SCHEDULE_RETIREMENT} — anything else fails without side effects.
 * For {@link #SCAN} the map id is meaningless (the scan is global) and is only echoed back.
 * 地图维护请求：触发导入扫描、只读检查源退役条件或排定退役本身。动作常量是维护 UI 依赖的冻结协议；
 * {@code confirmation} 在 codec 层限长，{@link #SCHEDULE_RETIREMENT} 时必须是地图 id 的精确字符串形式——
 * 否则无任何副作用地失败。{@link #SCAN} 时地图 id 无意义（扫描是全局的），仅用于回显。
 */
public record MapEditMaintenanceC2SPacket(Identifier mapId, int action, String confirmation, long requestId) implements CustomPayload {
    public static final int SCAN = 0;
    public static final int INSPECT_SOURCE = 1;
    public static final int SCHEDULE_RETIREMENT = 2;
    public static final int ENABLE_VOTING = 3;
    public static final int DISABLE_VOTING = 4;
    public static final int SOURCE_CATALOG = 5;
    public static final int ADAPT_LEGACY_TMM = 6;
    public static final int CREATE_REPAIR = 7;
    public static final int IMPORT_SOURCE = 8;
    /** Bounded confirmation: an exact map-id confirmation never exceeds this; abuse is cut off at the codec. */
    public static final int MAX_CONFIRMATION_LENGTH = 256;

    public static final Identifier PAYLOAD_ID = SparkDLC.id("map_edit_maintenance");
    public static final Id<MapEditMaintenanceC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, MapEditMaintenanceC2SPacket> CODEC = PacketCodec.tuple(
            Identifier.PACKET_CODEC, MapEditMaintenanceC2SPacket::mapId,
            PacketCodecs.VAR_INT, MapEditMaintenanceC2SPacket::action,
            PacketCodecs.string(MAX_CONFIRMATION_LENGTH), MapEditMaintenanceC2SPacket::confirmation,
            PacketCodecs.VAR_LONG, MapEditMaintenanceC2SPacket::requestId,
            MapEditMaintenanceC2SPacket::new);

    public MapEditMaintenanceC2SPacket(Identifier mapId, int action, String confirmation) {
        this(mapId, action, confirmation, 0);
    }

    public MapEditMaintenanceC2SPacket {
        if (action < SCAN || action > IMPORT_SOURCE) {
            throw new IllegalArgumentException("invalid map maintenance action");
        }
        if (confirmation == null || confirmation.length() > MAX_CONFIRMATION_LENGTH) {
            throw new IllegalArgumentException("invalid map maintenance confirmation");
        }
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
