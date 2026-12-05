package dev.caecorthus.sparkdlc.client.role.killer.serialkiller;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * The Serial Killer's second pistol on the client: one press fires the main-hand pistol, and while that one cools down
 * the same press fires the left pistol in the off hand instead, so the pair fires twice per cooldown. Both fire buttons
 * ask this ({@code client.item.pistol.PistolLeftClick}): the right click from a {@code doItemUse} hook
 * ({@code PistolRightClickMixin}, where the rule sat as {@code SerialKillerClientUseMixin} until 2026-12-03), and the
 * left click before it picks the hand. The server takes the hand from {@code SerialPistolShootC2SPayload} and checks
 * each pistol's own cooldown, as before.
 *
 * <p>Decided by the two pistols in the two hands alone, never by the role or by psycho mode: whoever holds both fires
 * both (owner 2026-11-30: use never reads the role).</p>
 *
 * 连环杀手的第二把手枪（客户端）：一次按键开主手枪；主手枪冷却期间，同一次按键改为开副手的左手枪，因此一对手枪在每个冷却内
 * 开两枪。两种开火键都询问本类（{@code client.item.pistol.PistolLeftClick}）：右键在 {@code doItemUse} 钩子
 * （{@code PistolRightClickMixin}；2026-12-03 之前该规则是 {@code SerialKillerClientUseMixin}）中，左键在选手之前。
 * 服务端照旧从 {@code SerialPistolShootC2SPayload} 读取手，
 * 并检查每把枪各自的冷却。
 *
 * <p>只看两只手上的两把手枪，不看身份也不看疯魔：谁同时持有两把，谁就能双枪开火（负责人 2026-11-30：使用从不读取身份）。</p>
 */
public final class SerialPistolDualFire {
    private SerialPistolDualFire() {
    }

    /**
     * True when this press belongs to the off-hand left pistol: the main hand holds the serial pistol, the off hand the
     * left one, and the main one is cooling down.
     * 本次按键应交给副手左手枪时为 true：主手持连环手枪、副手持左手枪，且主手枪正在冷却。
     */
    public static boolean firesOffHand(PlayerEntity player) {
        ItemStack main = player.getMainHandStack();
        ItemStack off = player.getOffHandStack();
        return main.isOf(SparkDlcItems.serialPistol())
                && off.isOf(SparkDlcItems.serialLeftPistol())
                && player.getItemCooldownManager().isCoolingDown(main.getItem());
    }
}
