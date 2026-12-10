package dev.caecorthus.sparkdlc.role.civilian.priest;

/**
 * Phases of the Priest's sequence, in StarRailExpress's order. The ordinal is the {@code phase} field of
 * {@link PriestHeavenStateS2CPacket}: a wire contract, never reorder.
 * 神父流程的各阶段，顺序与 StarRailExpress 相同。序号即 {@link PriestHeavenStateS2CPacket} 的 {@code phase} 字段：属于线上契约，
 * 不得调整顺序。
 */
public enum PriestHeavenPhase {
    /** No sequence. / 没有流程。 */
    IDLE,
    /** The Time Keeper became the Priest and types the lines. / 计时员已变成神父，正在逐句打出台词。 */
    TRANSFORMED,
    /** All lines typed: 25 s in which killing the Priest stops everything. / 台词打完：25 秒内杀死神父即可中止一切。 */
    CHANTING,
    /** The clock runs to zero; everyone is held still. / 时钟奔向零；所有人被定住。 */
    ACCELERATING,
    /** The clock is zero; the round ends when the phase does. / 时钟为零；阶段结束时对局结束。 */
    FINALE;

    private static final PriestHeavenPhase[] VALUES = values();

    /** ACCELERATING and FINALE: the sequence owns the round's end. / 加速与终章：流程接管对局的结束。 */
    public boolean cinematic() {
        return this == ACCELERATING || this == FINALE;
    }

    /** A sequence the Priest's death still stops. / 神父死亡仍能中止的阶段。 */
    public boolean stoppable() {
        return this == TRANSFORMED || this == CHANTING;
    }

    /** The phase of a wire ordinal; IDLE for anything unknown. / 线上序号对应的阶段；未知值为 IDLE。 */
    public static PriestHeavenPhase byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : IDLE;
    }
}
