package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import org.jetbrains.annotations.Nullable;

/**
 * An attachment slot of a TACZ gun. The constant names are TACZ's own {@code AttachmentType} names, which is how a
 * slot is told to {@code compat.tacz.TaczGuns}; the order is the wire and save order of a loadout, so append only.
 * TACZ 枪械的一个配件槽。常量名即 TACZ 自己的 {@code AttachmentType} 名称，向 {@code compat.tacz.TaczGuns} 说明槽位时用的就是它；
 * 顺序是配装在线路与存档中的顺序，只能在末尾追加。
 */
public enum GunSlot {
    SCOPE,
    MUZZLE,
    STOCK,
    GRIP,
    LASER,
    EXTENDED_MAG;

    private static final GunSlot[] VALUES = values();

    public static final PacketCodec<ByteBuf, GunSlot> PACKET_CODEC = PacketCodecs.VAR_INT.xmap(
            ordinal -> VALUES[Math.floorMod(ordinal, VALUES.length)], GunSlot::ordinal);

    /** The slot TACZ calls {@code name}, or null. / TACZ 称为 {@code name} 的槽位，没有则为 null。 */
    public static @Nullable GunSlot byName(String name) {
        for (GunSlot slot : VALUES) {
            if (slot.name().equals(name)) {
                return slot;
            }
        }
        return null;
    }

    /** Lower-case name, for lang keys. / 小写名称，用于语言键。 */
    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
