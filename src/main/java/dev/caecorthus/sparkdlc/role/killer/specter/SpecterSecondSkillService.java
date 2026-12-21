package dev.caecorthus.sparkdlc.role.killer.specter;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.compat.wathe.WathePsychoArmourCompat;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import java.util.function.Predicate;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Specter skill two, server-authoritative: opens the 30 s Otherworld window and gives the caster Speed II,
 * invisibility and a Specter-owned shield of 3 layers per alive player with effective real sanity at or below 35
 * ({@link SpecterRules#isLowSanity}); a Specter holding Conscience opens the kind window and gets 2 layers per alive Brave
 * player instead (owner 2026-12-15). The shield is not Wathe psycho mode: {@link #absorbLethalHit} spends one layer
 * per attack at the position of Wathe's psycho armour (after every {@code KillPlayer.BEFORE} listener; forced
 * kills and {@code ShouldPiercePsychoArmour} reasons such as the Savior pistol/lightsaber go through; {@link #answerHit}).
 * 幽魂技能二，服务端权威：开启 30 秒里世界窗口，给予施放者速度 II、隐身，以及幽魂自有的护盾：每个存活且有效真实理智不高于
 * 35 的玩家（{@link SpecterRules#isLowSanity}）提供 3 层；持有善良的幽魂开启的是善良窗口，改为每个存活的勇敢玩家提供 2 层
 * （所有者 2026-12-15）。护盾不是 Wathe 疯魔模式：{@link #absorbLethalHit} 在 Wathe 疯魔护甲
 * 的位置（所有 {@code KillPlayer.BEFORE} 监听之后）每次攻击消耗 1 层；强制击杀与 {@code ShouldPiercePsychoArmour} 死因
 * （如救世主手枪/光剑）直接穿过（{@link #answerHit}）。
 */
public final class SpecterSecondSkillService {
    /**
     * The Specter's Otherworld shield as a protection (a shield). Not saved, not on the wire.
     * 幽魂的里世界护盾作为一项保护（护盾）。不保存，也不上线路。
     */
    public static final Identifier OTHERWORLD_SHIELD_PROTECTION = SparkDLC.id("otherworld_shield");

    /**
     * Stable {@code shield_blocked} record source; the replay keys are
     * {@code replay.shield_blocked.sparkdlc.specter_otherworld[.by]}.
     * 稳定的 {@code shield_blocked} 记录来源；回放键为 {@code replay.shield_blocked.sparkdlc.specter_otherworld[.by]}。
     */
    public static final Identifier SHIELD_SOURCE_ID = SparkDLC.id("specter_otherworld");

    private SpecterSecondSkillService() {
    }

    public static void use(ServerPlayerEntity caster) {
        if (caster == null || !SpecterRules.mayCast(caster)) {
            return;
        }
        SpecterSecondSkillComponent component = SpecterSecondSkillComponent.KEY.get(caster);
        if (!component.canActivate()) {
            return;
        }
        if (GrandWitchFearService.denyRoleSkillIfFeared(caster)) {
            return;
        }
        ServerWorld world = caster.getServerWorld();
        SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(world);
        // One window at a time: a second Specter's cast would end the first one's rules early, so it is refused unspent.
        // 同一时间只有一个窗口：另一名幽魂再开启会让前一个窗口的规则提前结束，因此拒绝且不消耗。
        if (otherworld.isActive()) {
            caster.sendMessage(Text.translatable("message.sparkdlc.specter.otherworld_open"), true);
            return;
        }
        boolean kind = SpecterRules.isKind(caster);
        int shieldLayers = kind
                ? countLiving(world, SpecterEffects::isBrave) * SpecterRules.KIND_SHIELD_PER_BRAVE
                : countLiving(world, SpecterRules::isLowSanity) * SpecterRules.SECOND_SKILL_SHIELD_PER_LOW_SANITY;
        if (!component.activate(shieldLayers)) {
            return;
        }
        // The world window is independent of the caster: it survives the Specter's death and only the timer/round end stops it.
        // 世界窗口独立于施法者：幽魂死亡不结束，只有计时或回合结束才关闭。
        otherworld.start(SpecterRules.SECOND_SKILL_DURATION_TICKS, kind ? caster.getUuid() : null);
        // Low-sanity swords appear and non-killers are slowed as soon as the window opens.
        // 窗口一开，低理智玩家的桃木剑立刻到位，非杀手立刻缓慢。
        SpecterPeachwoodService.refresh(world);
        SpecterOtherworldService.refresh(world);
        GameRecordManager.recordSkillUse(caster, SpecterRules.OTHERWORLD_SKILL_ID, null, null);
    }

    /**
     * Registers the Otherworld shield as a protection ({@link #answerHit}). Called once, from
     * {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把里世界护盾注册为一项保护（{@link #answerHit}）。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其在
     * 顺序中的位置。
     */
    public static void registerHitShield() {
        Protections.registerShield(OTHERWORLD_SHIELD_PROTECTION, SpecterSecondSkillService::answerHit);
    }

    /**
     * The Otherworld shield's answer to an attack, the same in both damage modes, any attack whatever its size (owner
     * 2026-11-30): a layer asked at Wathe's psycho-armour step ({@code WathePsychoArmourCompat.answerAtStep}). An attack
     * that passes that step passes it unspent (forced, the Ceremonial Sword, a reason that pierces the psycho armour:
     * the rope, the Savior's weapons, voodoo); otherwise {@code absorbed} once {@link #absorbLethalHit} has spent a
     * layer, so a piercing attack asks again for each layer it pierces, the Dream's brewed strength included (owner
     * ruling 4, 2026-12-03: one layer, in classic mode too, where the hook used to cancel without looking at the
     * budget); a barrier ({@code blocked}) to the AXMC's round, whose kill the shield always cancelled without asking
     * the round's budget. On the pool the landing asks it before the hit lands; in classic mode its hook
     * ({@code GameFunctionsSpecterShieldMixin}, at the step) asks it through {@code ClassicProtection}.
     * 里世界护盾对一次攻击的答复，两种伤害模式相同，任何攻击，无论大小（所有者 2026-11-30）：在 Wathe 疯魔护甲结算点被询问的一层
     * （{@code WathePsychoArmourCompat.answerAtStep}）。通过该结算点的攻击不消耗地通过它（强制、仪礼剑、穿透疯魔护甲的死因：绳索、
     * 救世主的武器、巫毒）；否则 {@link #absorbLethalHit} 消耗一层后答复 {@code absorbed}，因此带穿透的攻击每击穿一层就再问一次，
     * 巨幕的药水力量也是如此（所有者 2026-12-03 裁决 4：一层，原模式下亦然，那里的钩子以往取消击杀时不看额度）；对 AXMC 子弹是一道
     * 屏障（{@code blocked}），护盾一向在不询问子弹额度的情况下取消其击杀。血量池在受击落下前询问它；原模式下其钩子
     * （{@code GameFunctionsSpecterShieldMixin}，位于该结算点）经 {@code ClassicProtection} 询问它。
     */
    public static ProtectionAnswer answerHit(Attack attack) {
        return WathePsychoArmourCompat.answerAtStep(attack,
                () -> absorbLethalHit(attack.victim(), attack.killer(), attack.deathReason()), true);
    }

    /**
     * Spends one shield layer with Wathe's psycho-armour sound and a {@code shield_blocked} record, and answers true.
     * False (no layer left, or no open window) spends nothing. What the shield's rule ({@link #answerHit}) spends.
     * 消耗 1 层护盾，播放 Wathe 疯魔护甲音效并记录 {@code shield_blocked}，返回 true。返回 false（无剩余护盾或窗口未开启）时
     * 不消耗任何东西。即护盾规则（{@link #answerHit}）所消耗的。
     */
    public static boolean absorbLethalHit(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                          Identifier deathReason) {
        SpecterSecondSkillComponent component = SpecterSecondSkillComponent.KEY.get(victim);
        if (!component.consumeShieldLayer()) {
            return false;
        }
        victim.playSoundToPlayer(WatheSounds.ITEM_PSYCHO_ARMOUR, SoundCategory.MASTER, 5.0F, 1.0F);
        var event = GameRecordManager.event(GameRecordTypes.SHIELD_BLOCKED)
                .actor(victim)
                .put("source", SHIELD_SOURCE_ID.toString())
                .put("death_reason", deathReason.toString())
                .putInt("armour_remaining", component.getShieldLayers());
        if (killer != null) {
            event.target(killer);
        }
        event.record();
        return true;
    }

    /** Alive participants that meet {@code condition}. / 符合 {@code condition} 的存活参与者人数。 */
    private static int countLiving(ServerWorld world, Predicate<ServerPlayerEntity> condition) {
        int count = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.isSpectator()
                    || GameFunctions.isPlayerSpectatingOrCreative(player)
                    || !GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            if (condition.test(player)) {
                count++;
            }
        }
        return count;
    }
}
