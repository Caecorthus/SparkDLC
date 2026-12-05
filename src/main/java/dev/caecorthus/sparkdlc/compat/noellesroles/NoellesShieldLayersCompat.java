package dev.caecorthus.sparkdlc.compat.noellesroles;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.ModEffects;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.effect.WhiskeyShieldEffect;
import org.agmas.noellesroles.jester.JesterPlayerComponent;
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/**
 * The two shield layers of pinned NoellesRoles 1.7.6 that a victim carries, the Iron Man buff and the whiskey stack
 * (layers = effect amplifier + 1; {@code WhiskeyShieldEffect.consumeShield} lowers the amplifier and removes the
 * effect at the last layer), and the one replay of how NoellesRoles spends them. NoellesRoles spends them only inside
 * its {@code KillPlayer.BEFORE} listener, which must never be invoked outside {@code killPlayer} (its Bodyguard
 * sacrifice, Jester fake death and swallow branches would fire), so whatever spends them elsewhere replays that branch
 * here, sound and records included: the Ceremonial Sword ({@link NoellesCeremonialSwordProtectionCompat}) and the hit
 * on the body-health pool ({@link #answerHit}). A NoellesRoles update that changes the branch is not picked up by
 * itself; the pinned jar is checked by {@code verifyUpstreamJars}.
 * 受害者身上固定版本 NoellesRoles 1.7.6 的两层护盾——铁人增益与威士忌层数（层数为效果等级 + 1；
 * {@code WhiskeyShieldEffect.consumeShield} 降低等级，最后一层时移除效果）——以及对 NoellesRoles 消耗方式的唯一一份复现。
 * NoellesRoles 只在其 {@code KillPlayer.BEFORE} 监听中消耗它们，而该监听绝不能在 {@code killPlayer} 之外调用（其保镖牺牲、
 * 小丑假死与吞噬分支会被触发），因此在别处消耗它们的逻辑都在这里复现那段分支，音效与记录一并复现：仪礼剑
 * （{@link NoellesCeremonialSwordProtectionCompat}）以及部位血量池上的受击（{@link #answerHit}）。NoellesRoles 更新改动该分支时
 * 这里不会自动跟上；固定版本的 jar 由 {@code verifyUpstreamJars} 校验。
 */
public final class NoellesShieldLayersCompat {
    /**
     * NoellesRoles' Iron Man and whiskey layers as a protection (a shield). Not saved, not on the wire.
     * NoellesRoles 的铁人与威士忌护盾层作为一项保护（护盾）。不保存，也不上线路。
     */
    public static final Identifier IRON_MAN_WHISKEY_PROTECTION = SparkDLC.id("iron_man_whiskey");

    private NoellesShieldLayersCompat() {
    }

    /**
     * NoellesRoles shield layers on the victim: the Iron Man buff and the whiskey stack (amplifier + 1).
     * 受害者身上的 NoellesRoles 护盾层：铁人增益与威士忌层数（等级 + 1）。
     */
    public record Layers(boolean ironMan, int whiskey) {
        /** One layer, and only one, was spent since this snapshot. / 自本快照以来恰好消耗了一层。 */
        public boolean spentExactlyOne(Layers after) {
            boolean ironSpent = ironMan && !after.ironMan();
            int whiskeySpent = whiskey - after.whiskey();
            return ironSpent ? whiskeySpent == 0 : (ironMan == after.ironMan() && whiskeySpent == 1);
        }
    }

    /** The layers {@code victim} carries now; reads only. / {@code victim} 此刻带有的护盾层；只读。 */
    public static Layers snapshot(ServerPlayerEntity victim) {
        StatusEffectInstance whiskey = victim.getStatusEffect(ModEffects.WHISKEY_SHIELD);
        return new Layers(IronManPlayerComponent.KEY.get(victim).hasBuff(),
                whiskey == null ? 0 : whiskey.getAmplifier() + 1);
    }

