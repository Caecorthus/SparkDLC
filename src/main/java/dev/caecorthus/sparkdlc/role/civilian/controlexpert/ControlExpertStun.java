package dev.caecorthus.sparkdlc.role.civilian.controlexpert;

import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.item.noose.NooseHold;
import dev.caecorthus.sparkdlc.item.orafist.OraFistHold;
import dev.caecorthus.sparkdlc.item.rope.RopeStrangleHold;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoForm;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowLandingHold;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Stun state reads (both sides) and the server-only application and release.
 * 眩晕状态读取（两端通用）以及仅服务端执行的施加与解除。
 */
public final class ControlExpertStun {
    private static final ControlExpertOwnedEffects<RegistryEntry<StatusEffect>, StatusEffectInstance> OWNED =
            new ControlExpertOwnedEffects<>();

    private ControlExpertStun() {
    }

    /**
     * Side-agnostic: the server reads the authoritative counter, the owner's client the synced copy. A stunned
     * player who stops participating (death, spectator, Wraith, round end) is released at once.
     * 两端通用：服务端读取权威计时，拥有者客户端读取同步副本。被眩晕者一旦不再参与
     * （死亡、旁观、冤魂、对局结束）立即解除。
     *
     * <p>Seam: the Black Raven's 3 s Homing Feather landing hold reuses this input lock (plan §3.6), so a landing Raven
     * also reads as stunned here (interaction guards, blocked payloads, role refusals, client key lock with free mouse
     * look). Readers of {@link ControlExpertStatusComponent} itself never see the hold.
     * 接缝：黑羽鸦 3 秒归羽落地定身复用此输入锁（计划 §3.6），因此落地中的黑羽鸦在此同样视为被眩晕（交互拦截、受限数据包、职业拒绝、
     * 鼠标视角自由的客户端按键锁）。直接读取 {@link ControlExpertStatusComponent} 的地方永远看不到定身。</p>
     *
     * <p>Seam: the Rope strangle ({@code item/rope}, 2026-11-11) holds both its strangler and its victim the same way
     * for 3 s ({@link RopeStrangleHold}), without the Taser's Blindness or Slowness.
     * 接缝：绳索勒杀（{@code item/rope}，2026-11-11）以同样的方式定身勒杀者与被勒者 3 秒（{@link RopeStrangleHold}），不附带电击枪的
     * 失明与缓慢。</p>
     *
     * <p>Seam: a player hanged by 二阶堂希罗's Noose ({@code item/noose}, 2026-12-04) is held the same way for as long
     * as it hangs ({@link NooseHold}: it rides the noose), without Blindness or Slowness.
     * 接缝：被二阶堂希罗的套绳（{@code item/noose}，2026-12-04）吊住的玩家在被吊期间以同样的方式被定身（{@link NooseHold}：
     * 它骑乘在套绳上），不附带失明与缓慢。</p>
     *
     * <p>Seam: a Tomato Head in its tomato form ({@code role/civilian/tomatohead}, 2026-12-09) is held the same way for
     * the 30 s of the form ({@link TomatoForm#isHeld}: no movement, item, inventory or skill), without Blindness or
     * Slowness. Thirty seconds are long, and the role forbids only those things, so it is a light hold
     * ({@link #isLightHold}): on the owner's client the keys that do none of them stay usable.
     * 接缝：处于西红柿形态的特码头（{@code role/civilian/tomatohead}，2026-12-09）在形态的 30 秒内以同样的方式被定身
     * （{@link TomatoForm#isHeld}：不能移动、使用物品、打开背包或使用技能），不附带失明与缓慢。30 秒很长，而该职业只禁止这些事，
     * 因此它是轻定身（{@link #isLightHold}）：本人客户端上与这些事无关的按键仍可使用。</p>
     *
     * <p>Seam: the Ninja's 10 s Focus self-hold ({@code NinjaSecondSkill}, PR #21) sets
     * {@link ControlExpertStatusComponent#hasInputHold()}, which this method also answers true for. Every consumer of
     * this read (some 45 classes: interaction guards, the stun payload deny-list, role-skill refusals, the client key
     * lock) therefore treats the self-hold exactly as a Control Expert stun, by design (owner). It carries no Taser
     * Blindness or Slowness, and {@link ControlExpertStatusComponent#isStunned()} itself stays false.
     * 接缝：忍者 10 秒“专注”自我定身（{@code NinjaSecondSkill}，PR #21）会设置
     * {@link ControlExpertStatusComponent#hasInputHold()}，本方法对其同样返回 true。因此本判定的所有调用方（约 45 个类：交互拦截、
     * 眩晕数据包拦截名单、职业技能拒绝、客户端按键锁）都把这次自我定身完全当作控场专家眩晕处理，这是设计如此（所有者）。它不附带
     * 电击枪的失明与缓慢，{@link ControlExpertStatusComponent#isStunned()} 本身仍为 false。</p>
     */
    public static boolean isStunned(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        return isFullyHeld(player) || TomatoForm.isHeld(player);
    }

