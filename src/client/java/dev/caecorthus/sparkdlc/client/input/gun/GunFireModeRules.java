package dev.caecorthus.sparkdlc.client.input.gun;

/**
 * Pure rules for which mouse button fires one of the four guns the setting covers (owner 2026-12-05): the left button
 * fires when its switch is on, which is also what stops the right button from firing so a right click stays available
 * for doors, buttons and containers; with the switch off nothing changes and the guns keep their own right-click shot,
 * which the vanilla order runs only after a block or entity interaction failed, so opening a door always wins.
 * 该设置覆盖的四把枪由哪个鼠标键开火的纯规则（所有者 2026-12-05）：开关打开时左键开火，同时右键不再开火，右键因此留给门、
 * 按钮与容器；开关关闭时什么都不改，枪械保留自己的右键射击——原版顺序会在方块与实体交互都失败之后才使用物品，因此开门永远
 * 优先。
 */
public final class GunFireModeRules {
    private GunFireModeRules() {
    }

    /** A left click fires when the switch is on and the main hand holds one of the covered guns. / 开关打开且主手持覆盖的枪时左键开火。 */
    public static boolean leftClickFires(boolean leftClickEnabled, boolean holdingCoveredGun) {
        return leftClickEnabled && holdingCoveredGun;
    }

    /** A right click must not fire while the switch is on: the button belongs to doors and containers. / 开关打开时右键不开火：它属于门与容器。 */
    public static boolean suppressesRightClickFire(boolean leftClickEnabled, boolean holdingCoveredGun) {
        return leftClickEnabled && holdingCoveredGun;
    }
}
