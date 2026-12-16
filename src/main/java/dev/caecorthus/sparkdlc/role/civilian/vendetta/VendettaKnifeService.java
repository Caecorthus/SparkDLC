package dev.caecorthus.sparkdlc.role.civilian.vendetta;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Owns the server-authoritative successful revenge stab transaction, and the knife's stab in any other living
 * holder's hand (owner 2026-12-01, {@link VendettaKnifeRules}): such a holder stabs any living player in reach under
 * the knife's target rules (faction protection asked with Wathe's KNIFE reason, Last Escape), from the same packet,
 * and the blow that costs a kill uses the held knife up. The bond, the once-per-round count in
 * {@code VendettaPlayerComponent} and the terminal outcomes are the Vendetta's alone.
 *
 * <p>Body-health mode ({@code item.blade}, owner 2026-11-30): the Vendetta knife is a blade ({@link #PROFILE}). Held
 * in the main hand by an active Vendetta (Wathe records her dead, so the profile names its own wielder,
 * {@link #wieldsKnife}) it is sharpened by holding it in use for her own {@link VendettaKnifeRules#MINIMUM_HOLD_TICKS}
 * (10 ticks) and then stabs from the raised stance with the attack key; her client sends the same
 * {@link UseVendettaKnifeC2SPacket} from the stance instead of from the release, so a stab is accepted from the stance
 * ({@code BladeStrike.accepts}) instead of a qualified release. In the off hand, where no stance is raised, the
 * release still stabs. Either way a stab at the bound killer whom the pool covers deals 7
 * ({@code BladeRules.VENDETTA_KNIFE_STAB_DAMAGE}) on the part it strikes, through armour, and Wathe's kill call below
 * runs only when that leaves the pool lethal; the plain click is 0.1. The once-per-round knife is spent only by a blow
 * that costs a kill (lethal, or absorbed by a shield); a wound is free and may be repeated. A crow stand-in still
 * kills its owner outright. With health mode off a stab is the outright kill it always was, and since 2026-12-03 (one
 * attack in both modes) what it spends follows the same rule: a stab a shield took whole spends the knife there too,
 * and one an immunity voided does not.</p>
 *
 * 负责由服务端裁定的、成功复仇的那一刺，以及这把刀在其他存活持有者手中的刺击（所有者 2026-12-01，{@link VendettaKnifeRules}）：
 * 这样的持有者经同一个数据包、按小刀的目标规则（以 Wathe 的 KNIFE 死因询问的阵营保护、脱险）刺向距离内任意存活玩家，付出击杀
 * 代价的那一击会用掉手中的刀。绑定、{@code VendettaPlayerComponent} 中每局一次的计数与终结结果只属于仇杀客。
 *
 * <p>部位血量模式（{@code item.blade}，所有者 2026-11-30）：复仇刀是一把刀刃（{@link #PROFILE}）。由激活中的仇杀客握在主手时
 * （Wathe 把她记为死亡，因此该配置自行说明持用者，{@link #wieldsKnife}），按住使用达到她自己的
 * {@link VendettaKnifeRules#MINIMUM_HOLD_TICKS}（10 刻）即磨好，随后在举起的架势中用攻击键刺出；她的客户端改为从架势而非松手
 * 发送同一个 {@link UseVendettaKnifeC2SPacket}，因此一刺凭架势（{@code BladeStrike.accepts}）而非合格的松手被接受。握在副手时
 * 不会举起架势，松手仍然刺出。无论哪种方式，刺向血量池覆盖的绑定杀手的一刺都对其击中的部位经护甲造成 7
 * （{@code BladeRules.VENDETTA_KNIFE_STAB_DAMAGE}），只有当血量池因此致死时才执行下方 Wathe 的击杀调用；普通左键为 0.1。每局
 * 一次的刀只被付出击杀代价的一击（致命，或被护盾吸收）用掉；未致死的伤害不消耗，可以重复。乌鸦替身仍直接击杀其主人。血量模式
 * 关闭时一刺仍是一贯的直接击杀，而自 2026-12-03 起（两种模式下同一次攻击）它的花费遵循同一规则：被护盾整个接下的一刺在那里同样
 * 用掉刀，被免疫判为无效的一刺则不会。</p>
 */
public final class VendettaKnifeService {
    private static final long RELEASE_VALID_TICKS = 5L;
    private static final Map<UUID, QualifiedRelease> QUALIFIED_RELEASES = new HashMap<>();

    /**
     * The Vendetta knife as a blade; its numbers are in {@code BladeRules} (owner's damage sheet, 2026-11-30).
     * Registered from {@code VendettaKnifeLoadoutService.register}.
     * 作为刀刃的复仇刀；数值见 {@code BladeRules}（所有者伤害表，2026-11-30）。由 {@code VendettaKnifeLoadoutService.register}
     * 登记。
     */
    public static final BladeProfile PROFILE = BladeProfile
            .of(stack -> stack.getItem() instanceof VendettaKnifeItem, GameConstants.DeathReasons.KNIFE)
            .stabDamage(BladeRules.VENDETTA_KNIFE_STAB_DAMAGE)
            .reach(VendettaKnifeRules.MAX_RANGE)
            .stanceTicks(BladeRules.STANCE_TICKS)
            .sharpenedAfter((holder, stack) -> VendettaKnifeRules.MINIMUM_HOLD_TICKS)
            .wieldedBy(VendettaKnifeService::wieldsKnife)
            .plainClick((attacker, victim) -> {
                // Read before the hit: her lethal blow ends the bond. / 在命中之前读取：她的致命一击会结束绑定。
                boolean vendetta = VendettaInteractionService.isActiveVendetta(attacker);
                return costsAKill -> {
                    if (costsAKill) {
                        spendKnife(attacker, vendetta, Hand.MAIN_HAND);
                    }
                };
            })
            .build();

    private VendettaKnifeService() {
    }

    public static void use(ServerPlayerEntity attacker, int targetEntityId) {
        if (attacker == null || attacker.isSpectator()) {
            return;
        }
        if (SparkTraitsApi.blocksWeaponAction(attacker, new ItemStack(SparkDlcItems.vendettaKnife()))) {
            clearPlayer(attacker);
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getServerWorld());
        VendettaPlayerComponent component = VendettaPlayerComponent.KEY.get(attacker);
        Hand heldHand = heldKnifeHand(attacker);
        int heldTicks = consumeQualifiedRelease(attacker);
        // Body-health mode: the knife stabs from the stance, which stands for the charge, in whichever hand the blade
        // mechanic reads (owner 2026-12-01: the off hand too; BladeStrike.accepts below checks that hand); the release
        // record is still cleared above. / 部位血量模式：刀从架势刺出，架势即代表蓄力，刀刃机制读取哪只手就在哪只手（所有者
        // 2026-12-01：副手亦可；由下方 BladeStrike.accepts 检查那只手）；松手记录仍已在上方清除。
        boolean fromStance = BladeStance.maySharpen(attacker, PROFILE);
        if (fromStance) {
            heldTicks = VendettaKnifeRules.MINIMUM_HOLD_TICKS;
        }
        if (heldTicks < VendettaKnifeRules.MINIMUM_HOLD_TICKS) {
            return;
        }
        // Raven Form seam: the bound killer's crow in reach stands in for it (its owner); reach and sight were measured on
        // the crow. / 化鸦接缝：距离内的被绑定杀手的乌鸦以其主人代入；距离与视线已按乌鸦量取。
        Entity entity = BlackRavenCrowHits.stabStandIn(attacker,
                attacker.getServerWorld().getEntityById(targetEntityId), VendettaKnifeRules.MAX_RANGE);
        if (entity instanceof SeekerDeviceEntity) {
            if (heldHand != null && entity.canHit() && (!fromStance || BladeStrike.accepts(attacker, PROFILE))
                    && SeekerDeviceHits.onBladeStab(attacker, entity, VendettaKnifeRules.MAX_RANGE)) {
                attacker.swingHand(heldHand, true);
            }
            return;
        }
        if (!(entity instanceof ServerPlayerEntity target)) {
            return;
        }
        boolean crowStandIn = BlackRavenCrowTargets.isSubstituted(target);
        UUID boundKillerUuid = component.getBoundKillerUuid();
        boolean activeVendetta = game.isRunning()
                && game.isRole(attacker, SparkDlcRoles.vendetta())
                && WraithStateService.isActive(attacker)
                && component.isActive();
        // Any other holder (owner 2026-12-01): a living participant, who is never an active Vendetta (Wathe records
        // her dead). / 其他持有者（所有者 2026-12-01）：存活的参与者，其绝不会是激活的仇杀客（Wathe 把她记为死亡）。
        boolean livingHolder = !activeVendetta && RoundParticipants.LIVING_SURVIVOR.test(attacker);
        boolean targetAlive = !target.isSpectator()
                && GameFunctions.isPlayerPlayingAndAlive(target)
                && GameFunctions.isPlayerAliveAndSurvival(target);
        if (!VendettaKnifeRules.canAttempt(
                livingHolder,
                activeVendetta,
                component.isKnifeAvailable(),
                heldHand != null,
                boundKillerUuid != null && boundKillerUuid.equals(target.getUuid()),
                targetAlive,
                heldTicks,
                crowStandIn ? 0.0 : attacker.squaredDistanceTo(target),
                crowStandIn || attacker.canSee(target))) {
            return;
        }
        // The knife's target rules for a holder without a bond; the Vendetta's pair is settled by the bond itself.
        // 没有绑定的持有者适用小刀的目标规则；仇杀客的那一对由绑定本身裁定。
        if (livingHolder && (target == attacker
                || !SparkFactionApi.canAffectPlayer(attacker, target, GameConstants.DeathReasons.KNIFE, game)
                || SparkTraitsApi.isLastEscapeActive(target))) {
            return;
        }

        // A stance stab is taken here, before the parry can be spent; a refused one does nothing.
        // 架势刺击在此占用，位于格挡可能被消耗之前；被拒绝的一刺什么也不做。
        if (fromStance && !BladeStrike.accepts(attacker, PROFILE)) {
            return;
        }
        if (SparkTraitsApi.shouldCancelMeleeAttack(attacker, target, attacker.getStackInHand(heldHand))) {
            return;
        }
        boolean deadBefore = game.isPlayerDead(target.getUuid());
        // The kill call is unchanged; where the pool takes the stab it runs only for a blow that leaves the pool lethal
        // (BladeStrike.Stab, one attack in both modes). A blow that costs a kill (owner, 2026-11-30: lethal, or absorbed
        // by a shield, the kill taken back included; now in both modes, 2026-12-03) spends the knife: the holder's
        // one-use stack, or the Vendetta's once-per-round count, which a committed death of the bound killer has already
        // spent through VendettaTerminalService; a wound owes it to a bleed-out of that blow (owner 2026-12-02), paid
        // from the holder's hand if it still holds the knife (a knife that is gone costs nothing more).
        // 击杀调用保持不变；血量池接下这一刺时，只有使血量池致死的一击才会执行它（BladeStrike.Stab，两种模式下同一次攻击）。
        // 付出击杀代价的一击（所有者，2026-11-30：致命，或被护盾吸收，含被取消的击杀；2026-12-03 起两种模式一致）用掉这把刀：
        // 持有者的一次性物品堆，或仇杀客每局一次的计数——绑定杀手落定的死亡已经通过 VendettaTerminalService 用掉了它；伤势把它
        // 欠到因这一击流血而死之时（所有者 2026-12-02），届时持有者那只手里若仍握着刀就从中支付（刀已不在时不再付出任何代价）。
        BladeStrike.stab(attacker, target, PROFILE)
                .throughStandIn(crowStandIn)
                .whenKillIsPaid(() -> {
                    if (livingHolder) {
                        spendKnife(attacker, false, heldHand);
                    } else {
                        component.consumeKnifeForCostlyBlow();
                    }
                })
                .strike(() -> GameFunctions.killPlayer(target, true, attacker, GameConstants.DeathReasons.KNIFE));
        boolean deadAfter = game.isPlayerDead(target.getUuid());
        if (!VendettaKnifeRules.confirmedDeath(deadBefore, deadAfter)) {
            return;
        }

        GameRecordManager.recordItemUse(
                attacker,
                Registries.ITEM.getId(SparkDlcItems.vendettaKnife()),
                target,
                null
        );
        if (!BlackRavenCrowHits.playAtSubstitutedCrow(target, WatheSounds.ITEM_KNIFE_STAB, 1.0F, 1.0F)) {
            target.playSound(WatheSounds.ITEM_KNIFE_STAB, 1.0F, 1.0F);
        }
        attacker.swingHand(heldHand);
    }

    /**
     * Both sides: whether {@code holder} wields the Vendetta knife in the round ({@code BladeProfile.mayWield}): any
     * holder the blade's default rule accepts (playing and alive, no spectator; owner 2026-12-01), and an
     * active Vendetta of a running round, an active Wraith and no spectator. Wathe records her dead, so the blade's
     * default "playing and alive" would never let her raise a stance.
     * 两端通用：{@code holder} 是否在对局中持用复仇刀（{@code BladeProfile.mayWield}）：刀刃默认规则接受的任何持有者（在局中存活、
     * 不是旁观者；所有者 2026-12-01），以及进行中对局里激活的仇杀客、激活的冤魂，
     * 且不是旁观者。Wathe 把她记为死亡，因此刀刃默认的“在局中存活”永远不会让她举起架势。
     */
    public static boolean wieldsKnife(PlayerEntity holder) {
        return BladeProfile.playingAndAlive(holder)
                || holder != null && holder.getWorld() != null && !holder.isSpectator()
                && GameWorldComponent.KEY.get(holder.getWorld()).isRunning()
                && VendettaInteractionService.isActiveVendetta(holder)
                && WraithStateService.isActive(holder);
    }

    /**
     * Wathe's {@code AllowPlayerPunching} answer for a Vendetta knife in {@code attacker}'s main hand (registered in
     * {@code SparkDlcItems}). An active Vendetta keeps her rule: the knife's shove for herself and a click only
     * within her exact pair. Any other holder has the knife's contract (owner 2026-12-01): the shove, and a click at
     * an ordinary living player or at the Vendetta bound to that holder.
     * Wathe 的 {@code AllowPlayerPunching} 对 {@code attacker} 主手复仇刀的回答（在 {@code SparkDlcItems} 中注册）。激活的仇杀客
     * 沿用她的规则：自己获得小刀的推击，左键只在她那一对之内生效。其他持有者沿用小刀的规则（所有者 2026-12-01）：推击，以及打向
     * 普通存活玩家或与该持有者绑定的仇杀客的左键。
     */
    public static boolean mayPunch(PlayerEntity attacker, PlayerEntity victim) {
        if (VendettaInteractionService.isActiveVendetta(attacker)) {
            return attacker == victim || VendettaInteractionService.isExactPair(attacker, victim);
        }
        return attacker == victim
                || VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(attacker, victim);
    }

    /**
     * Pays for a blow that cost a kill: the Vendetta's once-per-round count, or, for a holder without a bond, the
     * knife in {@code hand} itself. / 为付出击杀代价的一击付费：仇杀客每局一次的计数；没有绑定的持有者则是 {@code hand} 中的
     * 这把刀本身。
     */
    private static void spendKnife(ServerPlayerEntity attacker, boolean vendetta, Hand hand) {
        if (vendetta) {
            VendettaPlayerComponent.KEY.get(attacker).consumeKnifeForCostlyBlow();
            return;
        }
        ItemStack held = attacker.getStackInHand(hand);
        if (held.isOf(SparkDlcItems.vendettaKnife())) {
            held.decrement(1);
        }
    }

    /** Records the real server-side release so a custom payload cannot skip the half-second charge. */
    public static void recordServerRelease(ServerPlayerEntity player, int heldTicks) {
        if (player == null || heldTicks < VendettaKnifeRules.MINIMUM_HOLD_TICKS
                || SparkTraitsApi.blocksWeaponAction(player, new ItemStack(SparkDlcItems.vendettaKnife()))) {
            if (player != null) {
                QUALIFIED_RELEASES.remove(player.getUuid());
            }
            return;
        }
        QUALIFIED_RELEASES.put(player.getUuid(), new QualifiedRelease(
                heldTicks,
                player.getServerWorld().getTime() + RELEASE_VALID_TICKS
        ));
    }

    public static void clearPlayer(ServerPlayerEntity player) {
        if (player != null) {
            QUALIFIED_RELEASES.remove(player.getUuid());
        }
    }

    public static void clearAll() {
        QUALIFIED_RELEASES.clear();
    }

    private static Hand heldKnifeHand(ServerPlayerEntity player) {
        if (player.getMainHandStack().isOf(SparkDlcItems.vendettaKnife())) {
            return Hand.MAIN_HAND;
        }
        if (player.getOffHandStack().isOf(SparkDlcItems.vendettaKnife())) {
            return Hand.OFF_HAND;
        }
        return null;
    }

    private static int consumeQualifiedRelease(ServerPlayerEntity player) {
        QualifiedRelease release = QUALIFIED_RELEASES.remove(player.getUuid());
        return release != null && player.getServerWorld().getTime() <= release.expiresAt()
                ? release.heldTicks() : -1;
    }

    private record QualifiedRelease(int heldTicks, long expiresAt) {
    }
}
