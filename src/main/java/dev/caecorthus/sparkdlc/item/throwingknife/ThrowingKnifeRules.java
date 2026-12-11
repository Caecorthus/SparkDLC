/*
 * Derived from StarRailExpress ThrowingKnife and ModPacketsReciever at commit
 * 398b503c46e278a11b310343c47264121cebacea (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.throwingknife;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * The Throwing Knife's numbers and its one "may throw" rule, both sides (the client asks it before it lets the drop key
 * through, the server before every throw). The rule reads the stack, the round state and the trait weapon lock, never
 * the holder's role (items are never bound to a role, owner 2026-12-01).
 * 飞刀的数值与唯一的“能否投掷”规则，两端通用（客户端在放行丢弃键之前询问，服务端在每次投掷之前询问）。规则只读取物品、
 * 对局状态与词条武器锁，从不读取持有者的职业（物品永远不绑定角色，所有者 2026-12-01）。
 */
public final class ThrowingKnifeRules {
    /**
     * The first held tick a release throws at: StarRailExpress throws when more than 8 ticks have passed
     * ({@code remainingUseTicks < getUseDuration - 8}), so tick 9. / 松手能投出的第一个按住刻：StarRailExpress 要求经过
     * 超过 8 刻（{@code remainingUseTicks < getUseDuration - 8}），即第 9 刻。
     */
    public static final int MIN_CHARGE_TICKS = 9;
    /** How long the knife may be held raised; only the charge above counts. / 飞刀最多能举多久；只有上面的蓄力有意义。 */
    public static final int MAX_USE_TICKS = 7200;
    /** StarRailExpress {@code shootFromRotation(..., 1.3f, 1.0f)}. / StarRailExpress 的出手速度与散布。 */
    public static final float SPEED = 1.3F;
    public static final float DIVERGENCE = 1.0F;
    /**
     * Health mode: what a knife lands on the part its flight enters, the shuriken's 8.5 (the closest thrown blade; the
     * shuriken itself was derived from StarRailExpress's throwing knife entity). Classic mode kills outright.
     * 血量模式：飞刀对其飞行轨迹进入的部位造成的伤害，与手里剑的 8.5 相同（最接近的投掷利刃；手里剑本身就源自 StarRailExpress
     * 的飞刀实体）。原模式直接击杀。
     */
    public static final float DAMAGE = 8.5F;
    /** A knife in the air or in a wall is gone after 8 s, as in StarRailExpress. / 飞行中或插在墙上的飞刀 8 秒后消失，与 StarRailExpress 一致。 */
    public static final int LIFETIME_TICKS = 8 * 20;

    /**
     * Who may throw: alive, connected, playing, survival or adventure, in an ACTIVE round, not an active Wraith. No
     * role gate. / 谁能投掷：存活、在线、在局、生存或冒险模式、ACTIVE 对局、非激活冤魂。不检查职业。
     */
    public static final RoundParticipants.Profile THROWER = RoundParticipants.LIVING_SURVIVOR.then(
            RoundParticipants.Gate.STATUS_ACTIVE, RoundParticipants.Gate.NOT_ACTIVE_WRAITH);

    private ThrowingKnifeRules() {
    }

    public static boolean isKnife(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ThrowingKnifeItem;
    }

    /** Whether a release after {@code heldTicks} throws. / 按住 {@code heldTicks} 刻后松手是否投出。 */
    public static boolean charged(int heldTicks) {
        return heldTicks >= MIN_CHARGE_TICKS;
    }

    /**
     * Both sides: {@code player} may throw {@code stack} now (a knife, the thrower profile, no trait weapon lock).
     * 两端：{@code player} 此刻能否投出 {@code stack}（是飞刀、满足投掷者档案、无词条武器锁）。
     */
    public static boolean mayThrow(PlayerEntity player, ItemStack stack) {
        return isKnife(stack) && THROWER.test(player) && !SparkTraitsApi.blocksWeaponAction(player, stack);
    }
}
