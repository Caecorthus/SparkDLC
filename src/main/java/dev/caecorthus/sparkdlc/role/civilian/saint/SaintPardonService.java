package dev.caecorthus.sparkdlc.role.civilian.saint;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeWeapons;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverTomahawkService;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotScope;
import dev.caecorthus.sparkdlc.role.killer.dream.DreamRole;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostThreat;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPlayerComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.function.Supplier;

/**
 * The Saint pays on the press, not the hit. Only the counter remembers the weapon from the hit.
 * 圣徒按键时才扣费，不在受击时扣费。反制用的是命中时的武器。
 */
public final class SaintPardonService {
    /** Only unambiguous causes: a projectile may hit long after a hand swap. / 只列唯一对应的死因，投射物命中时可能早已换手。 */
    private static final Map<Identifier, Supplier<Item>> WEAPONS = Map.ofEntries(
            Map.entry(GameConstants.DeathReasons.BAT, () -> WatheItems.BAT),
            Map.entry(UndercoverTomahawkService.DEATH_REASON, SparkDlcItems::tacticalTomahawk),
            Map.entry(DreamRole.AXE_DEATH, SparkDlcItems::dreamAxe),
            Map.entry(SparkDlcDeathReasons.CEREMONIAL_BLADE, SparkDlcItems::ceremonialSword),
            Map.entry(SparkDlcDeathReasons.BARBARIAN_KNIFE, SparkDlcItems::barbarianKnife),
            Map.entry(SparkDlcDeathReasons.STRANGLED, SparkDlcItems::rope),
            Map.entry(SparkDlcDeathReasons.THROWING_KNIFE, SparkDlcItems::throwingKnife),
            Map.entry(SparkDlcDeathReasons.ORA_FIST, SparkDlcItems::oraFist),
            Map.entry(SparkDlcDeathReasons.MISCHIEF_PENCIL, SparkDlcItems::mischiefPencil),
            Map.entry(SparkDlcDeathReasons.SPHINX_HAO_FIST, SparkDlcItems::sphinxHaoHandGun),
            Map.entry(SparkDlcDeathReasons.CRIMSON_WITHER_SKULL, SparkDlcItems::witherGohei),
            Map.entry(SparkDlcDeathReasons.POTION_SHELL, SparkDlcItems::potionLauncher),
            Map.entry(SparkDlcDeathReasons.POTION_BACKBLAST, SparkDlcItems::potionLauncher),
            Map.entry(SparkDlcDeathReasons.INCENDIARY_GRENADE, SparkDlcItems::incendiaryGrenade),
            Map.entry(SparkDlcDeathReasons.NINJA_SHURIKEN_KILL, SparkDlcItems::ninjaShuriken));

    private SaintPardonService() {
    }

    public static boolean mayOpen(ServerPlayerEntity saint, ServerPlayerEntity attacker, Identifier reason) {
        return !saint.isSpectator() && PlayerShopComponent.KEY.get(saint).getBalance() >= SaintRules.PARDON_COST
                && !SaintGunShotService.isNonLethalShot(saint, attacker, reason);
    }

    /**
     * A second needle can leave one tick between the interaction and Wathe's lethal hit. Resolve that hit before
     * billing a whiff. Wathe clears the timer before asking protections, so the normal tick cannot hit twice.
     * 第二针可能让毒发只差一刻。先让 Wathe 结算这次致命伤，再判断是否空放。Wathe 在询问保护前就清掉计时，正常刻不会重复毒发。
     */
    public static void resolveDueNeedle(ServerPlayerEntity saint) {
        PlayerPoisonComponent poison = PlayerPoisonComponent.KEY.get(saint);
        if (poison.poisonTicks == 1 && poison.poisoner != null
                && SparkTraitsApi.isNeedlePoisonKill(saint.getUuid(), GameConstants.DeathReasons.POISON)
                && saint.getServerWorld().getPlayerByUuid(poison.poisoner) instanceof ServerPlayerEntity attacker
                && mayOpen(saint, attacker, GameConstants.DeathReasons.POISON)) {
            poison.serverTick();
        }
    }

    public static boolean tryPay(ServerPlayerEntity saint) {
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(saint);
        if (shop.getBalance() < SaintRules.PARDON_COST) {
            saint.sendMessage(Text.translatable("message.sparkdlc.saint.pardon.poor"), true);
            return false;
        }
        shop.addToBalance(-SaintRules.PARDON_COST);
        return true;
    }

    /**
     * A delayed death cannot identify its weapon by the attacker's current hand. A forced shot is not the pawn's.
     * 延迟致死不能按攻击者当下的手持物推断武器。强制开枪也不算被操控者的武器。
     */
    public static @Nullable Item weaponAtHit(ServerPlayerEntity saint, ServerPlayerEntity attacker, Identifier reason) {
        if (DominatorForcedShotScope.isFiring(attacker)) {
            return null;
        }
        DeathCause cause = DeathCause.of(saint, reason);
        Item hint = SparkTraitsApi.attackWeaponHint(attacker, saint, cause);
        if (hint != null) {
            return hint;
        }
        Supplier<Item> weapon = WEAPONS.get(cause.weapon());
        if (weapon != null) {
            return weapon.get();
        }
        if (cause.ofCondition()) {
            return null;
        }
        ItemStack blade = BladeStance.bladeStack(attacker);
        BladeProfile profile = BladeProfiles.of(blade);
        if (profile != null && profile.deathReason().equals(reason)) {
            return blade.getItem();
        }
        ItemStack main = attacker.getMainHandStack();
        if (GameConstants.DeathReasons.KNIFE.equals(reason)) {
            return DecreeWeapons.isKnife(main) ? main.getItem() : WatheItems.KNIFE;
        }
        if (SaintRules.isGunDeathReason(reason) && SackGhostThreat.isGun(main)) {
            return main.getItem();
        }
        return null;
    }

    /**
     * Wathe queues disarm before the shot kills. Only the shot opening this window hands its penalty to the replay.
     * Wathe 在枪杀前就安排缴枪。只有开启本次窗口的那一枪才把惩罚留到重放时结算。
     */
    public static void declareRevolverPenalty(BodyHit.Builder shot, ServerPlayerEntity victim, Runnable penalty) {
        FerrymanPlayerComponent pardon = FerrymanPlayerComponent.KEY.get(victim);
        if (!SaintGunShotService.isSaint(victim) || pardon.isPardoning()) {
            shot.punishment(penalty);
            return;
        }
        shot.onOutcome(outcome -> {
            if (pardon.isPardoning()) {
                pardon.holdRevolverPenalty(penalty);
            }
        });
        shot.punishment(() -> {
            if (pardon.revolverPenalty() != penalty) {
                penalty.run();
            }
        });
    }

    public static void counter(ServerPlayerEntity saint, ServerPlayerEntity attacker, @Nullable Item weapon) {
        if (attacker.isRemoved() || !GameFunctions.isPlayerPlayingAndAlive(attacker)) {
            return;
        }
        if (weapon != null) {
            SparkTraitsApi.setExactItemCooldownRemaining(attacker, weapon, SaintRules.PARDON_WEAPON_TICKS);
            SparkTraitsApi.imposeWeaponLock(attacker, weapon, SaintRules.PARDON_WEAPON_TICKS);
        }
        if (SackGhostThreat.carriesGun(saint)) {
            SaintGunShotService.rootAndHighlight(attacker);
        }
    }
}