    /**
     * The native step of these layers in a classic kill, around the one call of NoellesRoles' {@code KillPlayer.BEFORE}
     * listener ({@code NoellesUsecShieldPierceMixin}). The pinned listener spends at most one layer per call and then
     * cancels; while a call's cancel spent exactly one layer and the running classic attack has a pierce left
     * ({@code ClassicProtection.pierceNativeLayer}: the attack's one budget), that layer
     * was pierced and the listener is called again, for the next layer, as the pool's rule ({@link #answerHit}) is
     * asked again after each pierced layer. A cancel that spent a layer with no pierce left means the layers took the
     * attack whole: recorded ({@code ClassicProtection.nativeLayerHeld}), so the repeats (Second Strike) are asked as
     * after any shield. A cancel that spent no layer (an earlier non-shield branch: a moment, the Jester's stasis or
     * fake death) or a result that is no cancel is returned as it is; outside a classic attack nothing is pierced. Each
     * extra call costs one pierce, so it ends.
     * 这些护盾层在原模式击杀中的原生步骤，包在 NoellesRoles {@code KillPlayer.BEFORE} 监听的那一次调用外
     * （{@code NoellesUsecShieldPierceMixin}）。固定版本的监听每次调用至多消耗一层后取消；只要某次调用的取消恰好消耗了一层、且正在
     * 执行的原模式攻击还有穿透（{@code ClassicProtection.pierceNativeLayer}：攻击唯一的额度），该层即被击穿，
     * 并就下一层再次调用监听，与血量池规则（{@link #answerHit}）在每被击穿一层后再被询问一次一致。消耗了一层却没有剩余穿透的取消，
     * 意味着护盾层整个接下了这次攻击：予以记录（{@code ClassicProtection.nativeLayerHeld}），从而与任何护盾之后一样询问重复规则
     * （二次打击）。未消耗任何层的取消（更早的非护盾分支：时刻、小丑禁锢或假死）或不是取消的结果原样返回；不在原模式攻击之中时
     * 不击穿任何东西。每多调用一次就花费一次穿透，因此必然结束。
     */
    public static @Nullable KillPlayer.KillResult classicListener(ServerPlayerEntity victim,
                                                                  Supplier<KillPlayer.KillResult> listener) {
        while (true) {
            Layers before = snapshot(victim);
            KillPlayer.KillResult result = listener.get();
            if (result == null || !result.cancelled() || !before.spentExactlyOne(snapshot(victim))) {
                return result;
            }
            if (!ClassicProtection.pierceNativeLayer(victim)) {
                ClassicProtection.nativeLayerHeld(IRON_MAN_WHISKEY_PROTECTION, victim);
                return result;
            }
        }
    }

    /**
     * Gives {@code count} round-long whiskey layers, in NoellesRoles' own effect flags. The stack shares one duration
     * and NoellesRoles' {@code WhiskeyShieldEffect.addShieldLayer} keeps the remaining time of the layers already there,
     * so the stack is rebuilt with {@code count} more levels and an infinite duration, as the Medium's blessing and
     * the Defense Vial do for one layer: layers already there become round-long too. Wathe clears status effects at
     * both round edges. Nothing for {@code count <= 0}.
     * 给予 {@code count} 层持续整局的威士忌护盾，沿用 NoellesRoles 自身的效果标志位。整叠护盾共用一个时长，而 NoellesRoles 的
     * {@code WhiskeyShieldEffect.addShieldLayer} 会沿用已有层的剩余时间，因此与通灵师加护、防御药剂给一层时一样，以多
     * {@code count} 级、无限时长重建整叠：已有的层也随之变为整局有效。Wathe 在回合两端都会清除状态效果。{@code count <= 0} 时不做任何事。
     */
    public static void addRoundLongWhiskeyLayers(ServerPlayerEntity player, int count) {
        if (count <= 0) {
            return;
        }
        StatusEffectInstance existing = player.getStatusEffect(ModEffects.WHISKEY_SHIELD);
        int amplifier = existing == null ? count - 1 : existing.getAmplifier() + count;
        if (existing != null) {
            player.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
        }
        player.addStatusEffect(new StatusEffectInstance(
                ModEffects.WHISKEY_SHIELD, StatusEffectInstance.INFINITE, amplifier, false, false, true));
    }

    /**
     * Registers the Iron Man / whiskey shield as a protection ({@link #answerHit}), the pool's answer for these native
     * layers. Called once, from {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把铁人 / 威士忌护盾注册为一项保护（{@link #answerHit}），即血量池上这些原生护盾层的答复。只由
     * {@code SparkDLC#registerProtections} 调用一次，由它决定其在顺序中的位置。
     */
    public static void registerHitShield() {
        Protections.registerShield(IRON_MAN_WHISKEY_PROTECTION, NoellesShieldLayersCompat::answerHit);
    }

