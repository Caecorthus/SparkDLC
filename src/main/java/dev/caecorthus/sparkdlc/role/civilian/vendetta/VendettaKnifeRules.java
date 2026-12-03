package dev.caecorthus.sparkdlc.role.civilian.vendetta;

/**
 * Pure server validation rules for the one-use Vendetta knife. / 仇杀客一次性复仇刀的纯服务端校验规则。
 *
 * <p>Any holder (owner 2026-12-01, "凡是单独作为物品永远不绑定角色"). The knife is an item, so a living participant
 * who holds one stabs with it like a knife, once: any living player in reach, and the blow that costs a kill uses the
 * knife up. The revenge is the Vendetta's skill and stays hers: Wathe records her dead, so the item's "alive" gate
 * would refuse her, and her bond lets her stab instead, only at her bound killer and once per round
 * ({@link #wields}). Nobody else is refused by that reading of her bond.</p>
 *
 * <p>任何持有者（所有者 2026-12-01，“凡是单独作为物品永远不绑定角色”）。复仇刀是一件物品，因此持有它的存活参与者可以像用小刀
 * 一样用它刺一次：距离内任意存活玩家，付出击杀代价的那一击会用掉这把刀。复仇是仇杀客的技能，仍属于她：Wathe 把她记为死亡，物品的
 * “存活”门槛本会拒绝她，而她的绑定让她得以刺出——只能刺向绑定的凶手，每局一次（{@link #wields}）。读取她的绑定不会拒绝其他
 * 任何人。</p>
 */
public final class VendettaKnifeRules {
    public static final int MINIMUM_HOLD_TICKS = 10;
    public static final double MAX_RANGE = 3.0D;

    private VendettaKnifeRules() {
    }

    /**
     * Who may stab {@code target} with the knife: a living participant, at anybody; or an active Vendetta, at her
     * bound killer while her once-per-round knife is unspent.
     * 谁可以用这把刀刺向目标：存活的参与者，可刺向任何人；或激活的仇杀客，在每局一次的刀尚未用掉时刺向她绑定的凶手。
     */
    public static boolean wields(boolean livingHolder, boolean activeVendetta, boolean knifeAvailable,
                                 boolean boundTarget) {
        return activeVendetta ? knifeAvailable && boundTarget : livingHolder;
    }

    /**
     * Whether the stray sweep leaves a holder's knife alone: the Vendetta entitled to it (her copy is reconciled), and
     * any living participant (owner 2026-12-01: only a holder who is not playing and alive loses an item).
     * 残留清理是否不动某名持有者的刀：有权持刀的仇杀客（她的那一把会被校正），以及任何存活的参与者（所有者 2026-12-01：
     * 只有不在局或未存活的持有者才会失去物品）。
     */
    public static boolean keepsKnife(boolean entitledVendetta, boolean livingHolder) {
        return entitledVendetta || livingHolder;
    }

    public static boolean canAttempt(
            boolean livingHolder,
            boolean activeVendetta,
            boolean knifeAvailable,
            boolean holdingKnife,
            boolean boundTarget,
            boolean targetAlive,
            int heldTicks,
            double squaredDistance,
            boolean hasLineOfSight
    ) {
        return wields(livingHolder, activeVendetta, knifeAvailable, boundTarget)
                && holdingKnife
                && targetAlive
                && heldTicks >= MINIMUM_HOLD_TICKS
                && Double.isFinite(squaredDistance)
                && squaredDistance <= MAX_RANGE * MAX_RANGE
                && hasLineOfSight;
    }

    public static boolean confirmedDeath(boolean deadBefore, boolean deadAfter) {
        return !deadBefore && deadAfter;
    }
}
