package dev.caecorthus.sparkdlc.round.mapreset.slime;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;

/** Opaque native world NBT: keep mod fields, components and scheduled ticks intact.
 * 完整保留原生世界 NBT，包括未知模组字段、组件及计划刻；压缩由模板归档负责。
 */
public final class SlimeNbt {
    private SlimeNbt() { }

    public static byte[] encode(NbtCompound tag) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) {
            NbtIo.writeCompound(tag, output);
        }
        return bytes.toByteArray();
    }

    public static NbtCompound decode(byte[] bytes) throws IOException {
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes))) {
            NbtCompound tag = NbtIo.readCompound(input);
            if (input.read() != -1) throw new IOException("Trailing bytes in native Slime NBT");
            return tag;
        }
    }
}
