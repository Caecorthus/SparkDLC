package dev.caecorthus.sparkdlc.role.killer.bomber;

/**
 * Tuning of the Bomber's timed bomb and bomb-drone sidegrade (owner 2026-12-14, 炸弹客平调). Pure numbers.
 * 炸弹客定时炸弹与炸弹无人机平调的数值（所有者 2026-12-14，炸弹客平调）。纯数值。
 */
public final class BomberRules {
    /**
     * Item cooldown after each successful use of the timed bomb, whoever holds it: planting it on a player or a
     * Partygoer, or hiding it in a tray or bed (「定时炸弹每次使用会有20s cd」). Passing a beeping bomb on is no use
     * of it and keeps NoellesRoles' own 3 s pass cooldown.
     * 定时炸弹每次成功使用后的物品冷却，不问持有者：放到玩家或派对客身上，或藏进托盘或床里（「定时炸弹每次使用会有20s cd」）。
     * 把滴滴响的炸弹传出去不算使用，仍是 NoellesRoles 自己的 3 秒传递冷却。
     */
    public static final int TIMED_BOMB_USE_COOLDOWN_TICKS = 20 * 20;

    /**
     * Paid to the Bomber whose timed bomb a player of another faction gets attached, once per attachment
     * (「有玩家被安装炸弹，炸弹客就会获得75金币」).
     * 某名其他阵营玩家被装上炸弹客的定时炸弹时付给该炸弹客，每次安装付一次（「有玩家被安装炸弹，炸弹客就会获得75金币」）。
     */
    public static final int BOMB_ATTACHED_REWARD = 75;

    /**
     * Paid on top of the kill money when a bomb drone's blast kills (「无人机爆炸击杀会额外奖励炸弹客25金币」).
     * 炸弹无人机的爆炸致死时在击杀奖金之外另付（「无人机爆炸击杀会额外奖励炸弹客25金币」）。
     */
    public static final int DRONE_KILL_BONUS = 25;

    private BomberRules() {
    }
}
