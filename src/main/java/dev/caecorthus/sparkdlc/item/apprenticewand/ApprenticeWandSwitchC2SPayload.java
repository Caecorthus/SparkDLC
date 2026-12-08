package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Sent when a player holding an Apprentice Wand in the main hand presses Role Skill 1 (NoellesRoles' shared ability
 * key, G by default): cycle the wand to its next unlocked spell. Empty on purpose; the server re-checks the main-hand
 * wand and the holder's state, never the role.
 * 主手持见习法杖的玩家按下职业技能 1（NoellesRoles 的共享技能键，默认 G）时发送：把法杖切换到下一个已解锁法术。刻意不带
 * 数据；服务端重新检查主手法杖与持有者状态，从不检查职业。
 */
public record ApprenticeWandSwitchC2SPayload() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("apprentice_wand_switch");
    public static final Id<ApprenticeWandSwitchC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, ApprenticeWandSwitchC2SPayload> CODEC =
            PacketCodec.unit(new ApprenticeWandSwitchC2SPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
