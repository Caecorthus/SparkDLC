package dev.caecorthus.sparkdlc.role.civilian.knight.duel;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.role.civilian.knight.KnightRules;
import dev.caecorthus.sparkdlc.role.civilian.saint.SaintGunShotService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Duel interference rule: while the duel variable ({@link KnightDuelWorldComponent#active()} is 1), an attack on a
 * duelist by a player outside the pair, with a human-caused lethal reason ({@link #HUMAN_LETHAL_REASONS}), gets its
 * attacker force-killed with {@link SparkDlcDeathReasons#DUEL_INTERFERENCE}. Since 2026-12-03 (mode parity, owner
 * ruling 3, "这个也改") this is a protection that never voids ({@link #answer}), asked before any shield in both damage
 * modes, so a third party's attack is punished even when a shield then stops it, on the pool a wound included. Ordinary
 * non-lethal hits (the Saint's shot) and non-damage kills never trigger it. The attacker's kill is forced and
 * trait-terminal, so their traits and every shield are bypassed; the victim's damage still resolves. When the
 * interferer is good for the Knight and the Knight's target really dies of the interference, the Knight dies as well,
 * with {@link SparkDlcDeathReasons#DUEL_TARGET_STOLEN} ({@link #atKill}, {@link #afterKill}). Both judge a death by
 * its weapon ({@code DeathCause}, owner ruling 5): a bleed-out from a third party's wound counts as that weapon.
 * 决斗干扰规则：决斗变量（{@link KnightDuelWorldComponent#active()} 为 1）期间，局外玩家以 {@link #HUMAN_LETHAL_REASONS} 中的人为
 * 致死原因攻击决斗者时，会以 {@link SparkDlcDeathReasons#DUEL_INTERFERENCE} 强制击杀该玩家。自 2026-12-03（模式互通，所有者裁决 3，
 * 「这个也改」）起，这是一项从不判无效的保护（{@link #answer}），在两种伤害模式下都先于任何护盾询问，因此第三方的攻击即使随后被
 * 护盾挡下也会受罚，在血量池上一次伤势同样如此。普通非致命攻击（圣徒的枪击）与非伤害类死亡不会触发。攻击者的死亡为强制且是词条的
 * 终结原因，绕过其词条与一切护盾；受害者的伤害仍正常结算。若干扰者对骑士而言是好人、且骑士的决斗目标确实死于这次干扰，骑士也会以
 * {@link SparkDlcDeathReasons#DUEL_TARGET_STOLEN} 死亡（{@link #atKill}、{@link #afterKill}）。两者都按武器评判一次死亡
 * （{@code DeathCause}，所有者裁决 5）：第三方造成的伤口引发的流血致死算作那件武器的击杀。
 */
public final class KnightDuelInterference {
    /**
     * The duel interference as a protection (an immunity that never voids). Not saved, not on the wire.
     * 决斗干扰作为一项保护（从不判无效的免疫）。不保存，也不上线路。
     */
    public static final Identifier PROTECTION = SparkDLC.id("knight_duel_interference");

    /**
     * Human-caused lethal reasons from this pack: Wathe weapon damage, every player-caused kill of the mod's own
     * roles, the role-kit kills (the Bomber's bomb drone credits {@code sparkdlc:drone_explosion} since 2026-12-14,
     * {@code noellesroles:bomb} before), and the NoellesRoles attacks reachable here. Self-inflicted penalties,
     * duel-rule deaths and environment reasons stay out.
     * 本整合包中的人为致死原因：Wathe 武器伤害、本模组自有职业全部由玩家造成的击杀、职业增强的击杀（炸弹客的炸弹无人机自
     * 2026-12-14 起记 {@code sparkdlc:drone_explosion}，此前记 {@code noellesroles:bomb}），以及此处可触发的 NoellesRoles 攻击。
     * 自杀式惩罚、决斗规则死亡与环境死因不在其中。
     */
    private static final Set<Identifier> HUMAN_LETHAL_REASONS = Set.of(
            // Wathe weapon damage. / Wathe 武器伤害。
            GameConstants.DeathReasons.GENERIC,
            GameConstants.DeathReasons.KNIFE,
            GameConstants.DeathReasons.GUN,
            GameConstants.DeathReasons.BAT,
            GameConstants.DeathReasons.GRENADE,
            GameConstants.DeathReasons.POISON,
            // Player-caused kills of the mod's own roles. / 本模组自有职业由玩家造成的击杀。
            SparkDlcDeathReasons.CEREMONIAL_BLADE,
            SparkDlcDeathReasons.MIGHTY_FORCE,
            SparkDlcDeathReasons.PIERCED_BY_RAY,
            SparkDlcDeathReasons.NINJA_KNIFE_KILL,
            SparkDlcDeathReasons.NINJA_SHURIKEN_KILL,
            SparkDlcDeathReasons.THROWING_KNIFE,
            SparkDlcDeathReasons.RIVAL_LONGBLADE,
            SparkDlcDeathReasons.BARBARIAN_KNIFE,
            SparkDlcDeathReasons.ORA_FIST,
            SparkDlcDeathReasons.INCENDIARY_GRENADE,
            SparkDlcDeathReasons.BELL_TOLL,
            SparkDlcDeathReasons.TIME_STOLEN,
            SparkDlcDeathReasons.SWORDFISH_STAB,
            SparkDlcDeathReasons.POTION_SHELL,
            SparkDlcDeathReasons.POTION_BACKBLAST,
            SparkDlcDeathReasons.FIEND_DEVOURED,
            SparkDlcDeathReasons.CRIMSON_WITHER_SKULL,
            SparkDlcDeathReasons.STRANGLED,
            dev.caecorthus.sparkdlc.role.killer.dream.DreamRole.AXE_DEATH,
            dev.caecorthus.sparkdlc.role.killer.dream.DreamRole.ARROW_DEATH,
            SparkDlcDeathReasons.SPHINX_HAO_FIST,
            // Savior pistol and lightsaber: terminal, but still a player's kill. / 救世主手枪与光剑：终结死因，但仍是玩家击杀。
            SaviorRules.PISTOL_DEATH_REASON,
            SaviorRules.LIGHTSABER_DEATH_REASON,
            // Role-kit player-caused kills (Undercover tomahawk, Partygoer). / 职业增强由玩家造成的击杀（卧底战术斧、派对客）。
            Identifier.of("sparkdlc", "tomahawk"),
            Identifier.of("sparkdlc", "partygoer_eaten"),
            Identifier.of("sparkdlc", "partygoer_kicked"),
            SparkDlcDeathReasons.DRONE_EXPLOSION,
            // NoellesRoles attacks used in this pack. / 本整合包使用的 NoellesRoles 攻击。
            Identifier.of("noellesroles", "bomb"),
            Identifier.of("noellesroles", "throwing_axe"),
            Identifier.of("noellesroles", "demon_hunter_shot"),
            Identifier.of("noellesroles", "assassinated")
    );

    private KnightDuelInterference() {
    }

    /**
     * The interference as a protection that never voids, the same in both damage modes
     * ({@code SparkDLC#registerProtections}, at the place of its classic hook: HEAD 1000, its config entry after the
     * Jester's fake corpse, before the Rope's interrupt; {@code GameFunctionsKnightDuelInterferenceMixin} asks it through
     * {@code ClassicProtection}): an attack that interferes with the duel ({@link #interferes}, judged by the attack's
     * own weapon) punishes its attacker at once, before any shield is asked, so also when a shield then stops it (owner
     * ruling 3 of 2026-12-03). An attack an earlier immunity voided never reaches it. Always {@code pass}: the victim's
     * own protections still answer.
     * 干扰作为一项从不判无效的保护，两种伤害模式相同（{@code SparkDLC#registerProtections}，位于其原模式钩子的位置：HEAD 1000，
     * 配置条目在小丑假尸体之后、绳索打断之前；{@code GameFunctionsKnightDuelInterferenceMixin} 经 {@code ClassicProtection} 询问它）：
     * 干扰决斗的攻击（{@link #interferes}，按攻击自身的武器评判）立即处死其攻击者，先于任何护盾被询问，因此随后被护盾挡下时同样如此
     * （所有者 2026-12-03 裁决 3）。被更早的免疫判为无效的攻击到不了这里。总是答复 {@code pass}：受害者自己的保护仍会作答。
     */
    public static ProtectionAnswer answer(Attack attack) {
        ServerPlayerEntity attacker = attack.killer();
        if (interferes(attack.victim(), attacker, attack.deathReason())) {
            punish(attacker, SparkDlcDeathReasons.DUEL_INTERFERENCE);
        }
        return ProtectionAnswer.pass();
    }

    /**
     * At the HEAD of every kill call ({@code GameFunctionsKnightDuelInterferenceMixin}, before the protection is
     * asked): the Knight to kill afterwards if this death of the Knight's target is the work of an interferer who is good
     * for the Knight ({@link #afterKill}), else null; the pair and the faction are read now, before the interferer is
     * punished or the duel ends. The death is judged by its cause ({@code DeathCause}, owner ruling 5): a bleed-out of a
     * duelist counts as the kill of the weapon that wounded, by the player it is credited to. Such a condition's death
     * is no attack, so the protection never answered it ({@link #answer}); its interferer is punished here instead.
     * 在每次击杀调用的 HEAD（{@code GameFunctionsKnightDuelInterferenceMixin}，先于询问保护）：若骑士决斗目标的这次死亡出自一名对
     * 骑士而言是好人的干扰者，返回之后要处死的骑士（{@link #afterKill}），否则为 null；决斗双方与阵营在此刻、在干扰者受罚或决斗结束
     * 之前读取。死亡按其死因评判（{@code DeathCause}，所有者裁决 5）：决斗者的流血致死算作造成伤口的武器的击杀，记在被记名的玩家
     * 名下。这种伤病状态的死亡不是攻击，保护从未对它作答（{@link #answer}）；因此其干扰者改在这里受罚。
     */
    public static @Nullable ServerPlayerEntity atKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                                      Identifier reason) {
        DeathCause cause = DeathCause.of(victim, reason);
        ServerPlayerEntity attacker = killer != null ? killer : cause.attacker();
        if (!interferes(victim, attacker, cause.weapon())) {
            return null;
        }
        ServerWorld world = victim.getServerWorld();
        KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(world);
        // Snapshot the pair and faction before punishing the attacker or ending the duel.
        // 在处死干扰者或结束决斗前，记录决斗双方和干扰者的阵营。
        ServerPlayerEntity knight = duel.isTarget(victim.getUuid())
                && KnightRules.isGoodForKnight(attacker, GameWorldComponent.KEY.get(world))
                ? world.getPlayerByUuid(duel.knight()) instanceof ServerPlayerEntity player ? player : null
                : null;
        if (cause.ofCondition()) {
            punish(attacker, SparkDlcDeathReasons.DUEL_INTERFERENCE);
        }
        return knight;
    }

    /**
     * Whether {@code attacker}'s {@code weapon} on {@code victim} interferes with the duel: a human-caused lethal reason,
     * a living player outside the pair attacking a duelist while the duel variable is 1, and not the Saint's shot, which
     * never kills (it roots and lights the target up instead), so it is a non-lethal hit and, like every other
     * non-lethal hit, no interference.
     * {@code attacker} 以 {@code weapon} 对 {@code victim} 的攻击是否干扰决斗：人为致死原因，决斗变量为 1 时局外的存活玩家攻击决斗者，
     * 且不是圣徒的枪击——它永不致死（改为禁锢并点亮目标），属于非致死命中，与其他非致死命中一样不算干扰决斗。
     */
    private static boolean interferes(ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker,
                                      @Nullable Identifier weapon) {
        if (weapon == null || !HUMAN_LETHAL_REASONS.contains(weapon)) {
            return false;
        }
        if (attacker == null || attacker == victim || !isThirdParty(victim, attacker)) {
            return false;
        }
        return !SaintGunShotService.isNonLethalShot(victim, attacker, weapon);
    }

    /**
     * Called after Wathe's {@code killPlayer} returns: when a good interferer actually killed the Knight's target, the
     * Knight dies too, with {@link SparkDlcDeathReasons#DUEL_TARGET_STOLEN} (the Knight did not interfere himself).
     * 在 Wathe 的 {@code killPlayer} 返回后调用：好人干扰者确实杀死了骑士的决斗目标时，骑士也随之死亡，死因为
     * {@link SparkDlcDeathReasons#DUEL_TARGET_STOLEN}（骑士本人并未干扰决斗）。
     */
    public static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity knight) {
        if (knight != null && GameWorldComponent.KEY.get(victim.getWorld()).isPlayerDead(victim.getUuid())
                && !SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
            punish(knight, SparkDlcDeathReasons.DUEL_TARGET_STOLEN);
        }
    }

    /**
     * Duel variable is 1, the victim is a duelist, and the attacker is a living player outside the pair.
     * 决斗变量为 1、受害者是决斗者，且攻击者是局外的存活玩家。
     */
    private static boolean isThirdParty(ServerPlayerEntity victim, ServerPlayerEntity attacker) {
        if (!(victim.getWorld() instanceof ServerWorld world)) {
            return false;
        }
        KnightDuelWorldComponent duel = KnightDuelWorldComponent.KEY.get(world);
        return duel.active() && duel.isDuelist(victim.getUuid()) && !duel.isDuelist(attacker.getUuid());
    }

    private static void punish(ServerPlayerEntity player, Identifier reason) {
        if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
            return;
        }
        // Forced + terminal: bypasses the player's traits and every shield. / 强制 + 终结：绕过该玩家的词条与一切护盾。
        GameFunctions.killPlayer(player, true, null, reason, true);
    }
}
