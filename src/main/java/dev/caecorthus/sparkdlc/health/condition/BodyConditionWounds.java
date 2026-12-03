package dev.caecorthus.sparkdlc.health.condition;

import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.BodyWoundListener;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;

/**
 * The wounds of one server tick and their rolls. As a {@link BodyWoundListener} it gathers, per victim, per part and
 * per {@link BodyWoundKind}, the body points every landed hit really took and the player who answers for the latest
 * of them; {@link #settle()} (the end of the server tick, {@link BodyConditionService}) then rolls ONCE per
 * (victim, part, kind) on the sum ({@link BodyConditionRules}): a blast's thousand rays, a shotgun's pellets or two
 * stabs in the same tick are one roll each. A bleed roll is drawn only for a kind that can bleed on a part that is not
 * destroyed when it is rolled, and acts on that part's own tier (bleeding is per part,
 * {@link BodyConditionRules#tierAfter}); a fracture roll only for a limb that is neither fractured nor destroyed when
 * it is rolled, with more than 5 points lost to that kind.
 * Only victims the pool covers ({@link BodyDamageService#applies}) at the hit and at the roll are rolled for.
 *
 * <p>Each gathered hit is one {@link Wound}: who answers for it, its death reason, and what it owes on a bleed-out
 * ({@link #owe}, which a weapon calls right after its hit returned and so before the roll at the end of the tick).
 * The latest hit on a (part, kind) owns that roll, and a positive roll hands credit, cause and debt to the part
 * together ({@link BodyConditionComponent#applyBleedRoll}).</p>
 *
 * <p>The random numbers come from the {@link Random} it is built with: the service builds one instance with an
 * unseeded one, and a test builds its own instance with a {@code Random} of its own and feeds it directly.</p>
 *
 * 一个服务端刻内的伤口及其掷骰。作为 {@link BodyWoundListener}，它按受害者、部位与 {@link BodyWoundKind} 汇总每次落下的受击
 * 实际扣除的部位伤害点数，以及为其中最近一击负责的玩家；随后 {@link #settle()}（服务端刻结束时，{@link BodyConditionService}）
 * 对每个（受害者、部位、类别）按总和只掷一次骰（{@link BodyConditionRules}）：爆炸的一千条射线、霰弹枪的弹丸或同一刻内的两次
 * 刺击，各自都只掷一次。只有可能出血的类别、且掷骰时未损毁的部位才掷出血骰，结果作用于该部位自己的等级（出血按部位计，
 * {@link BodyConditionRules#tierAfter}）；只有掷骰时既未骨折也未损毁、且因该类别失去超过 5 点的肢体才掷骨折骰。
 * 只为受击时与掷骰时都被血量池覆盖（{@link BodyDamageService#applies}）的受害者掷骰。
 *
 * <p>汇总的每一击是一个 {@link Wound}：由谁负责、其死因，以及它在流血致死时欠下的后果（{@link #owe}，武器在其受击返回之后立即
 * 调用，因此先于刻末的掷骰）。某个（部位、类别）上最近的一击拥有该次掷骰，掷骰为正时把归属、起因与欠下的后果一并交给该部位
 * （{@link BodyConditionComponent#applyBleedRoll}）。</p>
 *
 * <p>随机数来自构造时传入的 {@link Random}：服务用一个未设种子的实例构造一份；测试用自己的 {@code Random} 构造自己的实例并直接
 * 向其输入。</p>
 */
public final class BodyConditionWounds implements BodyWoundListener {
    private static final BodyPart[] PARTS = BodyPart.values();
    private static final BodyWoundKind[] KINDS = BodyWoundKind.values();

    private final Random random;
    private final Map<UUID, Pending> pending = new LinkedHashMap<>();

    public BodyConditionWounds(Random random) {
        this.random = Objects.requireNonNull(random, "random");
    }

    @Override
    public void onWound(BodyHit hit, int[] lost) {
        ServerPlayerEntity victim = hit.victim();
        if (hit.condition() || !BodyDamageService.applies(victim)) {
            return;
        }
        int kind = BodyWoundKinds.kindOf(hit).ordinal();
        Pending wounds = pending.computeIfAbsent(victim.getUuid(), uuid -> new Pending());
        wounds.victim = victim;
        ServerPlayerEntity killer = hit.killer();
        Wound wound = new Wound(killer == null || killer == victim ? null : killer, hit.deathReason(), hit);
        wounds.latest = wound;
        for (BodyPart part : PARTS) {
            int points = lost[part.ordinal()];
            if (points > 0) {
                int slot = kind * PARTS.length + part.ordinal();
                wounds.lost[slot] += points;
                wounds.by[slot] = wound;
            }
        }
    }

    /**
     * Hands over what {@code attacker}'s hit on {@code victim} owes if the victim dies of the bleeding it caused
     * ({@link BleedOutDebt}). It is attached to the latest wound gathered for the victim, when {@code attacker}
     * answers for that wound; so it is called right after the hit returned, for a hit that landed, and before the end
     * of the tick. Several calls for one hit add up in order. Nothing is kept when no such wound waits (the hit did
     * not land, or its victim is not covered), nor when that wound's roll starts no bleeding.
     * 交出 {@code attacker} 对 {@code victim} 的一击在受害者因其引发的出血而死时欠下的后果（{@link BleedOutDebt}）。它被挂在为该
     * 受害者汇总的最近一处伤口上，前提是该伤口由 {@code attacker} 负责；因此要在受击返回之后立即调用，针对确实落下的一击，且在
     * 刻末之前。针对同一击的多次调用按顺序累加。没有这样的伤口在等待时（这一击没有落下，或受害者不在覆盖范围内）什么都不保留，
     * 该伤口的掷骰没有引发出血时同样如此。
     */
    public void owe(ServerPlayerEntity attacker, ServerPlayerEntity victim, Runnable consequence) {
        Objects.requireNonNull(consequence, "consequence");
        Pending wounds = pending.get(victim.getUuid());
        if (wounds == null || wounds.latest == null || wounds.latest.by != attacker) {
            return;
        }
        wounds.latest.owe(consequence);
    }

