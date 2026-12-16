package dev.caecorthus.sparkdlc.health.medical;

import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.health.vitality.VitalityService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The server side of a medical use (owner 2026-12-01): checks it with {@link MedicalRules}, applies the effect of the
 * kind, spends the uses on the stack and tells the player on the action bar. Called by the item classes (an instant
 * use, the end of a timed use, each second of a held medkit) and by {@link MedicalSessions} (the same from the
 * inventory). No role is asked: an item works for whoever holds it.
 *
 * <p><b>Gates.</b> Health mode on, the player playing and alive in a running round and not a spectator
 * ({@link MedicalBodyState#of}), uses left, and the item not cooling down (a vanilla cooldown, e.g. the Knight's duel
 * seal, refuses an inventory use as it refuses the item use); never for a player whose life is one number
 * ({@link #gate}). A refused use spends nothing and says why
 * ({@code message.sparkdlc.medical.refused.<reason>}).</p>
 *
 * <p><b>Uses.</b> A medical stack has {@code maxDamage = kind.uses()} and its damage is the uses spent: the uses left
 * are {@code maxDamage - damage} ({@link #usesLeft}); spending adds to the damage and the last point removes the item
 * (the count drops by one, so a stack held by a slot or the cursor becomes empty in place). A creative player spends
 * nothing. A stack without durability counts as a fresh one, and any use removes it.</p>
 *
 * <p><b>A held use key.</b> While the use key stays down, vanilla's client asks for the item use again every 4
 * ticks once a use is over. A refusal of such a repeat (one within {@link #HELD_REPEAT_TICKS} of the last outcome said
 * on the action bar, or of the last silent refusal) is not said, so "treatment complete" or "used" stays readable;
 * letting go and pressing again is answered as usual.</p>
 *
 * <p><b>Mood.</b> Wathe's mood ({@code PlayerMoodComponent}, 1 point = 0.01) changes only for a player whose role has a
 * REAL mood: Wathe's {@code setMood} resets anyone else's to full, so the change is skipped there.</p>
 *
 * 一次医疗使用的服务端部分（所有者 2026-12-01）：用 {@link MedicalRules} 判定，执行该种类的效果，在物品堆上扣除次数，并在动作栏
 * 告知玩家。由物品类（即时使用、计时使用结束、按住急救包的每一秒）与 {@link MedicalSessions}（背包中的同样操作）调用。不询问任何
 * 职业：物品对任何持有者都有效。
 *
 * <p><b>门槛。</b>血量模式开启，玩家在进行中的对局里在局且存活、不是旁观者（{@link MedicalBodyState#of}），有剩余次数，且物品不在
 * 冷却中（原版冷却，例如骑士的决斗封印，会像拒绝物品使用一样拒绝背包中的使用）；生命是单一数值的玩家一律拒绝（{@link #gate}）。
 * 被拒绝的使用不消耗任何东西，并说明原因
 * （{@code message.sparkdlc.medical.refused.<reason>}）。</p>
 *
 * <p><b>次数。</b>医疗物品堆的 {@code maxDamage = kind.uses()}，其损耗即已用掉的次数：剩余次数为 {@code maxDamage - damage}
 * （{@link #usesLeft}）；消耗即增加损耗，用掉最后一点即移除物品（数量减一，因此槽位或光标上的物品堆原地变空）。创造模式玩家不消耗。
 * 没有耐久的物品堆视为全新，任何一次使用都会移除它。</p>
 *
 * <p><b>按住使用键。</b>使用键一直按下时，原版客户端在一次使用结束后每 4 刻再次请求使用物品。对这种重复的拒绝（距上一次在动作
 * 栏说明的结果、或上一次静默拒绝不超过 {@link #HELD_REPEAT_TICKS} 刻）不再说明，使“治疗完成”或“已使用”保持可读；松开后再按会照常
 * 回答。</p>
 *
 * <p><b>理智。</b>Wathe 的理智（{@code PlayerMoodComponent}，1 点 = 0.01）只对职业为真实理智的玩家改变：Wathe 的 {@code setMood}
 * 会把其他人的理智重置为满值，因此对他们跳过。</p>
 */
public final class MedicalTreatments {
    /** How long a medkit remembers the part it was working on between two steps. / 急救包在两步之间记住正在处理部位的时长。 */
    private static final int CURRENT_PART_MEMORY_TICKS = 2 * MedicalRules.MEDKIT_STEP_TICKS;
    private static final Map<UUID, CurrentPart> CURRENT_PARTS = new ConcurrentHashMap<>();
    /**
     * The longest gap between two item uses that the held use key repeats (vanilla repeats every 4 ticks; the rest is
     * room for the network). / 按住使用键时两次物品使用之间被视为重复的最长间隔（原版每 4 刻重复一次；其余为网络留出余量）。
     */
    public static final int HELD_REPEAT_TICKS = 8;
    /** When each player was last told an outcome, or last refused silently. / 每名玩家上次被告知结果或被静默拒绝的时刻。 */
    private static final Map<UUID, Integer> QUIET_SINCE = new ConcurrentHashMap<>();

    private MedicalTreatments() {
    }

    /** The medical kind of {@code stack}, or null when it is no medical item. / {@code stack} 的医疗种类；不是医疗物品时为 null。 */
    public static @Nullable MedicalKind kindOf(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof MedicalItem item ? item.medicalKind() : null;
    }

    /** The uses left on {@code stack} (class comment). / {@code stack} 上的剩余次数（见类注释）。 */
    public static int usesLeft(ItemStack stack, MedicalKind kind) {
        if (stack.isEmpty()) {
            return 0;
        }
        return stack.isDamageable() ? Math.max(0, stack.getMaxDamage() - stack.getDamage()) : kind.uses();
    }

    /**
     * Whether a use of {@code stack} on {@code part} (null: the right-click target or the whole body) would do
     * something; a refusal is said on the action bar. Nothing is applied or spent. For the item classes before a
     * timed use starts.
     * {@code stack} 用在 {@code part}（null：手持右键的目标或全身）上是否会起作用；拒绝时在动作栏说明。不执行也不消耗任何东西。
     * 供物品类在开始计时使用之前调用。
     */
    public static MedicalCheck check(ServerPlayerEntity player, ItemStack stack, @Nullable BodyPart part) {
        return check(player, stack, requireKind(stack), part);
    }

    /**
     * {@link #check(ServerPlayerEntity, ItemStack, BodyPart)} for a caller that knows the kind ({@code stack} holds
     * its uses), such as an item class. / 供已知种类的调用方（例如物品类）使用的版本（{@code stack} 承载其次数）。
     */
    public static MedicalCheck check(ServerPlayerEntity player, ItemStack stack, MedicalKind kind,
                                     @Nullable BodyPart part) {
        MedicalCheck answer = gate(player, stack, kind, part);
        refuse(player, answer);
        return answer;
    }

    /**
     * {@link #check(ServerPlayerEntity, ItemStack, MedicalKind, BodyPart)} for a right-click in hand (no part): a
     * refusal of the held use key's repeat is not said (class comment). For the item classes.
     * 手持右键（不指定部位）时的判定：对按住使用键所产生的重复的拒绝不予说明（见类注释）。供物品类调用。
     */
    public static MedicalCheck checkHandUse(ServerPlayerEntity player, ItemStack stack, MedicalKind kind) {
        MedicalCheck answer = gate(player, stack, kind, null);
        if (answer.ok()) {
            return answer;
        }
        int now = now(player);
        Integer since = QUIET_SINCE.get(player.getUuid());
        if (since != null && now - since >= 0 && now - since <= HELD_REPEAT_TICKS) {
            QUIET_SINCE.put(player.getUuid(), now);
            return answer;
        }
        QUIET_SINCE.remove(player.getUuid());
        refuse(player, answer);
        return answer;
    }

    /**
     * An instant use, or the end of a timed use, of {@code stack} on {@code part} (null: the right-click target, or
     * the whole body): checked again, applied, the uses spent on {@code stack}, the result said on the action bar.
     * Returns {@link MedicalCheck#OK} when it was applied, else the refusal. A medkit makes one step
     * ({@link #medkitTick}).
     * {@code stack} 在 {@code part}（null：手持右键的目标，或全身）上的一次即时使用或计时使用的结束：重新判定、执行、在 {@code stack}
     * 上扣除次数，并在动作栏说明结果。执行了则返回 {@link MedicalCheck#OK}，否则返回拒绝原因。急救包则做一步（{@link #medkitTick}）。
     */
    public static MedicalCheck apply(ServerPlayerEntity player, ItemStack stack, @Nullable BodyPart part) {
        return apply(player, stack, requireKind(stack), part);
    }

    /**
     * {@link #apply(ServerPlayerEntity, ItemStack, BodyPart)} for a caller that knows the kind ({@code stack} holds
     * its uses), such as an item class. / 供已知种类的调用方（例如物品类）使用的版本（{@code stack} 承载其次数）。
     */
    public static MedicalCheck apply(ServerPlayerEntity player, ItemStack stack, MedicalKind kind,
                                     @Nullable BodyPart part) {
        if (kind.continuous()) {
            MedicalCheck answer = gate(player, stack, kind, part);
            if (!answer.ok()) {
                refuse(player, answer);
                return answer;
            }
            medkitTick(player, stack, kind, part);
            return MedicalCheck.OK;
        }
        MedicalCheck answer = gate(player, stack, kind, part);
        if (!answer.ok()) {
            refuse(player, answer);
            return answer;
        }
        MedicalBodyState state = MedicalBodyState.of(player);
        BodyPart target = MedicalRules.treatsOnePart(kind)
                ? part != null ? part : MedicalRules.pickTarget(kind, state, usesLeft(stack, kind))
                : null;
        int cost = MedicalRules.instantCost(kind, state, target);
        Text itemName = stack.getName();
        treat(player, kind, target);
        spend(player, stack, cost);
        sayOutcome(player, target == null
                ? Text.translatable("message.sparkdlc.medical.used", itemName)
                : Text.translatable("message.sparkdlc.medical.used_on", itemName, partName(target)));
        return MedicalCheck.OK;
    }

    /**
     * One second of a medkit on {@code player}: the step of {@link MedicalRules#medkitStep} with {@code focus} (the
     * clicked part, or null) and the part this treatment was working on, applied and paid for on {@code stack}.
     * Returns whether the treatment goes on: false when this call did nothing (refused, said on the action bar) or when
     * nothing is left to do after it (the whole body healthy as far as the kit can tell: "complete"; or nothing it
     * can pay for: "not enough uses"), and when the kit is used up.
     * 急救包在 {@code player} 身上的一秒：按 {@code focus}（被点击的部位，或 null）与本次治疗正在处理的部位取
     * {@link MedicalRules#medkitStep} 的一步，执行并在 {@code stack} 上付费。返回治疗是否继续：本次什么也没做（被拒绝，在动作栏
     * 说明）、做完后已无事可做（就急救包所知全身已健康：“治疗完成”；或已付不起任何治疗：“次数不足”），或急救包已用尽时为 false。
     */
    public static boolean medkitTick(ServerPlayerEntity player, ItemStack stack, @Nullable BodyPart focus) {
        return medkitTick(player, stack, requireKind(stack), focus);
    }

    /**
     * {@link #medkitTick(ServerPlayerEntity, ItemStack, BodyPart)} for a caller that knows the kind ({@code stack}
     * holds its uses), such as an item class. / 供已知种类的调用方（例如物品类）使用的版本（{@code stack} 承载其次数）。
     */
    public static boolean medkitTick(ServerPlayerEntity player, ItemStack stack, MedicalKind kind,
                                     @Nullable BodyPart focus) {
        if (!kind.continuous()) {
            throw new IllegalArgumentException("not a medkit: " + kind);
        }
        MedicalCheck answer = gate(player, stack, kind, focus);
        if (!answer.ok()) {
            CURRENT_PARTS.remove(player.getUuid());
            refuse(player, answer);
            return false;
        }
        int now = now(player);
        CurrentPart remembered = CURRENT_PARTS.get(player.getUuid());
        BodyPart current = remembered != null && now - remembered.tick() <= CURRENT_PART_MEMORY_TICKS
                ? remembered.part() : null;
        MedicalStep step = MedicalRules.medkitStep(kind, MedicalBodyState.of(player), focus, current,
                usesLeft(stack, kind));
        applyStep(player, step);
        if (step.part() != null) {
            CURRENT_PARTS.put(player.getUuid(), new CurrentPart(step.part(), now));
        }
        spend(player, stack, step.cost());
        if (stack.isEmpty()) {
            CURRENT_PARTS.remove(player.getUuid());
            return false;
        }
        MedicalStep next = MedicalRules.medkitStep(kind, MedicalBodyState.of(player), focus,
                step.part() != null ? step.part() : current, usesLeft(stack, kind));
        if (next.finished()) {
            CURRENT_PARTS.remove(player.getUuid());
            sayOutcome(player, Text.translatable(next.type() == MedicalStep.Type.DONE
                    ? "message.sparkdlc.medical.complete"
                    : MedicalCheck.NOT_ENOUGH_USES.translationKey()));
            return false;
        }
        return true;
    }

    /**
     * A medkit treatment of {@code player} ended some other way than by its own last step (released, cancelled,
     * interrupted, the player gone): forgets the part it was working on, so the next treatment starts afresh.
     * {@code player} 的急救包治疗以其最后一步之外的方式结束（松开、取消、被打断、玩家离开）：忘记它正在处理的部位，使下一次治疗
     * 重新开始。
     */
    public static void endTreatment(ServerPlayerEntity player) {
        CURRENT_PARTS.remove(player.getUuid());
    }

    /** {@code player} left: forgets everything kept for them. / {@code player} 离开：忘记为其保存的一切。 */
    static void forget(ServerPlayerEntity player) {
        CURRENT_PARTS.remove(player.getUuid());
        QUIET_SINCE.remove(player.getUuid());
    }

    /**
     * Says "treatment interrupted" on {@code player}'s action bar: a timed use or a medkit released early, or an
     * inventory session cancelled by the player. / 在 {@code player} 的动作栏显示“治疗被打断”：计时使用或急救包提前松开，
     * 或玩家取消了背包中的治疗。
     */
    public static void sendInterrupted(ServerPlayerEntity player) {
        player.sendMessage(Text.translatable("message.sparkdlc.medical.interrupted"), true);
    }

    // ---- effects of each kind / 各种类的效果 ----

    /** Applies {@code kind} to {@code player} on {@code target} (null for whole-body kinds); the check is done. */
    private static void treat(ServerPlayerEntity player, MedicalKind kind, @Nullable BodyPart target) {
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        switch (kind) {
            case BAND_AID, BANDAGE, HEMOSTATIC -> BodyConditions.setBleedingTier(player, required(target), 0);
            case TOURNIQUET -> {
                BodyPart limb = required(target);
                BodyConditions.setBleedingTier(player, limb, 0);
                BodyConditions.strain(player, limb, MedicalRules.TOURNIQUET_LIMB_DAMAGE);
                changeMood(player, MedicalRules.TOURNIQUET_MOOD);
            }
            case SPLINT -> BodyConditions.healFracture(player, required(target));
            case CONCENTRATED_SEDATIVE -> sedate(player, MedicalRules.CONCENTRATED_SEDATION_TICKS);
            case TRANQUILIZER -> {
                sedate(player, MedicalRules.TRANQUILIZER_SEDATION_TICKS);
                changeMood(player, MedicalRules.TRANQUILIZER_MOOD);
            }
            case STIMULANT -> dose(player, MedicalEffects.vigor(), MedicalRules.VIGOR_AMPLIFIER,
                    MedicalRules.VIGOR_TICKS, true);
            case EXPERIMENTAL_HEMOSTATIC -> {
                BodyConditions.stopAllBleeding(player);
                changeMood(player, MedicalRules.EXPERIMENTAL_HEMOSTATIC_MOOD);
            }
            case REGEN_INJECTOR -> {
                // Maxima first, so a destroyed part is brought to 10 under its base maximum.
                // 先恢复上限，使损毁的部位在基础上限之下恢复到 10。
                body.restoreMaxHealth();
                int[] restored = new int[BodyPart.values().length];
                for (BodyPart part : BodyPart.values()) {
                    if (!part.vital() && body.health(part) <= 0) {
                        restored[part.ordinal()] = MedicalRules.REGEN_INJECTOR_RESTORED_HEALTH;
                    }
                }
                body.healEach(restored);
                // Vanilla Regeneration III heals the pool (MedicalEffects#regenerationPulse); the stamina cost rides on
                // the hidden fatigue for as long. / 原版生命恢复 III 治疗血量池；体力代价由同样时长的隐藏再生疲劳承载。
                dose(player, StatusEffects.REGENERATION, MedicalRules.REGENERATION_AMPLIFIER,
                        MedicalRules.REGENERATION_TICKS, true);
                dose(player, MedicalEffects.regenFatigue(), 0, MedicalRules.REGENERATION_TICKS, false);
            }
            // Vanilla Resistance II; any Resistance scales body hits (MedicalEffects#answerResistanceHit).
            // 原版抗性提升 II；任何抗性提升都会缩放部位受击。
            case R03_SERUM -> dose(player, StatusEffects.RESISTANCE, MedicalRules.RESISTANCE_AMPLIFIER,
                    MedicalRules.RESISTANCE_TICKS, true);
            case FIELD_SURGERY_KIT -> {
                BodyPart part = required(target);
                body.setMaxHealth(part, MedicalRules.fieldSurgeryMax(body.maxHealth(part)));
                body.heal(part, MedicalRules.FIELD_SURGERY_HEALTH);
            }
            case PRO_SURGERY_KIT -> body.heal(required(target), MedicalRules.PRO_SURGERY_HEALTH);
            case AFAK, PRO_MEDKIT -> throw new IllegalArgumentException("a medkit treats by steps: " + kind);
        }
    }

    private static void applyStep(ServerPlayerEntity player, MedicalStep step) {
        switch (step.type()) {
            case STOP_BLEEDING -> BodyConditions.setBleedingTier(player, required(step.part()), step.tier() - 1);
            case HEAL_FRACTURE -> BodyConditions.healFracture(player, required(step.part()));
            case HEAL -> {
                int[] points = new int[BodyPart.values().length];
                for (BodyPart part : BodyPart.values()) {
                    points[part.ordinal()] = step.heal(part);
                }
                BodyHealthComponent.KEY.get(player).healEach(points);
            }
            case DONE, OUT_OF_USES -> {
            }
        }
    }

    /**
     * Sedation for {@code ticks}, or what is left if that is longer (owner: max(remaining, new)).
     * 镇静 {@code ticks} 刻；若剩余时间更长则保留剩余（所有者：max(剩余, 新)）。
     */
    private static void sedate(ServerPlayerEntity player, int ticks) {
        StatusEffectInstance current = player.getStatusEffect(BodyConditionEffects.sedation());
        if (current != null && (current.isInfinite() || current.getDuration() >= ticks)) {
            return;
        }
        player.removeStatusEffect(BodyConditionEffects.sedation());
        player.addStatusEffect(new StatusEffectInstance(BodyConditionEffects.sedation(), ticks, 0, false, false, true));
    }

    /**
     * A dose of {@code effect} at {@code amplifier} for {@code ticks}, merged by vanilla's {@code addStatusEffect}: the
     * same level restarts at the full duration (what is left of an item's dose is never longer), a weaker one is
     * replaced, and a stronger instance from elsewhere is kept, this dose waiting beneath it when it outlasts that one.
     * No particles, so the dose does not show on the player; {@code showIcon} false for the hidden regeneration fatigue.
     * 以 {@code amplifier} 等级、{@code ticks} 刻给予一剂 {@code effect}，由原版 {@code addStatusEffect} 合并：同等级重新开始完整
     * 时长（物品给予的剩余时长从不会更长），较弱的被替换，其他来源更强的实例保留，这一剂比它持续更久时在其下等待。无粒子，因此不会在玩家身上显示；
     * 隐藏的再生疲劳 {@code showIcon} 为 false。
     */
    private static void dose(ServerPlayerEntity player, RegistryEntry<StatusEffect> effect, int amplifier, int ticks,
                             boolean showIcon) {
        player.addStatusEffect(new StatusEffectInstance(effect, ticks, amplifier, false, false, showIcon));
    }

    private static void changeMood(ServerPlayerEntity player, float delta) {
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        if (role == null || role.getMoodType() != Role.MoodType.REAL) {
            return;
        }
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
        mood.setMood(mood.getMood() + delta);
    }

    // ---- spending and gates / 消耗与门槛 ----

    /**
     * Spends {@code cost} uses of {@code stack} (class comment); nothing for a creative player or no cost.
     * 扣除 {@code stack} 的 {@code cost} 次（见类注释）；创造模式玩家或无消耗时不做任何事。
     */
    static void spend(ServerPlayerEntity player, ItemStack stack, int cost) {
        if (cost <= 0 || stack.isEmpty() || player.getAbilities().creativeMode) {
            return;
        }
        if (!stack.isDamageable()) {
            stack.decrement(1);
            return;
        }
        int damage = stack.getDamage() + cost;
        if (damage >= stack.getMaxDamage()) {
            stack.decrement(1);
            if (!stack.isEmpty()) {
                stack.setDamage(0);
            }
        } else {
            stack.setDamage(damage);
        }
    }

    /**
     * The answer to a use of {@code stack} on {@code part}, said to nobody; the owner's client asks the same for its own
     * player. A player whose life is one number ({@code health.vitality}) is refused every kind, the doses that treat
     * no wound included: nothing medical is for such a player (owner 2026-12-15).
     * 对 {@code stack} 用在 {@code part} 上的答复，不告知任何人；拥有者的客户端也以此询问自己的玩家。生命是单一数值的玩家
     * （{@code health.vitality}）对任何种类都会被拒绝，不治疗伤势的药剂也包括在内：任何医疗手段都不适用于这样的玩家（所有者
     * 2026-12-15）。
     */
    public static MedicalCheck gate(PlayerEntity player, ItemStack stack, MedicalKind kind, @Nullable BodyPart part) {
        if (VitalityService.active(player)) {
            return MedicalCheck.VITALITY;
        }
        MedicalCheck answer = MedicalRules.check(kind, MedicalBodyState.of(player), part, usesLeft(stack, kind));
        if (answer.ok() && player.getItemCooldownManager().isCoolingDown(stack.getItem())) {
            return MedicalCheck.NOT_READY;
        }
        return answer;
    }

    /** Says an outcome on the action bar and opens the held-repeat window. / 在动作栏说明结果，并开启按住重复的窗口。 */
    private static void sayOutcome(ServerPlayerEntity player, Text message) {
        player.sendMessage(message, true);
        QUIET_SINCE.put(player.getUuid(), now(player));
    }

    private static int now(ServerPlayerEntity player) {
        return player.getServer() == null ? 0 : player.getServer().getTicks();
    }

    private static void refuse(ServerPlayerEntity player, MedicalCheck answer) {
        if (!answer.ok()) {
            player.sendMessage(Text.translatable(answer.translationKey()), true);
        }
    }

    private static Text partName(BodyPart part) {
        return Text.translatable("screen.sparkdlc.inventory.body_part." + part.id());
    }

    private static MedicalKind requireKind(ItemStack stack) {
        MedicalKind kind = kindOf(stack);
        if (kind == null) {
            throw new IllegalArgumentException("not a medical item: " + stack);
        }
        return kind;
    }

    private static BodyPart required(@Nullable BodyPart part) {
        if (part == null) {
            throw new IllegalStateException("a one-part treatment without a part");
        }
        return part;
    }

    private record CurrentPart(BodyPart part, int tick) {
    }
}
