package dev.caecorthus.sparkdlc.role.killer.hunter;

import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * What a trap does to the legs and feet with health mode on (owner 2026-12-01; the foot the same day, with the feet),
 * called by {@link HunterPlayerComponent#applyTrapInjury} for a player the body pool covers. One leg is chosen
 * ({@link #pickLeg}): a leg that can still fracture (neither fractured nor destroyed), at random when both can; when
 * neither can, either leg at random. The foot is the one on that leg's side ({@link #footOf}), whatever its own state.
 * The leg and the foot fracture (unless Bone Setting absorbed the fracture: one catch, one decision, so it spares both
 * or neither; a foot already fractured or destroyed does not fracture again), and then the leg takes
 * {@link HunterRules#TRAP_LEG_DAMAGE_POINTS} and the foot {@link HunterRules#TRAP_FOOT_DAMAGE_POINTS}, each on itself
 * alone, through no armour and down to zero at most ({@link BodyConditions#strain}: contained, asked of no shield or
 * immunity, never a wound). So the trap rolls no random bleeding or fracture on top of its guaranteed ones, and since
 * neither a leg nor a foot is a vital part the hit can never kill; the trap's catch already passed its own catch rules
 * ({@code HunterTrapEntity#canCatch}).
 * 血量模式开启时捕兽夹对腿与脚造成的伤害（所有者 2026-12-01；脚于同日随双脚加入），由 {@link HunterPlayerComponent#applyTrapInjury}
 * 对部位血量池覆盖的玩家调用。先选一条腿（{@link #pickLeg}）：优先选仍能骨折的腿（既未骨折也未损毁），两条都能时随机；两条都
 * 不能时任选一条随机。脚是这条腿同侧的那只（{@link #footOf}），不论脚自身的状态。腿与脚都骨折（除非正骨吸收了骨折：一次夹住，
 * 一次判定，因此要么两者都免、要么都不免；已骨折或已损毁的脚不会再次骨折），然后腿受到 {@link HunterRules#TRAP_LEG_DAMAGE_POINTS}
 * 点、脚受到 {@link HunterRules#TRAP_FOOT_DAMAGE_POINTS} 点伤害，各自只作用于自身，不计护甲、最多扣到零（{@link BodyConditions#strain}：
 * 受限写入，不询问任何护盾或免疫，绝不算作伤口）。因此捕兽夹不会在必然的骨折之外再掷随机出血或骨折；腿与脚都不是要害部位，
 * 这一击永远不会致死；能否夹住已由捕兽夹自己的规则判定过（{@code HunterTrapEntity#canCatch}）。
 */
public final class HunterTrapLegInjury {
    private HunterTrapLegInjury() {
    }

    /**
     * Server only: injures one leg of {@code player} and the foot on its side as the class comment says;
     * {@code fracture} false when Bone Setting absorbed the fracture, {@code pickRight} the coin of a random choice.
     * Returns the leg.
     * 仅服务端：按类注释伤害 {@code player} 的一条腿及其同侧的脚；正骨吸收骨折时 {@code fracture} 为 false，{@code pickRight}
     * 是随机选择用的硬币。返回被选中的腿。
     */
    static BodyPart apply(ServerPlayerEntity player, boolean fracture, boolean pickRight) {
        BodyPart leg = pickLeg(!BodyConditions.isImpaired(player, BodyPart.LEFT_LEG),
                !BodyConditions.isImpaired(player, BodyPart.RIGHT_LEG), pickRight);
        BodyPart foot = footOf(leg);
        if (fracture) {
            BodyConditions.fracture(player, leg);
            BodyConditions.fracture(player, foot);
        }
        BodyConditions.strain(player, leg, HunterRules.TRAP_LEG_DAMAGE_POINTS);
        BodyConditions.strain(player, foot, HunterRules.TRAP_FOOT_DAMAGE_POINTS);
        return leg;
    }

    /**
     * The leg a trap injures: the one leg that can still fracture, else {@code pickRight} decides between both.
     * 捕兽夹伤害的腿：只有一条腿仍能骨折时选它，否则由 {@code pickRight} 在两条腿之间决定。
     */
    public static BodyPart pickLeg(boolean leftCanFracture, boolean rightCanFracture, boolean pickRight) {
        if (leftCanFracture != rightCanFracture) {
            return leftCanFracture ? BodyPart.LEFT_LEG : BodyPart.RIGHT_LEG;
        }
        return pickRight ? BodyPart.RIGHT_LEG : BodyPart.LEFT_LEG;
    }

    /** The foot on {@code leg}'s side. / {@code leg} 同侧的脚。 */
    public static BodyPart footOf(BodyPart leg) {
        return switch (leg) {
            case LEFT_LEG -> BodyPart.LEFT_FOOT;
            case RIGHT_LEG -> BodyPart.RIGHT_FOOT;
            default -> throw new IllegalArgumentException("not a leg: " + leg);
        };
    }
}
