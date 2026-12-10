/*
 * Derived from StarRailExpress TomatoItem at commit 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.tomato;

import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * The Tomato's numbers and pure decisions, both sides (西红柿, owner 2026-12-09, adapted from StarRailExpress). The
 * Tomato is an item of no role (owner 2026-12-01: items are never bound to a role): every rule here reads the stack,
 * the round state and the player's locks, never a role.
 * 西红柿的数值与纯判定，两端可用（所有者 2026-12-09，改编自 StarRailExpress）。西红柿不属于任何职业（所有者 2026-12-01：物品永不绑定
 * 职业）：这里的每条规则只读物品、回合状态与玩家身上的锁，从不读职业。
 */
public final class TomatoRules {
    /** StarRailExpress {@code THROW_SPEED} and its inaccuracy. / StarRailExpress 的出手速度与散布。 */
    public static final float THROW_SPEED = 2.35F;
    public static final float THROW_DIVERGENCE = 0.4F;
    /** 20 s on the Tomato item after a throw, a hit received and a trip over one. / 投出、被砸中、被绊倒后西红柿物品冷却 20 秒。 */
    public static final int COOLDOWN_TICKS = 20 * 20;
    /** A ground tomato trips whoever walks over it for 2 s. / 地上的西红柿把走过的人绊倒 2 秒。 */
    public static final int GROUND_TRIP_TICKS = 2 * 20;
    /** Tomato sauce over the screen of a player it hit: 3 s. / 被砸中者屏幕上的番茄酱：3 秒。 */
    public static final int SAUCE_TICKS = 3 * 20;
    /** A tomato that has just landed trips nobody for this long … / 刚落地的西红柿在这么多刻内不绊倒任何人…… */
    public static final int LAND_GRACE_TICKS = 8;
    /** … and its own thrower for this long. / ……对投掷者本人则是这么多刻。 */
    public static final int THROWER_GRACE_TICKS = 20;
    /** A landed tomato keeps this share of its flight velocity. / 落地的西红柿保留飞行速度的这一比例。 */
    public static final double LANDING_VELOCITY_SHARE = 0.15D;
    /** Slowness IV while tripped. / 摔倒期间缓慢 IV。 */
    public static final int TRIP_SLOWNESS_AMPLIFIER = 3;

    /**
     * Who the Tomato's round rules apply to (thrower, target, walker): alive, connected, playing, survival or
     * adventure, in an ACTIVE round, not an active Wraith. No role gate. Outside it a tomato is an ordinary item.
     * 西红柿的回合规则适用于谁（投掷者、目标、行人）：存活、在线、在局、生存或冒险模式、ACTIVE 对局、非激活冤魂。不检查职业。除此之外
     * 西红柿只是普通物品。
     */
    public static final RoundParticipants.Profile PARTICIPANT = RoundParticipants.LIVING_SURVIVOR.then(
            RoundParticipants.Gate.STATUS_ACTIVE, RoundParticipants.Gate.NOT_ACTIVE_WRAITH);

    private TomatoRules() {
    }

    public static boolean isTomato(ItemStack stack) {
        return stack != null && stack.getItem() instanceof TomatoItem;
    }

    /**
     * Both sides: {@code player} may throw {@code stack} now: a tomato off cooldown, the participant profile, no
     * input hold (a stun, a rope, a noose, a tomato form: {@code ControlExpertStun.isStunned}) and no trait weapon
     * lock. The client asks it before it lets the drop key through, the server before every throw.
     * 两端：{@code player} 此刻能否投出 {@code stack}：是不在冷却中的西红柿、满足参与者档案、没有输入定身（眩晕、绳索、套绳、西红柿
     * 形态：{@code ControlExpertStun.isStunned}）且无词条武器锁。客户端在放行丢弃键前询问，服务端在每次投掷前询问。
     */
    public static boolean mayThrow(PlayerEntity player, ItemStack stack) {
        return holdsThrowable(player, stack)
                && !player.getItemCooldownManager().isCoolingDown(stack.getItem())
                && !ControlExpertStun.isStunned(player)
                && !SparkTraitsApi.blocksWeaponAction(player, stack);
    }

    /**
     * Both sides: the drop key of {@code player} with {@code stack} in the main hand belongs to the throw (so it never
     * drops the tomato, whether the throw then happens or not): a tomato held by a participant.
     * 两端：{@code player} 主手持 {@code stack} 时丢弃键归投掷所有（因此无论是否真的投出都不会把西红柿丢下）：参与者手持西红柿。
     */
    public static boolean holdsThrowable(PlayerEntity player, ItemStack stack) {
        return isTomato(stack) && PARTICIPANT.test(player);
    }

    /**
     * Whether a ground tomato of age {@code itemAge} trips and is taken by a walker: past the landing grace (the
     * longer one for its own thrower), the walker not held, and a shown slot free to receive it.
     * 年龄为 {@code itemAge} 的地上西红柿是否绊倒行人并被其捡起：已过落地宽限（投掷者本人更长）、行人未被定身，且有可见空槽接收。
     */
    public static boolean walkOverTrips(int itemAge, boolean walkerIsThrower, boolean walkerHeld, boolean hasRoom) {
        int grace = walkerIsThrower ? THROWER_GRACE_TICKS : LAND_GRACE_TICKS;
        return itemAge >= grace && !walkerHeld && hasRoom;
    }
}
