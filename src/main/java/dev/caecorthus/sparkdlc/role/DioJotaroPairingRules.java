package dev.caecorthus.sparkdlc.role;

/**
 * Pure rules of the Dio + Jotaro deal (owner 2026-12-09: "与承太郎(警长阵营)绑定生成", "与迪奥(杀手阵营)绑定生成"): a dealt
 * Dio brings exactly one Jotaro in the same deal, and Jotaro is never drawn on his own (his appearance condition is
 * false; this pairing is the only thing that deals him). The Hunter + Orthopedist model
 * ({@link HunterOrthopedistPairingRules}), with a partner who cannot be drawn alone.
 * 迪奥 + 承太郎发牌的纯规则（所有者 2026-12-09：“与承太郎(警长阵营)绑定生成”“与迪奥(杀手阵营)绑定生成”）：发出迪奥时，同一次发牌中
 * 恰好带出一名承太郎；承太郎从不单独抽取（其出现条件恒为 false，只有这里的配对会发放他）。沿用猎人 + 骨科大夫的做法
 * （{@link HunterOrthopedistPairingRules}），区别在于搭档不能单独抽到。
 */
public final class DioJotaroPairingRules {
    private DioJotaroPairingRules() {
    }

    /**
     * Dio's appearance condition: Jotaro is enabled and one more player exists to be him. No other player minimum and
     * no chance roll (owner: an ordinary special killer on every map).
     * 迪奥的出现条件：承太郎已启用，且至少还有一名玩家可以担任承太郎。没有其他人数下限，也不掷概率（所有者：任何地图上的普通特殊杀手）。
     */
    public static boolean canRandomDioAppear(boolean jotaroEnabled, int totalPlayers) {
        return jotaroEnabled && totalPlayers >= 2;
    }

    /**
     * What the deal does once killers, police and neutrals are seated and before the civilians are:
     * <ul>
     *   <li>no Dio, or a Jotaro is already seated (a forced one, or the dual-select plan of this same pair): nothing.
     *   A Jotaro an admin forced without a Dio is left as forced, like every forced role;</li>
     *   <li>a Dio without a Jotaro, Jotaro enabled and a seat still free: one free seat becomes Jotaro (however many
     *   Dios were forced, one Jotaro);</li>
     *   <li>otherwise every Dio falls back to the plain killer, so the killer count stays what it was.</li>
     * </ul>
     * 杀手、警察与中立入座之后、平民入座之前，发牌要做的事：
     * <ul>
     *   <li>没有迪奥，或已有承太郎入座（被强制指定，或同一对搭档的双选方案）：什么都不做。管理员在没有迪奥时强制指定的承太郎
     *   照强制结果保留，与其他强制身份一样；</li>
     *   <li>有迪奥而没有承太郎、承太郎已启用且还有空座位：一个空座位成为承太郎（无论强制了多少名迪奥，都只发一名承太郎）；</li>
     *   <li>否则每名迪奥都退回普通杀手，杀手人数保持不变。</li>
     * </ul>
     */
    public static PairingAction pairingAction(int dioCount, int jotaroCount, int availablePlayers,
                                              boolean jotaroEnabled) {
        if (dioCount <= 0 || jotaroCount > 0) {
            return PairingAction.NONE;
        }
        return jotaroEnabled && availablePlayers > 0 ? PairingAction.ASSIGN_JOTARO : PairingAction.DEMOTE_DIOS;
    }

    public enum PairingAction {
        NONE,
        ASSIGN_JOTARO,
        DEMOTE_DIOS
    }
}
