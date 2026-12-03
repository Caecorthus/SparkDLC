package dev.caecorthus.sparkdlc.gamemode.dualselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/**
 * Client to server: the player's pick in the opening sheet, 0 to keep the dealt role and 1 to take the alternative.
 * The server accepts it only from a player it offered a pick to, while picks are open.
 * 客户端 → 服务端：玩家在开局抉择页上的选择，0 保留发到的身份，1 换成备选身份。服务端只在抉择开放期间、且只接受收到过选项的玩家发来的选择。
 */
public record DualRoleChoiceC2SPayload(int index) implements CustomPayload {
    public static final Id<DualRoleChoiceC2SPayload> ID = new Id<>(SparkDLC.id("dual_role_choice"));
    public static final PacketCodec<RegistryByteBuf, DualRoleChoiceC2SPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, DualRoleChoiceC2SPayload::index,
            DualRoleChoiceC2SPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
