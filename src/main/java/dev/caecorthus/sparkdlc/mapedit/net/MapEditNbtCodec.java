package dev.caecorthus.sparkdlc.mapedit.net;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.network.PacketByteBuf;

/**
 * NBT over the wire for the map editor. Vanilla caps a network compound at 2 MiB, which a configuration tree with
 * rooms and environment settings never comes close to; the cap stays as the abuse guard. An absent optional tree is
 * a null marker written as a boolean.
 * 地图编辑器的 NBT 线格式。原版对网络 compound 有 2 MiB 上限，带房间与环境设置的配置树远到不了这个量级；上限保留作为防滥用手段。
 * 可选树的缺失写成 boolean 空标记。
 */
final class MapEditNbtCodec {
    private MapEditNbtCodec() {
    }

    static void writeNbt(PacketByteBuf buf, NbtCompound compound) {
        buf.writeNbt(compound);
    }

    static NbtCompound readNbt(PacketByteBuf buf) {
        if (buf.readNbt(NbtSizeTracker.of(2 * 1024 * 1024L)) instanceof NbtCompound compound) {
            return compound;
        }
        throw new IllegalArgumentException("map edit config missing");
    }

    static void writeOptionalNbt(PacketByteBuf buf, NbtCompound compound) {
        buf.writeBoolean(compound != null);
        if (compound != null) {
            buf.writeNbt(compound);
        }
    }

    static NbtCompound readOptionalNbt(PacketByteBuf buf) {
        if (!buf.readBoolean()) {
            return null;
        }
        return readNbt(buf);
    }
}
