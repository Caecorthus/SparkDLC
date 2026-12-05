package dev.caecorthus.sparkdlc.client.item.pistol;

/**
 * Pure rules of the gun left click ({@link PistolLeftClick}, when a player chose the left fire button); no Minecraft
 * state.
 * 枪械左键（{@link PistolLeftClick}，玩家选择左键开火时）的纯规则；不读取任何 Minecraft 状态。
 */
public final class PistolInputRules {
    private PistolInputRules() {
    }

    /**
     * Whether an attack press that passed the latch uses the pistol: no screen, not a spectator, the camera is the
     * player's own (a remote view never shoots from the body), and no item is in use. The last one is vanilla's rule
     * for the attack key (no attack while an item is in use); the right click that fires cannot start while another
     * use is held either. Everything else (cooldown, round, locks, target) is the item's own use,
     * reached through vanilla {@code interactItem} exactly as a right click reached it.
     * 通过闸门的攻击按键是否使用手枪：没有界面、不是旁观者、镜头是玩家自己（遥控视角从不以本体开枪）、且没有物品正在使用。
     * 最后一条即原版攻击键的规则（物品使用中不攻击）；开枪的右键同样无法在另一次使用按住时开始。其余一切（冷却、
     * 对局、各种锁、目标）都由物品自己的使用决定，经原版 {@code interactItem} 到达，与右键时完全相同。
     */
    public static boolean usesOnPress(boolean screenOpen, boolean spectator, boolean cameraIsPlayer, boolean usingItem) {
        return !screenOpen && !spectator && cameraIsPlayer && !usingItem;
    }
}
