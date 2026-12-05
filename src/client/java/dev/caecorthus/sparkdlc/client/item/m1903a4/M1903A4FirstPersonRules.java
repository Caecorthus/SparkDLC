package dev.caecorthus.sparkdlc.client.item.m1903a4;

/**
 * Pure gates for the M1903A4 first-person pose while the rifle is raised (held up with the use key; owner 2026-12-05:
 * raising opens the scope and no longer charges a shot, left click fires). Both mixins key on the stack, player and
 * hand vanilla's {@code renderFirstPersonItem} is drawing, never on the local player's own hands, so the other hand
 * and any other rendered player keep vanilla's pose. While the scope view is up the scope module hides the hand, so
 * these poses are seen only when a raised rifle's hand is still drawn (for example with a screen open).
 * M1903A4 举枪（按住使用键举起；所有者 2026-12-05：举枪即开镜，不再为射击蓄力，左键开火）时第一人称姿势的纯逻辑判定。两个
 * mixin 都按原版 {@code renderFirstPersonItem} 正在绘制的物品、玩家与手判断，而不是按本地玩家自己的手，因此另一只手以及
 * 任何其他被渲染的玩家都保持原版姿势。开镜视角生效时开镜模块会隐藏手，因此只有举枪而手仍被绘制时（例如打开了界面）才会看到
 * 这些姿势。
 */
public final class M1903A4FirstPersonRules {
    /**
     * Vanilla bow pull time. The rifle keeps the bow use action, so raising it plays vanilla's 20-tick bow pull as the
     * raise animation; from here on the rifle is fully up.
     * 原版弓的拉满时间。步枪保留弓的使用动作，因此举枪时原版 20 刻的拉弓动画就是举枪动画；此后视为步枪已完全举起。
     */
    public static final int RAISE_TICKS = 20;

    private M1903A4FirstPersonRules() {
    }

    /**
     * The rendered stack is the rifle the player is holding raised in this very hand. / 正在渲染的物品就是玩家正用这只手举着的步枪。
     */
    public static boolean raisedRenderedRifle(boolean renderedRifle, boolean usingItem, boolean activeHandIsRendered) {
        return renderedRifle && usingItem && activeHandIsRendered;
    }

    /**
     * The aimed pose: the rendered rifle is raised in the main hand (the rifle is raised and fired from the main hand
     * only). / 瞄准姿势：正在渲染的步枪正在主手举着（步枪只能用主手举起与开火）。
     */
    public static boolean aimPose(boolean renderedRifle, boolean renderedMainHand, boolean usingItem,
                                  boolean activeHandIsRendered) {
        return renderedMainHand && raisedRenderedRifle(renderedRifle, usingItem, activeHandIsRendered);
    }

    /**
     * The bow sway is dropped once the rendered rifle is fully up; while it is still coming up, vanilla's sway stays.
     * 正在渲染的步枪完全举起后取消弓的摆动；仍在举起过程中时保留原版摆动。
     */
    public static boolean holdsSteady(boolean renderedRifle, boolean usingItem, boolean activeHandIsRendered,
                                      int useTicks) {
        return raisedRenderedRifle(renderedRifle, usingItem, activeHandIsRendered) && useTicks >= RAISE_TICKS;
    }
}
