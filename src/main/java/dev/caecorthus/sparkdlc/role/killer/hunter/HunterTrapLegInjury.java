package dev.caecorthus.sparkdlc.role.killer.hunter;

import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * What a trap does to the legs with health mode on (owner 2026-12-01), called by
 * {@link HunterPlayerComponent#applyTrapInjury} for a player the body pool covers. One leg is chosen
 * ({@link #pickLeg}): a leg that can still fracture (neither fractured nor destroyed), at random when both can; when
 * neither can, either leg at random. That leg fractures (unless Bone Setting absorbed the fracture) and then takes
 * {@link HunterRules#TRAP_LEG_DAMAGE_POINTS} on itself alone, through no armour and down to zero at most
 * ({@link BodyConditions#strain}: contained, asked of no shield or immunity, never a wound). So the trap rolls no
 * random bleeding or fracture on top of its guaranteed one, and since a leg is no vital part the hit can never kill;
 * the trap's catch already passed its own catch rules ({@code HunterTrapEntity#canCatch}).
 * 血量模式开启时捕兽夹对腿造成的伤害（所有者 2026-12-01），由 {@link HunterPlayerComponent#applyTrapInjury} 对部位血量池覆盖的
 * 玩家调用。先选一条腿（{@link #pickLeg}）：优先选仍能骨折的腿（既未骨折也未损毁），两条都能时随机；两条都不能时任选一条随机。
 * 这条腿骨折（除非正骨吸收了骨折），然后只对这条腿造成 {@link HunterRules#TRAP_LEG_DAMAGE_POINTS} 点伤害，不计护甲、最多扣到零
 * （{@link BodyConditions#strain}：受限写入，不询问任何护盾或免疫，绝不算作伤口）。因此捕兽夹不会在必然的骨折之外再掷随机出血或
 * 骨折；腿不是要害部位，这一击永远不会致死；能否夹住已由捕兽夹自己的规则判定过（{@code HunterTrapEntity#canCatch}）。
 */
public final class HunterTrapLegInjury {
    private HunterTrapLegInjury() {
    }

    /**
     * Server only: injures one leg of {@code player} as the class comment says; {@code fracture} false when Bone
     * Setting absorbed the fracture, {@code pickRight} the coin of a random choice. Returns the leg.
     * 仅服务端：按类注释伤害 {@code player} 的一条腿；正骨吸收骨折时 {@code fracture} 为 false，{@code pickRight} 是随机选择用的
     * 硬币。返回被选中的腿。
     */
    static BodyPart apply(ServerPlayerEntity player, boolean fracture, boolean pickRight) {
        BodyPart leg = pickLeg(!BodyConditions.isImpaired(player, BodyPart.LEFT_LEG),
                !BodyConditions.isImpaired(player, BodyPart.RIGHT_LEG), pickRight);
        if (fracture) {
            BodyConditions.fracture(player, leg);
        }
        BodyConditions.strain(player, leg, HunterRules.TRAP_LEG_DAMAGE_POINTS);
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
}
