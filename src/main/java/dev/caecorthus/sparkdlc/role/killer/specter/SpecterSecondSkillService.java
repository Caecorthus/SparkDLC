package dev.caecorthus.sparkdlc.role.killer.specter;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.doctor4t.wathe.api.event.ShouldPiercePsychoArmour;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Specter skill two, server-authoritative: opens the 30 s Otherworld window and gives the caster Speed II,
 * invisibility and a Specter-owned shield of 3 layers per alive player with effective real sanity at or below 35
 * ({@link SpecterRules#isLowSanity}). The shield is not Wathe psycho mode: {@link #absorbLethalHit} spends one layer
 * per lethal hit at the position of Wathe's psycho armour (after every {@code KillPlayer.BEFORE} listener; forced
 * kills and {@code ShouldPiercePsychoArmour} reasons such as the Savior pistol/lightsaber go through).
 * 幽魂技能二，服务端权威：开启 30 秒里世界窗口，给予施放者速度 II、隐身，以及幽魂自有的护盾：每个存活且有效真实理智不高于
 * 35 的玩家（{@link SpecterRules#isLowSanity}）提供 3 层。护盾不是 Wathe 疯魔模式：{@link #absorbLethalHit} 在 Wathe 疯魔护甲
 * 的位置（所有 {@code KillPlayer.BEFORE} 监听之后）每次致命攻击消耗 1 层；强制击杀与 {@code ShouldPiercePsychoArmour} 死因
 * （如救世主手枪/光剑）直接穿过。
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
        if (!component.activate(countLowSanityPlayers(world) * SpecterRules.SECOND_SKILL_SHIELD_PER_LOW_SANITY)) {
            return;
        }
        // The world window is independent of the caster: it survives the Specter's death and only the timer/round end stops it.
        // 世界窗口独立于施法者：幽魂死亡不结束，只有计时或回合结束才关闭。
        SpecterOtherworldComponent.KEY.get(world).start(SpecterRules.SECOND_SKILL_DURATION_TICKS);
        // Low-sanity swords appear and non-killers are slowed as soon as the window opens.
        // 窗口一开，低理智玩家的桃木剑立刻到位，非杀手立刻缓慢。
        SpecterPeachwoodService.refresh(world);
        SpecterOtherworldService.refresh(world);
        GameRecordManager.recordSkillUse(caster, SpecterRules.OTHERWORLD_SKILL_ID, null, null);
    }

    /**
     * Registers the Otherworld shield on the body-health pool ({@link #answerHit}). Called once, from
     * {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把里世界护盾注册到部位血量池上（{@link #answerHit}）。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其在
     * 顺序中的位置。
     */
    public static void registerHitShield() {
        Protections.registerShield(OTHERWORLD_SHIELD_PROTECTION, SpecterSecondSkillService::answerHit);
    }

    /**
     * The Otherworld shield's answer to a hit on the body-health pool, any hit whatever its size (owner 2026-11-30):
     * {@code absorbed} once {@link #absorbLethalHit} has spent a layer; a piercing hit asks again for each layer it
     * pierces, as each of the Peachwood Sword's repeated kills spends one at kill time. A reason that pierces the
     * psycho armour ({@code ShouldPiercePsychoArmour}: the rope, the Savior's weapons, voodoo) passes it unspent, as it
     * does at kill time, where the shield sits behind that same answer; so does the Ceremonial Sword, whose kill turns
     * that answer to "pierces" ({@code GameFunctionsCeremonialSwordProtectionMixin}) and so never reaches the shield;
     * so does a hit with no layer left. The AXMC's shot (a hit landed inside its pierce scope,
     * {@code SparkRoleApi.piercingShotAmmoId}) spends a layer and is {@code blocked}: at kill time its pierce budget is
     * never asked here, the shield cancels its one {@code killPlayer} ({@code GameFunctionsSpecterShieldMixin}).
     * 里世界护盾对部位血量池上一次受击的答复，任何受击，无论大小（所有者 2026-11-30）：{@link #absorbLethalHit} 消耗一层后答复
     * {@code absorbed}；带穿透的受击每击穿一层就再询问一次，与击杀时桃木剑的每次重复击杀各消耗一层一致。穿透疯魔护甲的死因
     * （{@code ShouldPiercePsychoArmour}：绳索、救世主的武器、巫毒）不消耗它而直接通过，与击杀时一致——在那里护盾就位于同一答复
     * 之后；仪礼剑同样通过，它的击杀把该答复改为“穿甲”（{@code GameFunctionsCeremonialSwordProtectionMixin}），因此从不到达护盾；
     * 没有剩余护盾层的受击同样通过。AXMC 的射击（在其穿透作用域内落下的受击，{@code SparkRoleApi.piercingShotAmmoId}）消耗一层并
     * 被 {@code blocked}：击杀时这里从不询问它的穿透预算，护盾取消它唯一的一次 {@code killPlayer}
     * （{@code GameFunctionsSpecterShieldMixin}）。
     */
    public static ProtectionAnswer answerHit(Attack hit) {
        ServerPlayerEntity victim = hit.victim();
        Identifier deathReason = hit.deathReason();
        if (CeremonialSwordProtectionPolicy.pierces(deathReason)
                || ShouldPiercePsychoArmour.EVENT.invoker().pierces(victim, deathReason)) {
            return ProtectionAnswer.pass();
        }
        ServerPlayerEntity killer = hit.killer();
        if (!absorbLethalHit(victim, killer, deathReason)) {
            return ProtectionAnswer.pass();
        }
        return killer != null && SparkRoleApi.piercingShotAmmoId(victim, killer, deathReason) != null
                ? ProtectionAnswer.blocked() : ProtectionAnswer.absorbed();
    }

    /**
     * Spends one shield layer with Wathe's psycho-armour sound and a {@code shield_blocked} record, and answers true.
     * False (no layer left, or no open window) spends nothing. Called by {@code GameFunctionsSpecterShieldMixin} only
     * for a non-forced, non-piercing kill outside the kill of a hit it has already answered, so that the kill is
     * cancelled, and by {@link #answerHit} for a hit on the body-health pool.
     * 消耗 1 层护盾，播放 Wathe 疯魔护甲音效并记录 {@code shield_blocked}，返回 true。返回 false（无剩余护盾或窗口未开启）时
     * 不消耗任何东西。由 {@code GameFunctionsSpecterShieldMixin} 仅在非强制、非穿盾、且不属于它已作答受击的击杀中调用，以取消
     * 击杀；也由 {@link #answerHit} 为部位血量池上的受击调用。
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

    /**
     * Alive participants with effective real sanity at or below 35 ({@link SpecterRules#isLowSanity}); fake-mood roles
     * never count. / 有效真实理智不高于 35 的存活参与者（{@link SpecterRules#isLowSanity}）；虚假理智职业不计。
     */
    private static int countLowSanityPlayers(ServerWorld world) {
        int count = 0;
        for (ServerPlayerEntity player : world.getPlayers()) {
            if (player.isSpectator()
                    || GameFunctions.isPlayerSpectatingOrCreative(player)
                    || !GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            if (SpecterRules.isLowSanity(player)) {
                count++;
            }
        }
        return count;
    }
}
