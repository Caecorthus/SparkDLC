package dev.caecorthus.sparkdlc.role.neutral.pathogen;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * The Virus layer of a Wathe food platter or drink tray, implemented only by
 * {@code mixin.role.neutral.pathogen.BeveragePlateBlockEntityVirusMixin}. The server keeps who laced it and in which
 * match; clients get one "laced" bit, which only the Toxicologist's client draws.
 * Wathe 餐盘或饮品托盘上的病毒层，只由 {@code mixin.role.neutral.pathogen.BeveragePlateBlockEntityVirusMixin} 实现。服务端
 * 保存放病毒的玩家与所在的对局；客户端只得到一位“已放病毒”标记，且只有毒理学家的客户端会把它画出来。
 */
public interface VirusPlatterAccess {
    /** Server: a Virus of the current state; client: the synced bit. / 服务端：当前状态有病毒；客户端：同步来的标记位。 */
    boolean sparkdlc$isVirusLaced();

    /**
     * Server only: puts a Virus on the platter for {@code matchUuid}; false when one is already there.
     * 仅服务端：为 {@code matchUuid} 这一局在餐盘上放病毒；已有病毒时返回 false。
     */
    boolean sparkdlc$laceVirus(UUID lacerUuid, UUID matchUuid);

    /**
     * Server only: the next take carries the Virus away. Returns who laced it when the Virus belongs to
     * {@code matchUuid}, else {@code null}; a Virus of another match is dropped either way.
     * 仅服务端：下一次拿取把病毒带走。病毒属于 {@code matchUuid} 时返回放病毒的玩家，否则返回 {@code null}；其他对局的病毒无论
     * 如何都会被丢弃。
     */
    @Nullable UUID sparkdlc$takeVirus(@Nullable UUID matchUuid);

    /** Server only: removes the Virus, if any. / 仅服务端：移除病毒（若有）。 */
    void sparkdlc$clearVirus();
}