    /**
     * Side-agnostic: {@code player} is held ({@link #isStunned}) by nothing but a light hold: one that forbids moving,
     * using items, the inventory and skills, and nothing else. Today that is the tomato form alone. Everything on the
     * server treats a light hold exactly as a stun; only the owner's client key lock differs, by
     * {@link ControlExpertStunRules#isLightHoldExemptKey} (chat, the player list and the like stay usable, and an
     * open chat screen is not closed). Any full hold on top (a Taser, a rope, a noose, a landing, a Focus) makes it a
     * full hold again, so the short stuns behave exactly as before.
     * 两端通用：{@code player} 仅被轻定身所定住（{@link #isStunned}）：只禁止移动、使用物品、背包与技能，别无其他。目前只有西红柿
     * 形态属于此类。服务端的一切都把轻定身完全当作眩晕；只有本人客户端的按键锁不同，依据
     * {@link ControlExpertStunRules#isLightHoldExemptKey}（聊天、玩家列表等仍可使用，已打开的聊天界面不会被关闭）。叠加任何完整
     * 定身（电击枪、绳索、套绳、落地、专注）时即恢复为完整定身，因此各种短眩晕的行为与此前完全一致。
     */
    public static boolean isLightHold(@Nullable PlayerEntity player) {
        return player != null && TomatoForm.isHeld(player) && !isFullyHeld(player);
    }

    /** Every hold but the light ones, in the order {@link #isStunned} always asked them. / 除轻定身外的所有定身，顺序与 {@link #isStunned} 一贯的询问顺序相同。 */
    private static boolean isFullyHeld(PlayerEntity player) {
        if (BlackRavenCrowLandingHold.isHeld(player)) {
            return true;
        }
        if (RopeStrangleHold.isHeld(player)) {
            return true;
        }
        if (NooseHold.isHeld(player)) {
            return true;
        }
        // The player bound by an Ora Fist rush (not the one who punches). / 被欧拉一拳连打绑定的玩家（不是出拳者）。
        if (OraFistHold.isHeld(player)) {
            return true;
        }
        ControlExpertStatusComponent status = ControlExpertStatusComponent.KEY.get(player);
        return (status.isStunned() || status.hasInputHold()) && ControlExpertTargeting.isParticipant(player);
    }

    /**
     * Server only. Non-lethal and attributed to {@code ce}; callers have already passed targeting. The long Slowness I
     * tail goes in first so vanilla hides it under Slowness III and restores it when the stun ends. {@code ce} is null
     * only for a Shock Device whose thrower left mid-flight; the effects then carry no source.
     * 仅服务端。非致命且来源记为 {@code ce}；调用方已通过目标判定。先施加较长的缓慢 I 尾段，
     * 原版会将其隐藏在缓慢 III 之下，并在眩晕结束时恢复。仅当电击装置的投掷者在飞行途中离开时 {@code ce} 为 null，
     * 此时效果不带来源。
     */
    public static void apply(@Nullable ServerPlayerEntity ce, ServerPlayerEntity target, int tailTicks) {
        boolean slownessAbsent = target.getStatusEffect(StatusEffects.SLOWNESS) == null;
        boolean blindnessAbsent = target.getStatusEffect(StatusEffects.BLINDNESS) == null;
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ControlExpertRules.STUN_TICKS + tailTicks,
                ControlExpertRules.TAIL_SLOWNESS_AMPLIFIER, false, false, true), ce);
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ControlExpertRules.STUN_TICKS,
                ControlExpertRules.STUN_SLOWNESS_AMPLIFIER, false, false, true), ce);
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, ControlExpertRules.STUN_TICKS,
                0, false, false, true), ce);
        // Record the live map objects after merging, and only for types this stun introduced.
        // 在合并后登记实时对象，且只登记本次眩晕新引入的效果类型。
        OWNED.record(target.getUuid(), StatusEffects.SLOWNESS, slownessAbsent,
                target.getStatusEffect(StatusEffects.SLOWNESS));
        OWNED.record(target.getUuid(), StatusEffects.BLINDNESS, blindnessAbsent,
                target.getStatusEffect(StatusEffects.BLINDNESS));
        ControlExpertStatusComponent.KEY.get(target).stun(ControlExpertRules.STUN_TICKS);
        // Cancel a raised knife, bow or grenade charge without a release: a release would fire the knife stab.
        // 取消举起的刀、弓或手雷蓄力而不触发松手：松手会触发刀击。
        target.clearActiveItem();
        ForcedCooldowns.raiseAll(target, CooldownKind.ITEM, ControlExpertRules.STUN_ITEM_COOLDOWN_TICKS);
    }

    /**
     * Server only: clears both counters and removes only the effects this role still owns.
     * 仅服务端：清除两个计时，并只移除本职业仍拥有的效果。
     */
    public static void release(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        ControlExpertStatusComponent.KEY.get(player).clear();
        for (RegistryEntry<StatusEffect> type : OWNED.release(player.getUuid(), player::getStatusEffect)) {
            player.removeStatusEffect(type);
        }
    }

    /** Server stop: forget every owned record. / 服务器停止：遗忘全部归属记录。 */
    public static void forgetAll() {
        OWNED.clear();
    }
}
