package dev.caecorthus.sparkdlc.client.role.civilian.blind.gate;

/**
 * Pure presentation gates for the local Blind (D2, D4, C5, C6). Other players follow perception: a perceived player
 * renders even when invisible (D4), an unperceived one never renders at all; the local player is never hidden. Since
 * the owner's decision of 2026-12-02 the Blind sees every block of the map, so a non-player entity (corpse, item, Seeker
 * device, Partygoer) renders only where the echo reveals it, as its line art did before; static map decoration
 * (paintings, item frames, display entities) is drawn like the blocks.
 * 本地盲人的纯展示闸门（D2、D4、C5、C6）。其他玩家遵循感知：被感知的玩家即使隐身也会渲染（D4），未被感知的完全不渲染；
 * 本地玩家永不隐藏。自所有者 2026-12-02 的决定起盲人能看到地图上的所有方块，因此非玩家实体（尸体、掉落物、搜寻者装置、
 * 派对客）只在回声显出的地方渲染，与之前其线稿的范围一致；静态地图装饰（画、物品展示框、展示实体）与方块一样始终绘制。
 */
public final class BlindGateRules {
    private BlindGateRules() {
    }

    /**
     * An unperceived other player is not drawn into the Blind's frame, nor is a spectator (dead, swallowed, Last Stand
     * pending), who is silent and would draw only a floating head even while still remembered as perceived.
     * 未被感知的其他玩家不进入盲人的画面；旁观者（死亡、被吞、最后一搏待定）同样不画，他们不会发声，
     * 即使仍处于被感知记忆中也只会画出漂浮的头。
     */
    public static boolean hidesEntity(boolean viewActive, boolean otherPlayer, boolean perceived, boolean spectator) {
        return viewActive && otherPlayer && (!perceived || spectator);
    }

    /**
     * A non-player entity is kept out of the Blind's frame unless the echo reveals it (a live pulse or a perceived body
     * reaches its box) or it is static map decoration, drawn like the blocks it hangs on (owner 2026-12-02: the map's
     * line art is always shown, people and things only through sound).
     * 非玩家实体不进入盲人画面，除非回声显出了它（有效脉冲或被感知身体触及其碰撞箱），或它是静态地图装饰，与其所依附的方块
     * 一样绘制（所有者 2026-12-02：地图线稿始终显示，人和物只能靠声音显出）。
     */
    public static boolean hidesUnrevealedEntity(boolean viewActive, boolean mapDecoration, boolean revealed) {
        return viewActive && !mapDecoration && !revealed;
    }

    /**
     * D4: a perceived other player draws its body even when invisible; never a spectator (only a floating head would
     * draw) and never an active Wraith (D4: not perceivable).
     * D4：被感知的其他玩家即使隐身也画出身体；旁观者（只会画出漂浮的头）与活跃冤魂（D4：不可感知）除外。
     */
    public static boolean forcesVisible(boolean viewActive, boolean otherPlayer, boolean perceived, boolean spectator,
                                        boolean activeWraith) {
        return viewActive && otherPlayer && perceived && !spectator && !activeWraith;
    }

    /**
     * Held items, armor, capes and mod features never draw on other players, and their arms keep the empty pose, so
     * line art and silhouettes show no weapon shape or weapon stance.
     * 其他玩家身上的手持物、护甲、披风与模组附加层一律不画，手臂保持空手姿势，线稿与轮廓因此不会露出武器形状或持械姿势。
     */
    public static boolean suppressesFeatures(boolean viewActive, boolean otherPlayer) {
        return viewActive && otherPlayer;
    }
}
