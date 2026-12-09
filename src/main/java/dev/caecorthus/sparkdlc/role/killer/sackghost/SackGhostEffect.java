/*
 * Derived from StarRailExpress MaChenXuRoleData and SackGhostEffects (effect names and parameters) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost;

import org.jetbrains.annotations.Nullable;

/**
 * The twelve world effects of the Sack Ghost and the ghost arts (owner 2026-12-09: StarRailExpress's bespoke geometry
 * effects are kept), as {@link SackGhostEffectS2CPayload} carries them. The ORDER IS THE WIRE FORMAT (the payload
 * sends the ordinal): append only. Each entry lists where its origin is, its usual duration in ticks and its float
 * parameters in order; entity ids travel as floats. A duration of 0 cancels a running effect of the same kind and
 * first parameter (the ones marked "cancellable" are cancelled in practice). Send through {@link SackGhostEffects}.
 * 布袋鬼与诡物的十二种世界特效（所有者 2026-12-09：保留 StarRailExpress 的定制几何特效），由 {@link SackGhostEffectS2CPayload} 携带。
 * 顺序即线路格式（数据包发送序数）：只能追加。每项列出原点位置、通常的持续刻数与按顺序排列的 float 参数；实体 id 以 float 传输。
 * 持续时间为 0 表示取消同种且首个参数相同的进行中特效（实际会被取消的标注为“可取消”）。通过 {@link SackGhostEffects} 发送。
 */
public enum SackGhostEffect {
    /** Veil. Origin: impact centre. Duration 60. Params: radius (5). / 鬼遮眼。原点：命中中心。60 刻。参数：半径（5）。 */
    VEIL("veil"),
    /** Push. Origin: holder. Duration 25. Params: radius (7), holder entity id. / 推走。原点：持有者。25 刻。参数：半径、持有者 id。 */
    PUSH("push"),
    /**
     * Effigy. Origin: the effigy (spawn) or the victim (pounce). Duration 20. Params: holder entity id, target entity
     * id (-1 on spawn). / 替身草人。原点：草人（生成）或受害者（扑中）。20 刻。参数：持有者 id、目标 id（生成时为 -1）。
     */
    EFFIGY("effigy"),
    /**
     * Echo, leaving. Origin: echo origin. Duration 160, cancellable (0). Params: holder entity id.
     * 回响（离开）。原点：回响起点。160 刻，可取消（0）。参数：持有者 id。
     */
    ECHO_DEPART("echo_depart"),
    /** Echo, returning. Origin: echo origin. Duration 25. Params: holder entity id, radius (4). / 回响（返回）。25 刻。参数：持有者 id、半径。 */
    ECHO_RETURN("echo_return"),
    /** Wail. Origin: holder. Duration 100. Params: holder entity id, radius (10). / 怨声。原点：持有者。100 刻。参数：持有者 id、半径。 */
    WAIL("wail"),
    /**
     * Parasite. Origin: victim. Duration 300, cancellable (0). Params: victim entity id, holder entity id.
     * 寄生。原点：受害者。300 刻，可取消（0）。参数：受害者 id、持有者 id。
     */
    PARASITE("parasite"),
    /** Seize. Origin: holder. Duration 10. Params: victim entity id, holder entity id. / 夺魄。原点：持有者。10 刻。参数：受害者 id、持有者 id。 */
    SEIZE("seize"),
    /**
     * Substitute death (the shade). Origin: ghost. Duration 240, cancellable (0). Params: ghost entity id.
     * 替死（鬼影）。原点：布袋鬼。240 刻，可取消（0）。参数：布袋鬼 id。
     */
    ESCAPE("escape"),
    /** Realm opening. Origin: the body. Duration 25. Params: ghost entity id. / 里世界开启。原点：本体。25 刻。参数：布袋鬼 id。 */
    REALM_DEPART("realm_depart"),
    /** Realm return. Origin: the body. Duration 25. Params: ghost entity id. / 里世界返回。原点：本体。25 刻。参数：布袋鬼 id。 */
    REALM_RETURN("realm_return"),
    /**
     * Realm melee hit. Origin: victim. Duration 16. Params: victim entity id, ghost entity id, marked (0 or 1).
     * 里世界近战命中。原点：受害者。16 刻。参数：受害者 id、布袋鬼 id、是否标记（0 或 1）。
     */
    REALM_HIT("realm_hit");

    private static final SackGhostEffect[] VALUES = values();

    private final String id;

    SackGhostEffect(String id) {
        this.id = id;
    }

    /** StarRailExpress's effect name ({@code noellesroles:sack_ghost/<id>} there). / StarRailExpress 的特效名。 */
    public String id() {
        return id;
    }

    /** The effect of a wire ordinal, or null for one this build does not know. / 线路序数对应的特效；未知序数返回 null。 */
    public static @Nullable SackGhostEffect byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : null;
    }
}
