/*
 * Behavioral port of StarRailExpress's scene ambience sync — the server-published per-world
 * ambience state the original client read straight out of its own single-player component,
 * licensed GPL-3.0 by their authors; original: https://github.com/catmoon-train/StarRailExpress
 */

package dev.caecorthus.sparkdlc.compat.mapcontent.scene;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * One world's scene ambience state as the live round publishes it: whether the original sandstorm
 * visual runs and which original skybox type the skybox uses. An empty {@code skyboxType} with
 * {@code sandstorm} false is the round-end clear, and only the three actual ambience keys are
 * mirrored — nothing else of the scene settings ever crosses the wire.
 * 一局进行中发布的一个世界的场景氛围状态：原风沙视觉是否运行、天空盒使用哪种原作类型。
 * {@code skyboxType} 为空且 {@code sandstorm} 为假是局末清除，只镜像三个真正的氛围键——场景设置的
 * 其余内容绝不上线。
 */
public record SceneAmbienceS2CPacket(Identifier worldId, NbtCompound state) implements CustomPayload {
    public static final Id<SceneAmbienceS2CPacket> ID = new Id<>(SparkDLC.id("scene_ambience"));
    public static final PacketCodec<RegistryByteBuf, SceneAmbienceS2CPacket> CODEC = PacketCodec.of(
            (value, buf) -> {
                buf.writeIdentifier(value.worldId);
                buf.writeNbt(value.state);
            },
            buf -> new SceneAmbienceS2CPacket(buf.readIdentifier(),
                    (NbtCompound) buf.readNbt(NbtSizeTracker.of(4096))));

    public SceneAmbienceS2CPacket {
        if (state == null) throw new IllegalArgumentException("Missing ambience state");
        state = state.copy();
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
