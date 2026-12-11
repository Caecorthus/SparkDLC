package dev.caecorthus.sparkdlc.attack;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * One classic kill attempt as an {@link Attack}: opened by the core's outer wrap around every
 * {@code GameFunctions.killPlayer} call ({@link ClassicKills}), from the attack a classic {@code Attacks.strike}
 * declared for that call or, without one, implicitly from the call's own arguments. Its protections answer it hook by
 * hook during the call ({@link #ask}), on ONE pierce budget for the whole call: its own pierce (the declared attack's,
 * else 0) raised by the pierce floors, set once when it opens. Every answer that stops it or spends a layer is
 * recorded on it, and the outcome ({@link #outcome()}) is read from those records once the call has returned.
 *
 * <p>An implicit attack shows what classic always meant: every classic kill names its reason, so it has a weapon
 * identity and is offered to shields (a protection that never answered some reasons still says so itself); its
 * source is a stand-in (the killer's attack, else a generic source), it has no origin, and it is forced when the call
 * is.</p>
 *
 * 作为 {@link Attack} 的一次原模式击杀尝试：由核心最外层的包装在每次 {@code GameFunctions.killPlayer} 调用外围打开
 * （{@link ClassicKills}），来源是原模式 {@code Attacks.strike} 为该调用声明的攻击，没有时由调用自身的参数隐式构造。其各项保护
 * 在调用期间由钩子逐个作答（{@link #ask}），整次调用共用<b>一份</b>穿透额度：自身穿透（声明攻击的，否则为 0）经穿透下限提升，
 * 打开时设定一次。每个挡下它或消耗一层的答复都记录在它身上，调用返回后从这些记录读出结局（{@link #outcome()}）。
 *
 * <p>隐式攻击体现原模式一贯的含义：原模式的每次击杀都命名了死因，因此它具有武器身份并交给护盾（从不应对某些死因的保护仍由它
 * 自己说明）；其来源是替代来源（凶手的攻击，否则为通用来源），没有来源位置，调用为强制时它也是强制的。</p>
 */
public final class ClassicAttack implements Attack {
    /** One recorded answer: which protection, at which stage, how its turn ended, and the layers it spent. / 一条记录。 */
    public record Answered(Identifier id, AttackScope.Stage stage, ProtectionDispatch.Stop stop, int layersSpent) {
    }

    /** What every view of one classic attack shares. / 同一次原模式攻击的各视图共享的状态。 */
    private static final class State {
        int pierce;
        int pierceLeft;
        int layersSpent;
        final List<Answered> answers = new ArrayList<>(2);
        @Nullable Answered stoppedBy;
        boolean died;
        @Nullable ClassicAttack repeat;
        /**
         * For the replay of a held attack: the index, in the immunity order, of the immunity that held it; that one and
         * every one before it have answered already. -1 otherwise. / 被扣住攻击的重放：扣住它的那项免疫在免疫顺序中的
         * 下标；它及其之前的每一项都已作答。否则为 -1。
         */
        int answeredThrough = -1;
        /**
         * Set by {@code AttackScope.runPastShields} during the call: this attack goes past every shield from then on,
         * as one declared {@code ignoringShields}. / 由 {@code AttackScope.runPastShields} 在调用期间设置：此后这次攻击越过
         * 所有护盾，与声明为 {@code ignoringShields} 的攻击相同。
         */
        boolean pastShields;
    }

    private final ServerPlayerEntity victim;
    private final @Nullable ServerPlayerEntity killer;
    private final Identifier deathReason;
    private final DamageSource source;
    private final boolean weapon;
    private final @Nullable Vec3d origin;
    private final boolean ignoresShields;
    private final boolean forced;
    private final @Nullable Attack declared;
    private final State state;

    private ClassicAttack(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason,
                          DamageSource source, boolean weapon, @Nullable Vec3d origin, boolean ignoresShields,
                          boolean forced, @Nullable Attack declared, State state) {
        this.victim = victim;
        this.killer = killer;
        this.deathReason = deathReason;
        this.source = source;
        this.weapon = weapon;
        this.origin = origin;
        this.ignoresShields = ignoresShields;
        this.forced = forced;
        this.declared = declared;
        this.state = state;
    }

    /**
     * Opens the classic attack of one {@code killPlayer(victim, …, killer, reason, force)} call: from {@code declared}
     * (what a classic strike declared for it) when given, implicitly otherwise; its budget is set here, once
     * ({@link Protections#pierceOf}). Not pushed anywhere: {@link ClassicKills} opens its frame.
     * 打开一次 {@code killPlayer(victim, …, killer, reason, force)} 调用的原模式攻击：给出 {@code declared}（原模式出手为它声明的
     * 攻击）时由它构造，否则隐式构造；额度在此设定一次（{@link Protections#pierceOf}）。不入栈：其帧由 {@link ClassicKills} 打开。
     */
    public static ClassicAttack open(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason,
                                     boolean force, @Nullable Attack declared) {
        return open(victim, killer, reason, force, declared, null);
    }

    /**
     * {@link #open(ServerPlayerEntity, ServerPlayerEntity, Identifier, boolean, Attack)} for the replay of a held
     * attack ({@code AttackScope.replayHeld}): the immunity registered as {@code answeredThrough} and every immunity
     * before it have answered the attack already and are not asked again ({@link #ask}); null opens an ordinary attack.
     * 用于被扣住攻击的重放（{@code AttackScope.replayHeld}）的
     * {@link #open(ServerPlayerEntity, ServerPlayerEntity, Identifier, boolean, Attack)}：以 {@code answeredThrough} 注册的免疫及其
     * 之前的每项免疫都已就这次攻击作答，不再被询问（{@link #ask}）；为 null 时打开一次普通攻击。
     */
    public static ClassicAttack open(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason,
                                     boolean force, @Nullable Attack declared, @Nullable Identifier answeredThrough) {
        Objects.requireNonNull(victim, "victim");
        Objects.requireNonNull(reason, "reason");
        DamageSource source;
        if (declared != null) {
            source = declared.source();
        } else if (killer != null) {
            source = victim.getDamageSources().playerAttack(killer);
        } else {
            source = victim.getDamageSources().generic();
        }
        State state = new State();
        // The attack's own pierce first, which the floors then raise. / 先是攻击自身的穿透，再由下限提升。
        state.pierce = declared == null ? 0 : Math.max(0, declared.pierce());
        // A declared attack that is not offered to shields (one that ignores them, or a condition's kill: ruling 1) is
        // not offered to them in classic either. / 未交给护盾的声明攻击（无视护盾的，或伤病状态的击杀：裁决 1）在原模式下
        // 同样不交给护盾。
        ClassicAttack attack = new ClassicAttack(victim, killer, reason, source,
                declared == null || declared.weapon(), declared == null ? null : declared.origin(),
                declared != null && (declared.ignoresShields() || !declared.offeredToShields()), force, declared,
                state);
        state.pierce = Math.max(0, Protections.pierceOf(attack));
        state.pierceLeft = state.pierce;
        if (answeredThrough != null) {
            state.answeredThrough = Protections.ids(AttackScope.Stage.IMMUNITIES).indexOf(answeredThrough);
            if (state.answeredThrough < 0) {
                throw new IllegalStateException("no immunity is registered under " + answeredThrough);
            }
        }
        return attack;
    }

    /**
     * This attack as a hook sees it, when the hook was handed another killer or reason than the call (a wrap inside the
     * call changed them): the same budget and records, the hook's killer and reason. / 钩子眼中的这次攻击（调用内部的包装
     * 改变了凶手或死因时）：同一份额度与记录，钩子收到的凶手与死因。
     */
    public ClassicAttack as(@Nullable ServerPlayerEntity hookKiller, Identifier hookReason) {
        if (hookKiller == killer && hookReason == deathReason) {
            return this;
        }
        return new ClassicAttack(victim, hookKiller, Objects.requireNonNull(hookReason, "hookReason"), source, weapon,
                origin, ignoresShields, forced, declared, state);
    }

    /**
     * Asks {@code protection} about this attack with the dispatcher's arithmetic on its one budget and records how its
     * turn ended; true when that ended the attack (voided, blocked, or absorbed with no pierce left). A shield is asked
     * only if the attack is offered to shields. The body of every classic protection hook, through
     * {@code ClassicProtection.cancels}.
     * 以分发器的算术、在这次攻击唯一的额度上询问 {@code protection}，并记录其作答如何结束；结束了这次攻击（判为无效、被挡下、
     * 或在没有剩余穿透时被吸收）时为 true。只有交给护盾的攻击才询问护盾。即每个原模式保护钩子的钩子体（经
     * {@code ClassicProtection.cancels}）。
     */
    public boolean ask(Protections.Entry protection) {
        if (protection.stage() == AttackScope.Stage.SHIELDS && !offeredToShields()) {
            return false;
        }
        // The replay of a held attack: the immunities up to the one that held it answered the attack when it was
        // first made, and stand down now (no protection is asked twice about one attack).
        // 被扣住攻击的重放：直到扣住它的那项为止的免疫在攻击最初发起时已作答，此刻让位（一次攻击的任何保护都不会被问两次）。
        if (protection.stage() == AttackScope.Stage.IMMUNITIES && state.answeredThrough >= 0
                && Protections.ids(AttackScope.Stage.IMMUNITIES).indexOf(protection.id()) <= state.answeredThrough) {
            return false;
        }
        ProtectionDispatch.Tally tally = new ProtectionDispatch.Tally(this::trySpendPierce);
        ProtectionDispatch.Stop stop = ProtectionDispatch.askOne(protection.rule(), this, tally);
        state.layersSpent += tally.layersSpent();
        if (stop != ProtectionDispatch.Stop.NONE || tally.layersSpent() > 0) {
            Answered answered = new Answered(protection.id(), protection.stage(), stop, tally.layersSpent());
            state.answers.add(answered);
            if (stop != ProtectionDispatch.Stop.NONE && state.stoppedBy == null) {
                state.stoppedBy = answered;
            }
        }
        return stop != ProtectionDispatch.Stop.NONE;
    }

    /** Spends one pierce of the attack's budget; true if one was left. / 花攻击额度中的一次穿透；有剩余时为 true。 */
    public boolean trySpendPierce() {
        if (state.pierceLeft > 0) {
            state.pierceLeft--;
            return true;
        }
        return false;
    }

    /**
     * From now on this attack goes past every shield, as one declared {@code ignoringShields}: no shield rule is
     * asked ({@link #ask}) and the native layers stand down for it as for the rope. Shared by every view of the attack
     * ({@link #as}). For {@code AttackScope.runPastShields} only.
     * 此后这次攻击越过所有护盾，与声明为 {@code ignoringShields} 的攻击相同：不询问任何护盾规则（{@link #ask}），原生护盾层像对
     * 绳索一样为它让位。这次攻击的每个视图（{@link #as}）共享。仅供 {@code AttackScope.runPastShields} 使用。
     */
    public void goPastShields() {
        state.pastShields = true;
    }

    /**
     * A native layer (one the mod does not own) asks one pierce of this attack: true, and the layer counts as spent,
     * if one was left. / 原生护盾层（本模组并不拥有的）向这次攻击要一次穿透：有剩余时为 true，该层记为已消耗。
     */
    public boolean pierceNativeLayer() {
        if (!trySpendPierce()) {
            return false;
        }
        state.layersSpent++;
        return true;
    }

    /**
     * A native layer took this attack whole (its native step stops the kill with no pierce left): recorded as the
     * shield-stage stop of the protection {@code id} that answers for that layer on the pool, so the outcome is
     * {@code ABSORBED} and the repeats are asked, as after any shield. Nothing when a protection stopped it already.
     * 原生护盾层整个接下了这次攻击（其原生步骤在没有剩余穿透时挡下击杀）：记录为该层在血量池上对应的保护 {@code id} 在护盾阶段的
     * 挡下，因此结局为 {@code ABSORBED}，并与任何护盾之后一样询问重复规则。已有保护挡下它时不做任何事。
     */
    public void nativeLayerHeld(Identifier id) {
        if (state.stoppedBy != null) {
            return;
        }
        Answered answered = new Answered(Objects.requireNonNull(id, "id"), AttackScope.Stage.SHIELDS,
                ProtectionDispatch.Stop.ABSORBED, 0);
        state.answers.add(answered);
        state.stoppedBy = answered;
    }

    /** What a classic strike declared for this call, or null for an implicit attack. / 原模式出手为此调用声明的攻击；隐式攻击为 null。 */
    public @Nullable Attack declared() {
        return declared;
    }

    /** The recorded answers, in the order they came. / 已记录的答复，按先后顺序。 */
    public List<Answered> answers() {
        return List.copyOf(state.answers);
    }

    /** The layers spent without stopping the attack. / 被消耗却没能挡下攻击的层数。 */
    public int layersSpent() {
        return state.layersSpent;
    }

    /** The pierce left of the attack's budget. / 攻击额度的剩余穿透。 */
    public int pierceLeft() {
        return state.pierceLeft;
    }

    /** The first answer that stopped the attack, or null. / 第一个挡下攻击的答复；没有则为 null。 */
    public @Nullable Answered stoppedBy() {
        return state.stoppedBy;
    }

    /**
     * Whether a shield took the attack whole: what asks the repeats. / 是否有护盾整个接下了这次攻击：据此询问重复规则。
     */
    public boolean shieldTookWhole() {
        Answered stop = state.stoppedBy;
        return stop != null && stop.stage() == AttackScope.Stage.SHIELDS
                && (stop.stop() == ProtectionDispatch.Stop.ABSORBED || stop.stop() == ProtectionDispatch.Stop.BLOCKED);
    }

    void finish(boolean died) {
        state.died = died;
    }

    void repeatedBy(ClassicAttack repeat) {
        state.repeat = repeat;
    }

    /**
     * What became of the attack, once its call has returned: the repeat's outcome when a repeat reached its kill, else
     * {@code ABSORBED} after a repeat; otherwise {@code LETHAL} when the victim died of the call, {@code VOIDED} or
     * {@code ABSORBED} when a recorded protection stopped it, and {@code LETHAL} (the kill ran) for anything else,
     * including a kill that a hook which is no registered protection or a death-saver took back. Never {@code WOUNDED}.
     * 调用返回后这次攻击的结局：重复走到了击杀时取重复的结局，重复之后否则为 {@code ABSORBED}；没有重复时，受害者因此次调用而死
     * 为 {@code LETHAL}，被已记录的保护挡下为 {@code VOIDED} 或 {@code ABSORBED}，其余一切（包括被并非已注册保护的钩子或救死
     * 机制取消的击杀）为 {@code LETHAL}（击杀已执行）。从不为 {@code WOUNDED}。
     */
    public AttackOutcome outcome() {
        if (state.repeat != null) {
            AttackOutcome again = state.repeat.outcome();
            return again.killRan() ? again : AttackOutcome.ABSORBED;
        }
        if (state.died) {
            return AttackOutcome.LETHAL;
        }
        Answered stop = state.stoppedBy;
        if (stop == null) {
            return AttackOutcome.LETHAL;
        }
        return stop.stop() == ProtectionDispatch.Stop.VOIDED ? AttackOutcome.VOIDED : AttackOutcome.ABSORBED;
    }

    @Override
    public ServerPlayerEntity victim() {
        return victim;
    }

    @Override
    public @Nullable ServerPlayerEntity killer() {
        return killer;
    }

    @Override
    public Identifier deathReason() {
        return deathReason;
    }

    @Override
    public DamageSource source() {
        return source;
    }

    @Override
    public boolean weapon() {
        return weapon;
    }

    @Override
    public @Nullable Vec3d origin() {
        return origin;
    }

    /** The budget set when the attack opened (own pierce raised by the floors). / 攻击打开时设定的额度（自身穿透经下限提升）。 */
    @Override
    public int pierce() {
        return state.pierce;
    }

    @Override
    public boolean ignoresShields() {
        return ignoresShields || state.pastShields;
    }

    @Override
    public boolean offeredToShields() {
        return !ignoresShields() && (killer != null || weapon);
    }

    @Override
    public boolean forced() {
        return forced;
    }

    @Override
    public boolean classic() {
        return true;
    }

    @Override
    public String toString() {
        return "ClassicAttack[" + victim.getNameForScoreboard() + " by "
                + (killer == null ? "nobody" : killer.getNameForScoreboard()) + ", " + deathReason + ", pierce "
                + state.pierce + ", " + state.answers + "]";
    }
}