    /**
     * Hands over what {@code hit} owes if its victim dies of the bleeding this very hit caused ({@link BleedOutDebt}):
     * attached to the wound gathered for that hit, when somebody other than the victim answers for it. Nothing is kept
     * when no wound of that hit waits. / 交出 {@code hit} 在其受害者因这一击本身引发的出血而死时欠下的后果
     * （{@link BleedOutDebt}）：挂在为这一击汇总的伤口上，前提是有受害者以外的人为它负责。没有这一击的伤口在等待时什么都不保留。
     */
    public void owe(BodyHit hit, Runnable consequence) {
        Objects.requireNonNull(consequence, "consequence");
        Pending wounds = pending.get(hit.victim().getUuid());
        if (wounds == null) {
            return;
        }
        Wound wound = wounds.latest != null && wounds.latest.hit == hit ? wounds.latest : null;
        for (int slot = 0; wound == null && slot < wounds.by.length; slot++) {
            if (wounds.by[slot] != null && wounds.by[slot].hit == hit) {
                wound = wounds.by[slot];
            }
        }
        if (wound != null && wound.by != null) {
            wound.owe(consequence);
        }
    }

    /** Whether wounds wait for {@link #settle()}. / 是否有伤口等待 {@link #settle()}。 */
    public boolean hasPending() {
        return !pending.isEmpty();
    }

    /**
     * Rolls every wound gathered since the last call and forgets them; a wound landed while it runs waits for the
     * next call. / 对上次调用以来汇总的每个伤口掷骰并将其清空；执行期间落下的伤口等待下一次调用。
     */
    public void settle() {
        if (pending.isEmpty()) {
            return;
        }
        List<Pending> due = new ArrayList<>(pending.values());
        pending.clear();
        for (Pending wounds : due) {
            roll(wounds);
        }
    }

    private void roll(Pending wounds) {
        ServerPlayerEntity victim = wounds.victim;
        if (victim.isRemoved() || !BodyDamageService.applies(victim)) {
            return;
        }
        BodyConditionComponent condition = BodyConditionComponent.KEY.get(victim);
        BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
        for (BodyPart part : PARTS) {
            for (BodyWoundKind kind : KINDS) {
                int slot = kind.ordinal() * PARTS.length + part.ordinal();
                int lost = wounds.lost[slot];
                if (lost <= 0) {
                    continue;
                }
                // A part at 0 has nothing left to bleed (the tick would stop it at once).
                // 为 0 的部位已无血可流（出血跳伤也会立即让它止住）。
                if (BodyConditionRules.canBleed(kind) && body.health(part) > 0) {
                    Wound wound = wounds.by[slot];
                    condition.applyBleedRoll(part, BodyConditionRules.bleedRoll(kind, lost, random.nextDouble()),
                            wound == null || wound.by == null ? null : wound.by.getUuid(),
                            wound == null ? null : wound.cause, wound == null ? null : wound.debt);
                }
                if (BodyConditionRules.isLimb(part) && !condition.isFractured(part) && body.health(part) > 0
                        && lost > BodyConditionRules.FRACTURE_THRESHOLD_POINTS
                        && BodyConditionRules.fractures(kind, lost, random.nextDouble())) {
                    condition.setFractured(part, true);
                }
            }
        }
        // One packet for every part this victim's rolls changed. / 本受害者的掷骰改变的所有部位只发一个数据包。
        condition.flushSync();
    }

    /** One victim's wounds of this tick, indexed {@code kind * parts + part}. / 一名受害者本刻的伤口，下标为 {@code kind * parts + part}。 */
    private static final class Pending {
        @Nullable ServerPlayerEntity victim;
        final int[] lost = new int[KINDS.length * PARTS.length];
        /** The latest hit on each slot. / 每个下标上最近的一击。 */
        final @Nullable Wound[] by = new Wound[KINDS.length * PARTS.length];
        /** The latest hit gathered for this victim, the one {@link #owe} speaks of. / 为该受害者汇总的最近一击，即 {@link #owe} 所指的那一击。 */
        @Nullable Wound latest;
    }

    /** One gathered hit: who answers for it, its death reason, what it owes on a bleed-out. / 汇总的一击：由谁负责、其死因、流血致死时欠下的后果。 */
    private static final class Wound {
        final @Nullable ServerPlayerEntity by;
        final Identifier cause;
        /** The hit itself, for the debts it declared ({@link #owe(BodyHit, Runnable)}). / 这一击本身，用于它声明的欠账。 */
        final BodyHit hit;
        @Nullable BleedOutDebt debt;

        Wound(@Nullable ServerPlayerEntity by, Identifier cause, BodyHit hit) {
            this.by = by;
            this.cause = cause;
            this.hit = hit;
        }

        void owe(Runnable consequence) {
            if (debt == null) {
                debt = new BleedOutDebt(Objects.requireNonNull(by, "by"));
            }
            debt.add(consequence);
        }
    }
}