    /**
     * The NoellesRoles layers' answer to a hit on the body-health pool, as their listener answers a kill: one ask spends
     * the Iron Man buff, else one whiskey layer, never both, and is {@code absorbed}; a hit NoellesRoles would not let
     * reach the layers spends nothing and {@code pass}es (see {@link #reachesLayers}). A piercing hit asks again for
     * each layer it pierces (Iron Man, then one whiskey level per ask), as a classic attack's budget re-invokes the
     * listener at kill time ({@link #classicListener}).
     *
     * <p>The Ceremonial Sword ({@code CeremonialSwordProtectionPolicy}) and the Savior's two weapons
     * ({@code SaviorRules.isTerminalKill}) skip the listener at kill time and instead spend the Iron Man buff AND one
     * whiskey level, then let the kill go on ({@code NoellesCeremonialSwordProtectionMixin} →
     * {@link NoellesCeremonialSwordProtectionCompat#consumeProtections}); so here too: both are spent in one ask and
     * the answer is {@code spent} (the hit goes on, no pierce used, not asked again), or {@code pass} with neither.</p>
     * NoellesRoles 护盾层对部位血量池上一次受击的答复，与其监听对击杀的答复一致：每次询问消耗铁人增益，否则消耗一层威士忌，
     * 绝不同时消耗两者，答复 {@code absorbed}；NoellesRoles 不会让其到达护盾层的受击不消耗任何东西，答复 {@code pass}
     * （见 {@link #reachesLayers}）。带穿透的受击每击穿一层就再询问一次（先铁人，然后每次一级威士忌），与击杀时原模式攻击的额度
     * 重复调用监听逐层消耗它们一致（{@link #classicListener}）。
     *
     * <p>仪礼剑（{@code CeremonialSwordProtectionPolicy}）与救世主的两把武器（{@code SaviorRules.isTerminalKill}）在击杀时跳过
     * 该监听，改为同时消耗铁人增益与一级威士忌，然后让击杀继续（{@code NoellesCeremonialSwordProtectionMixin} →
     * {@link NoellesCeremonialSwordProtectionCompat#consumeProtections}）；这里也一样：一次询问消耗两者，答复 {@code spent}
     * （这一击继续，不占用穿透，不再询问），两者都没有时答复 {@code pass}。</p>
     */
    public static ProtectionAnswer answerHit(Attack hit) {
        ServerPlayerEntity victim = hit.victim();
        ServerPlayerEntity killer = hit.killer();
        Identifier reason = hit.deathReason();
        if (CeremonialSwordProtectionPolicy.pierces(reason) || SaviorRules.isTerminalKill(reason)) {
            boolean ironMan = spendIronMan(victim, killer, reason);
            boolean whiskey = spendWhiskey(victim, killer, reason);
            return ironMan || whiskey ? ProtectionAnswer.spent() : ProtectionAnswer.pass();
        }
        if (!reachesLayers(victim, killer, reason)) {
            return ProtectionAnswer.pass();
        }
        return spendIronMan(victim, killer, reason) || spendWhiskey(victim, killer, reason)
                ? ProtectionAnswer.absorbed() : ProtectionAnswer.pass();
    }

