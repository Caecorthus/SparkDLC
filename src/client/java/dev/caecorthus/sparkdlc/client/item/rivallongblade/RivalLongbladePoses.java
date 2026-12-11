/*
 * Derived from StarRailExpress HumanoidModelRivalBladeMixin and ItemInHandRendererRivalBladeMixin at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.item.rivallongblade;

import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalBladesRules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;

/**
 * What decides the awakened Rival Longblade's pose in a hand, shared by the first- and third-person hooks. It reads
 * the stack (its form), the holder's item use and the synced combat state of {@code RivalBladesPlayerComponent}
 * (clash flag, parry window), never the holder's role. The blank blade is never posed here: it keeps vanilla's
 * animations. Order of precedence: clash, then guard, then a swing.
 *
 * <ul>
 * <li>Swing and clash are drawn on the main hand's blade (the hand that attacks; StarRailExpress drew them on any hand
 * holding the blade).</li>
 * <li>Guard: the item in use in that hand ({@code min(1, ticksUsing / 4)}), else the synced parry window, else, for the
 * local player's main hand, the predicted guard of {@link RivalLongbladeAnimations}; the largest wins, so the server's
 * confirmation does not drop a raised prediction to raise it again.</li>
 * </ul>
 *
 * 决定觉醒对立长刀在某只手中姿势的判定，第一人称与第三人称钩子共用。只读物品堆（形态）、持有者的物品使用与
 * {@code RivalBladesPlayerComponent} 同步的战斗状态（拼刀标记、格挡窗口），从不读取持有者的职业。白板长刀不在这里摆姿势，保持原版
 * 动画。优先级：拼刀，其次格挡，最后挥刀。
 *
 * <ul>
 * <li>挥刀与拼刀画在主手的刀上（出招的那只手；StarRailExpress 画在任何持刀的手上）。</li>
 * <li>格挡：这只手正在使用该物品（{@code min(1, 使用刻数 / 4)}），否则同步的格挡窗口，否则对本机玩家主手使用
 * {@link RivalLongbladeAnimations} 的预判格挡；取最大值，因此服务端确认时不会把已抬起的预判放下再抬起。</li>
 * </ul>
 */
public final class RivalLongbladePoses {
    /** Ticks for the guard to come fully up. / 格挡完全抬起所需刻数。 */
    private static final float GUARD_RAISE_TICKS = 4.0F;

    private RivalLongbladePoses() {
    }

    public static Hand handOf(LivingEntity holder, Arm arm) {
        return arm == holder.getMainArm() ? Hand.MAIN_HAND : Hand.OFF_HAND;
    }

    /** Whether {@code hand} holds an awakened longblade. / 这只手是否持有觉醒长刀。 */
    public static boolean awakenedIn(LivingEntity holder, Hand hand) {
        return RivalLongbladeItem.isAwakened(holder.getStackInHand(hand));
    }

    /** The holder's synced clash flag (players only). / 持有者同步的拼刀标记（仅玩家）。 */
    public static boolean inClash(LivingEntity holder) {
        if (!(holder instanceof PlayerEntity player)) {
            return false;
        }
        RivalBladesPlayerComponent combat = RivalBladesPlayerComponent.KEY.getNullable(player);
        return combat != null && combat.inClash();
    }

    /** Clash lock on this hand's blade. / 这只手的刀是否处于拼刀锁刃。 */
    public static boolean clashIn(LivingEntity holder, Hand hand) {
        return hand == Hand.MAIN_HAND && awakenedIn(holder, hand) && inClash(holder);
    }

    /**
     * Guard raise 0..1 of the blade in {@code hand}, or -1 when it is not guarding (a raise of 0 counts as none, so a
     * pose never pins the arm at rest).
     * {@code hand} 中刀的格挡抬起进度 0..1；不在格挡时为 -1（抬起为 0 视为没有，因此不会把手臂钉在静止位置）。
     */
    public static float guardRaise(LivingEntity holder, Hand hand, float tickDelta) {
        if (!awakenedIn(holder, hand)) {
            return -1.0F;
        }
        float raise = 0.0F;
        if (holder.isUsingItem() && holder.getActiveHand() == hand
                && RivalLongbladeItem.isAwakened(holder.getActiveItem())) {
            raise = Math.min(1.0F, (holder.getItemUseTime() + tickDelta) / GUARD_RAISE_TICKS);
        }
        if (raise < 1.0F && hand == Hand.MAIN_HAND && holder instanceof PlayerEntity player) {
            RivalBladesPlayerComponent combat = RivalBladesPlayerComponent.KEY.getNullable(player);
            long now = player.getWorld().getTime();
            if (combat != null && combat.parrying(now)) {
                long opened = combat.parryUntil() - RivalBladesRules.PARRY_WINDOW_TICKS;
                raise = Math.max(raise, Math.min(1.0F, (now - opened + tickDelta) / GUARD_RAISE_TICKS));
            }
            if (player == MinecraftClient.getInstance().player) {
                raise = Math.max(raise, RivalLongbladeAnimations.predictedGuardRaise());
            }
        }
        return raise > 0.0F ? raise : -1.0F;
    }

    /** Swing progress of the main hand's blade, or -1. / 主手刀的挥刀进度，没有时为 -1。 */
    public static float swingIn(LivingEntity holder, Hand hand) {
        if (hand != Hand.MAIN_HAND || !awakenedIn(holder, hand)) {
            return -1.0F;
        }
        return RivalLongbladeAnimations.swingProgress(holder.getUuid());
    }

    /** Whether vanilla's swing motion is replaced on this hand's blade (a swing or clash of ours runs). */
    public static boolean replacesVanillaSwing(LivingEntity holder, Hand hand) {
        return clashIn(holder, hand) || swingIn(holder, hand) >= 0.0F;
    }

    /** Whether {@code stack} is the awakened form. / 物品堆是否为觉醒形态。 */
    public static boolean isAwakened(ItemStack stack) {
        return RivalLongbladeItem.isAwakened(stack);
    }

    public static float tickDelta() {
        return MinecraftClient.getInstance().getRenderTickCounter().getTickDelta(false);
    }
}
