package dev.caecorthus.sparkdlc.gamemode.demolition;

/**
 * The numbers and the win rule of the demolition mode ({@link DemolitionService}). Pure: no game state.
 * 爆破模式（{@link DemolitionService}）的数值与胜负规则。纯函数，不涉及对局状态。
 */
public final class DemolitionRules {
    /** A round's length when {@code /wathe:start} names none. / {@code /wathe:start} 未指定时的一局时长。 */
    public static final int DEFAULT_MINUTES = 5;
    public static final int MIN_PLAYERS = 2;
    /** Attackers and defenders. / 进攻方与防守方。 */
    public static final int TEAMS = 2;
    /** The attacking team of a map that names none. / 地图未指定时的进攻队伍。 */
    public static final int DEFAULT_ATTACKERS = 1;

    /**
     * The opening of a round (owner 2026-12-06: 10 s): its truce, shorter than the team fight's, during which
     * nobody can walk or jump either.
     * 一局的开局阶段（所有者 2026-12-06：10 秒）：即本模式的非交战时间，比团队战的短，期间所有人也无法行走或跳跃。
     */
    public static final int TRUCE_TICKS = 10 * 20;

    /** From the plant to the blast (owner 2026-12-06: 40 s). / 从安放到爆炸（所有者 2026-12-06：40 秒）。 */
    public static final int FUSE_TICKS = 40 * 20;
    /**
     * How long an attacker holds the use button on a bomb site to plant the bomb (owner 2026-12-06: 4 s).
     * 进攻方对安放点按住使用键以安放炸弹的时长（所有者 2026-12-06：4 秒）。
     */
    public static final int PLANT_TICKS = 4 * 20;
    /** How long a defender holds the use button on the bomb (owner 2026-12-06: 4 s). / 防守方对炸弹按住使用键的时长（所有者 2026-12-06：4 秒）。 */
    public static final int DEFUSE_TICKS = 4 * 20;
    /**
     * The longest gap between two use packets of a held button. A client repeats the use every 4 ticks; the margin
     * is for lag.
     * 按住按键时相邻两个使用数据包之间允许的最长间隔。客户端每 4 刻重复一次使用；余量留给延迟。
     */
    public static final int DEFUSE_GAP_TICKS = 10;
    /** How far from the bomb its defuser may stand. / 拆除者与炸弹的最大距离。 */
    public static final double DEFUSE_REACH = 5.0;
    /** The bomb is looked for this often while it is not planted. / 炸弹未安放时每隔这么久检查一次它是否还在。 */
    public static final int BOMB_CHECK_INTERVAL = 20;

    /** How far the blast reaches; its rays are stopped by blocks like the M67's (radius 5). / 爆炸波及的距离；其射线与 M67（半径 5）一样会被方块挡住。 */
    public static final double BLAST_RADIUS = 12.0;
    /**
     * Vanilla points of damage per ray of the blast that strikes a body part (x10 body points; the M67: 2). A blast
     * casts 1000 rays evenly over the sphere, so a standing body about 6 blocks away is struck by two or three and
     * one at the edge by one or none: at 15 the bomb kills whoever stands near it in the open and still maims at
     * its edge.
     * 爆炸每条击中身体部位的射线造成的原版伤害点数（部位伤害为其 10 倍；M67 为 2）。一次爆炸向球面均匀投出 1000 条射线，因此约 6 格外
     * 站立的身体会被两三条击中，边缘处的身体被一条击中或完全不中：取 15 时，炸弹会炸死附近无遮挡的任何人，在边缘仍能致残。
     */
    public static final float BLAST_RAY_DAMAGE = 15.0F;

    /** Above the team fight's own instinct answer, which skips everything but teammates. / 高于团队战自己的本能应答（它跳过队友以外的一切）。 */
    public static final int INSTINCT_PRIORITY = 200;
    /**
     * The priority at which a fallen Operator's client hides everybody but the living of the own team: above every
     * other answer, so that nothing else is outlined.
     * 阵亡干员的客户端隐藏己方存活队友以外所有人时使用的优先级：高于其他一切回答，因此不会再勾勒任何别的东西。
     */
    public static final int SPECTATOR_HIDE_PRIORITY = 1000;
    public static final int BOMB_COLOR = 0xFF5555;

    /** {@link #winner}: not decided yet. / {@link #winner}：尚未分出胜负。 */
    public static final int UNDECIDED = 0;
    /** {@link #winner}: nobody wins. / {@link #winner}：无人获胜。 */
    public static final int DRAW = -1;

    private DemolitionRules() {
    }

    /** The team that defends against {@code attackers}. / 与 {@code attackers} 对阵的防守队伍。 */
    public static int defenders(int attackers) {
        return attackers == 1 ? 2 : 1;
    }

    /** The attacking team a map setting stands for: 1 or 2, else the default. / 地图设置对应的进攻队伍：1 或 2，否则取默认值。 */
    public static int attackers(int configured) {
        return configured == 1 || configured == 2 ? configured : DEFAULT_ATTACKERS;
    }

    /**
     * The winner by who is alive and by the clock: the team number, {@link #UNDECIDED} or {@link #DRAW}. The blast
     * and the defusal are decided where they happen, not here.
     * <ul>
     *     <li>Bomb not planted: a side with nobody alive loses (both: a draw); when the time is up the defenders
     *     win.</li>
     *     <li>Bomb planted: the attackers win once no defender is alive; dead attackers change nothing, the bomb
     *     still has to be defused. {@code timeUp} is the blast and is not asked here.</li>
     * </ul>
     * 按存活情况与时钟判定的胜者：队伍编号、{@link #UNDECIDED} 或 {@link #DRAW}。爆炸与拆除在其发生处判定，不在这里。
     * <ul>
     *     <li>炸弹未安放：无人存活的一方落败（双方皆无则平局）；时间耗尽时防守方获胜。</li>
     *     <li>炸弹已安放：防守方无人存活时进攻方获胜；进攻方全灭不改变任何事，炸弹仍须被拆除。此时 {@code timeUp} 即爆炸，
     *     不在这里判定。</li>
     * </ul>
     */
    public static int winner(int attackers, int attackersAlive, int defendersAlive, boolean planted, boolean timeUp) {
        int defenders = defenders(attackers);
        if (planted) {
            return defendersAlive == 0 ? attackers : UNDECIDED;
        }
        if (attackersAlive == 0 && defendersAlive == 0) {
            return DRAW;
        }
        if (attackersAlive == 0) {
            return defenders;
        }
        if (defendersAlive == 0) {
            return attackers;
        }
        return timeUp ? defenders : UNDECIDED;
    }

    /** The plant done so far as a number of filled cells out of {@code cells}. / 已完成的安放进度，折合为 {@code cells} 格中填满的格数。 */
    public static int plantCells(int ticks, int cells) {
        return Math.max(0, Math.min(cells, ticks * cells / PLANT_TICKS));
    }

    /** The defusal done so far as a number of filled cells out of {@code cells}. / 已完成的拆除进度，折合为 {@code cells} 格中填满的格数。 */
    public static int defuseCells(int ticks, int cells) {
        return Math.max(0, Math.min(cells, ticks * cells / DEFUSE_TICKS));
    }
}
