package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable C2S contract {@code sparkdlc:submit_priest_chant}: one typed line of the Priest's chant (StarRailExpress
 * {@code PriestChantC2SPacket}). The string is bounded on the wire ({@link #MAX_WIRE_LENGTH}); the server reads the
 * sender, the phase and the expected line itself ({@link PriestHeavenService#submitLyric}). Registered by
 * {@link PriestHeavenService}. Classified as a role skill in {@code config/payload-policy/actions.tsv}, like the
 * Medium's Séance confirmation.
 * 稳定 C2S 契约 {@code sparkdlc:submit_priest_chant}：神父打出的一句咏诵台词（StarRailExpress {@code PriestChantC2SPacket}）。
 * 字符串在线上有长度上限（{@link #MAX_WIRE_LENGTH}）；发送者、阶段与应打的台词都由服务端自己读取
 * （{@link PriestHeavenService#submitLyric}）。由 {@link PriestHeavenService} 注册。在
 * {@code config/payload-policy/actions.tsv} 中与通灵者的通灵确认一样归类为职业技能。
 */
public record SubmitPriestChantC2SPacket(String text) implements CustomPayload {
    /** Wire bound of the string, in characters. / 字符串的线上长度上限（字符数）。 */
    public static final int MAX_WIRE_LENGTH = 128;
    public static final Identifier PAYLOAD_ID = SparkDLC.id("submit_priest_chant");
    public static final Id<SubmitPriestChantC2SPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, SubmitPriestChantC2SPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.string(MAX_WIRE_LENGTH), SubmitPriestChantC2SPacket::text,
            SubmitPriestChantC2SPacket::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
