/*
 * Derived from StarRailExpress PriestHeavenStateS2CPacket at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.civilian.priest;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Stable S2C contract {@code sparkdlc:priest_heaven_state}, sent to every player of the round's world whenever the
 * Priest's sequence changes, on its sync ticks, and to a player who joins while it runs (StarRailExpress
 * {@code PriestHeavenStateS2CPacket}, same six fields in the same order).
 * <ul>
 * <li>{@code phase}: ordinal of {@link PriestHeavenPhase} (0 IDLE, 1 TRANSFORMED, 2 CHANTING, 3 ACCELERATING,
 * 4 FINALE).</li>
 * <li>{@code lyricIndex}: lines the Priest has typed so far, 0..15; the line to type next.</li>
 * <li>{@code chantRemain}: ticks of chanting left (CHANTING), else 0.</li>
 * <li>{@code accelElapsed}: ticks into the acceleration, 0..{@link PriestRules#ACCEL_TICKS}; it stays at the maximum
 * in FINALE. The client's day-time fast-forward is drawn from it; the server never touches world time.</li>
 * <li>{@code visualTime}: the round clock the sequence shows, in ticks.</li>
 * <li>{@code cue}: what the client plays for this packet, one of the {@code CUE_*} constants; {@link #CUE_NONE} for a
 * plain state update. 0..14 is the chant line the Priest just typed. {@link #CUE_TRANSFORM} and {@link #CUE_ACCEL}
 * also put that moment's broadcast line on a banner at the top of the screen.</li>
 * </ul>
 * Registered by {@link PriestHeavenService}; a client mirrors it into {@link PriestHeavenView#acceptClientState}.
 * 稳定 S2C 契约 {@code sparkdlc:priest_heaven_state}：神父流程每次变化、在其同步 tick、以及有玩家在流程进行中加入时，发给对局所在
 * 世界的每名玩家（StarRailExpress {@code PriestHeavenStateS2CPacket}，同样的六个字段、同样的顺序）。
 * <ul>
 * <li>{@code phase}：{@link PriestHeavenPhase} 的序号（0 无、1 已转变、2 咏诵、3 加速、4 终章）。</li>
 * <li>{@code lyricIndex}：神父已打出的句数 0..15，也就是下一句要打的台词。</li>
 * <li>{@code chantRemain}：咏诵剩余 tick（咏诵阶段），否则为 0。</li>
 * <li>{@code accelElapsed}：加速已进行的 tick，0..{@link PriestRules#ACCEL_TICKS}；终章阶段保持最大值。客户端据此绘制昼夜快进；
 * 服务端从不改动世界时间。</li>
 * <li>{@code visualTime}：流程展示的对局时钟（tick）。</li>
 * <li>{@code cue}：客户端随本包播放的内容，取 {@code CUE_*} 常量之一；普通状态更新为 {@link #CUE_NONE}。0..14 表示神父刚打出的
 * 那一句。{@link #CUE_TRANSFORM} 与 {@link #CUE_ACCEL} 还会让屏幕顶部的横幅显示该时刻的播报文字。</li>
 * </ul>
 * 由 {@link PriestHeavenService} 注册；客户端把它镜像到 {@link PriestHeavenView#acceptClientState}。
 */
public record PriestHeavenStateS2CPacket(
        int phase,
        int lyricIndex,
        int chantRemain,
        int accelElapsed,
        int visualTime,
        int cue
) implements CustomPayload {
    /** No cue: a plain state update. / 无提示：普通状态更新。 */
    public static final int CUE_NONE = -1;
    /** 0..14: the chant line just typed; this is the last of them. / 0..14：刚打出的那一句；这是其中最后一个。 */
    public static final int CUE_LAST_LINE = PriestLyrics.COUNT - 1;
    /** The chanting began (the chanting loop). / 咏诵开始（咏诵循环）。 */
    public static final int CUE_CHANTING = 15;
    /** The Time Keeper became the Priest. / 计时员变成了神父。 */
    public static final int CUE_TRANSFORM = 16;
    /** The acceleration began. / 加速开始。 */
    public static final int CUE_ACCEL = 17;
    /** The finale began (the clock is zero). / 终章开始（时钟归零）。 */
    public static final int CUE_FINALE = 18;
    /** The sequence is over and the round ends now (the outro). / 流程结束、对局此刻结束（尾奏）。 */
    public static final int CUE_ENDING = 100;

    /** The packet of "no sequence". / “没有流程”的数据包。 */
    public static final PriestHeavenStateS2CPacket IDLE =
            new PriestHeavenStateS2CPacket(PriestHeavenPhase.IDLE.ordinal(), 0, 0, 0, 0, CUE_NONE);

    public static final Identifier PAYLOAD_ID = SparkDLC.id("priest_heaven_state");
    public static final Id<PriestHeavenStateS2CPacket> ID = new Id<>(PAYLOAD_ID);
    public static final PacketCodec<RegistryByteBuf, PriestHeavenStateS2CPacket> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, PriestHeavenStateS2CPacket::phase,
            PacketCodecs.VAR_INT, PriestHeavenStateS2CPacket::lyricIndex,
            PacketCodecs.VAR_INT, PriestHeavenStateS2CPacket::chantRemain,
            PacketCodecs.VAR_INT, PriestHeavenStateS2CPacket::accelElapsed,
            PacketCodecs.VAR_INT, PriestHeavenStateS2CPacket::visualTime,
            PacketCodecs.VAR_INT, PriestHeavenStateS2CPacket::cue,
            PriestHeavenStateS2CPacket::new);

    /** The phase this packet carries. / 本包携带的阶段。 */
    public PriestHeavenPhase heavenPhase() {
        return PriestHeavenPhase.byOrdinal(phase);
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
