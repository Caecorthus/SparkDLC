package dev.caecorthus.sparkdlc.role.neutral.koko.net;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:use_koko_stream}: an empty go-live request sent by the LIVE button of Koko's
 * tablet or by her ability key (G); the server validates everything and answers with {@code koko_live_open}.
 * Classified as a role skill in the shared payload policy table ({@code config/payload-policy/actions.tsv}): denied
 * under the Control Expert stun, the Knight duel, a Seeker session, a Rift Gate, Grand Witch Fear, the Taotie daze and
 * the opening safe time. Her corpse stream has no payload: it is a vanilla right-click on the body.
 * 稳定 C2S 契约 {@code sparkdlc:use_koko_stream}：可可在平板 LIVE 页按下按钮或按技能键（G）发送的空开播请求，全部校验
 * 在服务端完成，成功时以 {@code koko_live_open} 回复。已在共享数据包策略表（{@code config/payload-policy/actions.tsv}）中
 * 归类为职业技能：控场专家眩晕、骑士决斗、搜寻者会话、裂隙门、大魔女恐惧、饕餮眩晕与开局安全时间期间一律拦截。尸体直播
 * 没有数据包：它就是对尸体的一次原版右键。
 */
public record UseKokoStreamC2SPayload() implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("use_koko_stream");
    public static final Id<UseKokoStreamC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, UseKokoStreamC2SPayload> CODEC =
            PacketCodec.unit(new UseKokoStreamC2SPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
