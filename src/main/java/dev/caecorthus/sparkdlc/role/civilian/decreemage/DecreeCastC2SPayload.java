/*
 * Derived from StarRailExpress DecreeC2SPacket at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.decreemage;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:decree_cast}: the Decree Mage confirmed a word in the list screen. It carries
 * only the decree's id ({@link Decree#id()}, at most {@link Decree#MAX_ID_LENGTH} characters); the role, the cooldown,
 * the once-per-round rule, the price and every lock are the server's ({@link DecreeMageCastService}). Classified as a
 * priced role skill in {@code config/payload-policy/actions.tsv}, like the Knight's duel target pick.
 * 稳定 C2S 契约 {@code sparkdlc:decree_cast}：律令法师在词库界面确认了一个词语。它只携带律令 id（{@link Decree#id()}，至多
 * {@link Decree#MAX_ID_LENGTH} 个字符）；职业、冷却、每局一次、价格与所有锁都由服务端判定（{@link DecreeMageCastService}）。在
 * {@code config/payload-policy/actions.tsv} 中与骑士的决斗目标选择一样归类为付费职业技能。
 */
public record DecreeCastC2SPayload(String decreeId) implements CustomPayload {
    public static final Identifier PAYLOAD_ID = SparkDLC.id("decree_cast");
    public static final Id<DecreeCastC2SPayload> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, DecreeCastC2SPayload> CODEC = PacketCodec.of(
            (value, buf) -> buf.writeString(value.decreeId, Decree.MAX_ID_LENGTH),
            buf -> new DecreeCastC2SPayload(buf.readString(Decree.MAX_ID_LENGTH)));

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