    /**
     * Whether a kill of {@code victim} with {@code reason} gets as far as the Iron Man / whiskey branch of the pinned
     * listener, not counting its immunities (the moments, the Jester's stasis), which are not layers: not for
     * {@code wathe:fell_out_of_train} (an early return), not for a Jester shot with {@code gun_shot} or
     * {@code demon_hunter_shot} by a Demon Hunter (an early return) or by a shooter who triggers her moment while she
     * is neither in psycho mode nor transitioning (her fake death instead), and not for the reasons the layers exempt:
     * {@code shot_innocent}, {@code noellesroles:assassinated}, {@code noellesroles:voodoo}. Who triggers her moment is
     * this mod's rule, not the listener's raw {@code Role.isInnocent()}: its kill-time redirect
     * ({@code NoellesRolesJesterMomentMixin}) asks the same rule as {@code SparkTraitsApi.triggersJesterMoment}, so an
     * innocent with the Impostor trait does not (2026-12-03: the pool used the raw check and let that shot past the
     * layers). NoellesRoles compares most of these by reference; here they are compared by value, which is the same
     * for the constants a kill passes.
     * 以 {@code reason} 对 {@code victim} 的击杀能否走到固定版本监听中的铁人 / 威士忌分支（不计其免疫：时刻与小丑禁锢，它们不是
     * 护盾层）：{@code wathe:fell_out_of_train} 不能（提前返回）；小丑被恶魔猎人以 {@code gun_shot} 或 {@code demon_hunter_shot}
     * 击中时不能（提前返回），被会触发她的时刻的射手击中且她既不在疯魔模式也不在过渡中时也不能（改为假死）；护盾层豁免的死因也
     * 不能：{@code shot_innocent}、{@code noellesroles:assassinated}、{@code noellesroles:voodoo}。谁会触发她的时刻由本模组的规则
     * 决定，而非监听中原始的 {@code Role.isInnocent()}：其击杀时的重定向（{@code NoellesRolesJesterMomentMixin}）询问与
     * {@code SparkTraitsApi.triggersJesterMoment} 相同的规则，因此带内鬼词条的好人不会触发（2026-12-03：血量池曾用原始判断，让这一枪
     * 越过了护盾层）。NoellesRoles 对其中大多数按引用比较；这里按值比较，对击杀传入的常量而言结果相同。
     */
    static boolean reachesLayers(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        if (GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(reason)) {
            return false;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        if (killer != null && game.isRole(victim, Noellesroles.JESTER)
                && (GameConstants.DeathReasons.GUN.equals(reason)
                || Noellesroles.DEATH_REASON_DEMON_HUNTER.equals(reason))) {
            if (game.isRole(killer, Noellesroles.DEMON_HUNTER)) {
                return false;
            }
            Role killerRole = game.getRole(killer);
            JesterPlayerComponent jester = JesterPlayerComponent.KEY.get(victim);
            if (killerRole != null && SparkTraitsApi.triggersJesterMoment(killerRole, killer)
                    && !jester.inPsychoMode && !jester.isTransitioning()) {
                return false;
            }
        }
        return layersAnswer(reason);
    }

    /**
     * Whether the Iron Man and whiskey layers answer a kill with {@code reason} at all (their shared exemptions).
     * 铁人与威士忌护盾层是否对以 {@code reason} 发生的击杀作答（两者共同的豁免）。
     */
    static boolean layersAnswer(Identifier reason) {
        return !GameConstants.DeathReasons.SHOT_INNOCENT.equals(reason)
                && !Noellesroles.DEATH_REASON_ASSASSINATED.equals(reason)
                && !Noellesroles.VOODOO_ID.equals(reason);
    }

    /**
     * Spends the Iron Man buff the way NoellesRoles does when it stops a kill (world sound, {@code death_blocked}
     * {@code iron_man_buff} and {@code iron_man_activated} records, buff removed); false, with nothing done, without the
     * buff. Exemptions are the caller's.
     * 按 NoellesRoles 挡下击杀时的方式消耗铁人增益（世界音效、{@code death_blocked} {@code iron_man_buff} 与
     * {@code iron_man_activated} 记录、移除增益）；没有增益时什么都不做，返回 false。豁免由调用方判断。
     */
    static boolean spendIronMan(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        IronManPlayerComponent ironMan = IronManPlayerComponent.KEY.get(victim);
        if (!ironMan.hasBuff()) {
            return false;
        }
        playShieldSound(victim);
        recordBlocked(victim, killer, reason, "iron_man_buff");
        recordActivation(victim, killer, "iron_man_activated");
        ironMan.removeBuff();
        return true;
    }

    /**
     * Spends one whiskey layer the way NoellesRoles does when it stops a kill ({@code consumeShield}, world sound,
     * {@code death_blocked} {@code whiskey_shield} and {@code whiskey_shield_activated} records); false, with nothing
     * done, without the effect. Exemptions are the caller's.
     * 按 NoellesRoles 挡下击杀时的方式消耗一层威士忌（{@code consumeShield}、世界音效、{@code death_blocked}
     * {@code whiskey_shield} 与 {@code whiskey_shield_activated} 记录）；没有该效果时什么都不做，返回 false。豁免由调用方判断。
     */
    static boolean spendWhiskey(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        if (!victim.hasStatusEffect(ModEffects.WHISKEY_SHIELD)) {
            return false;
        }
        WhiskeyShieldEffect.consumeShield(victim);
        playShieldSound(victim);
        recordBlocked(victim, killer, reason, "whiskey_shield");
        recordActivation(victim, killer, "whiskey_shield_activated");
        return true;
    }

    private static void playShieldSound(ServerPlayerEntity victim) {
        victim.getWorld().playSound(null, victim.getBlockPos(), WatheSounds.ITEM_PSYCHO_ARMOUR,
                SoundCategory.MASTER, 5.0F, 1.0F);
    }

    static void recordBlocked(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                              Identifier reason, String source) {
        var event = GameRecordManager.event("death_blocked").actor(victim)
                .put("block_reason", source).put("death_reason", reason.toString());
        if (killer != null) {
            event.target(killer);
        }
        event.record();
    }

    private static void recordActivation(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                         String type) {
        var event = GameRecordManager.event(type).actor(victim).put("action", "block_damage");
        if (killer != null) {
            event.target(killer);
        }
        event.record();
    }
}
