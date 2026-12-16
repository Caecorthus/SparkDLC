/*
 * Derived from StarRailExpress BarbarianKnifeItem and BarbarianRole.onUseKnifeHit at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.barbarianknife;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Barbarian Blade's server half: the stab of whoever holds it, and the blade's own deletion. Nothing here reads a
 * role or the berserk form (iron rule, owner 2026-12-01); what decides a stab is the round (a living, connected
 * participant in survival), the hand that holds the blade, the completed charge, the item cooldown, the trait weapon
 * blocks, and the knife's target rules (a living player in reach and in sight, never oneself, the faction protection
 * of the target asked with the blade's own reason, Last Escape, the Raven Form stand-in).
 *
 * <p><b>One attack in both modes.</b> The stab is a {@code BladeStrike.stab}: the Wathe knife's stab damage
 * ({@code BladeRules.KNIFE_STAB_DAMAGE}) on the body part struck where the pool takes it, the kill call below in
 * classic mode, death reason {@link SparkDlcDeathReasons#BARBARIAN_KNIFE}. It declares no punishment and no
 * consequence of a civilian's death: a kill with the blade carries no penalty (StarRailExpress, and the reason is not
 * the Wathe knife's, so the Recruit / Noa / Veteran knife rules never read it).</p>
 *
 * <p><b>Always ready.</b> The profile is {@code alwaysReadyFor(everybody)}, as the Kunai's: the release of the charged
 * blade stabs in health mode too, with no stance. A stance would end on the blade's own cooldown after the first stab
 * and then leave the stance's price (33 % of a kill cooldown per stab, or 10 s for none) on top of it: two cooldowns
 * for one blow. The charge is the item's own ({@link #recordServerRelease}).</p>
 *
 * <p><b>Cooldown.</b> Every accepted blow, that is every stab an immunity did not void (a kill, a kill taken back, a
 * wound on the pool, a blow a shield absorbed), starts {@code BarbarianRules.KNIFE_COOLDOWN_TICKS} on the item
 * (StarRailExpress: after every knife hit). It is declared as {@code onOutcome}, not {@code whenKillIsPaid}: that one
 * would also fire when a wound bleeds out later, and start a cooldown out of nothing. A plain click pays it when it
 * costs what a kill costs, as every blade's.</p>
 *
 * <p><b>Deletion.</b> The blade is deleted when its holder dies and when the round ends, read from the item alone; it
 * cannot be dropped ({@code mixin.item.barbarianknife.PlayerEntityBarbarianKnifeDropMixin}).</p>
 *
 * 野人利刃的服务端部分：任何持有者的刺击，以及利刃自身的删除。这里不读取职业或魔了形态（铁令，所有者 2026-12-01）；决定一刺的是
 * 对局（在线、存活、生存模式的参与者）、握着利刃的手、完成的蓄力、物品冷却、词条对武器的封锁，以及小刀的目标规则（距离内、视线内的
 * 存活玩家，不能是自己；以利刃自己的死因询问目标的阵营保护；脱险；化鸦替身）。
 *
 * <p><b>两种模式下同一次攻击。</b>刺击是一次 {@code BladeStrike.stab}：血量池接下时对击中的部位造成 Wathe 小刀的刺击伤害
 * （{@code BladeRules.KNIFE_STAB_DAMAGE}），原模式下执行下方的击杀调用，死因为 {@link SparkDlcDeathReasons#BARBARIAN_KNIFE}。
 * 它不声明任何惩罚，也不声明好人死亡的后果：用利刃击杀不受任何惩罚（StarRailExpress 如此；且死因不是 Wathe 小刀的，因此新兵、
 * 诺亚、老兵等按小刀判定的规则都读不到它）。</p>
 *
 * <p><b>随时可刺。</b>配置为 {@code alwaysReadyFor(所有人)}，与苦无相同：血量模式下蓄力后松手同样直接刺出，没有架势。若使用架势，
 * 第一刺之后利刃自己的冷却就会结束架势，架势再留下自己的代价（每刺击杀冷却的 33%，一刺未出则 10 秒）：一击两份冷却。蓄力由物品
 * 自己负责（{@link #recordServerRelease}）。</p>
 *
 * <p><b>冷却。</b>每一次被接受的出手——即未被免疫判为无效的每一刺（击杀、被取消的击杀、血量池上的伤势、被护盾吸收的一击）——都让
 * 物品进入 {@code BarbarianRules.KNIFE_COOLDOWN_TICKS} 的冷却（StarRailExpress：每次刀命中之后）。它以 {@code onOutcome} 而非
 * {@code whenKillIsPaid} 声明：后者在伤口之后流血致死时还会再触发，凭空开始一次冷却。普通左键与其他刀一样，在付出击杀代价时支付它。</p>
 *
 * <p><b>删除。</b>持有者死亡时与回合结束时删除利刃，只看物品；它不可丢弃
 * （{@code mixin.item.barbarianknife.PlayerEntityBarbarianKnifeDropMixin}）。</p>
 */
public final class BarbarianKnifeService {
    /** The Wathe knife's reach. / Wathe 小刀的距离。 */
    public static final double REACH = 3.0D;
    /** How long a qualified release waits for its stab packet. / 合格的松手等待其刺击数据包的时长。 */
    private static final long RELEASE_VALID_TICKS = 5L;
    private static final Map<UUID, Long> QUALIFIED_RELEASES = new HashMap<>();

    /**
     * The blade as a weapon of the blade mechanic (see the class comment for the always-ready choice).
     * 作为刀刃机制中一把武器的利刃（“随时可刺”的取舍见类注释）。
     */
    public static final BladeProfile PROFILE = BladeProfile
            .of(BarbarianKnifeItem::isBlade, SparkDlcDeathReasons.BARBARIAN_KNIFE)
            .stabDamage(BladeRules.KNIFE_STAB_DAMAGE)
            .reach(REACH)
            .alwaysReadyFor(holder -> true)
            .plainClick((attacker, victim) -> costsAKill -> {
                if (costsAKill) {
                    coolDown(attacker);
                }
            })
            .build();

    private static boolean registered;

    private BarbarianKnifeService() {
    }

    /**
     * Registered once, last in {@code SparkDLC#onInitialize}: the blade profile, the release bookkeeping's cleanup and
     * the blade's deletion on death and at the round end.
     * 在 {@code SparkDLC#onInitialize} 的最后注册一次：刀刃配置、松手记账的清理，以及死亡时与回合结束时对利刃的删除。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BladeProfiles.register(PROFILE);
        ServerDisconnectCleanup.register((player, server) -> clearPlayer(player));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> QUALIFIED_RELEASES.clear());
        KillPlayer.AFTER.register((victim, killer, reason) -> removeBlades(victim));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                serverWorld.getPlayers().forEach(BarbarianKnifeService::removeBlades);
            }
        });
    }

    /**
     * Pure: whether a charge held for {@code heldTicks} when the server sees the release counts as complete. The
     * client releases the moment its own count is full, so the release may reach the server up to
     * {@code BladeRules.RELEASE_TOLERANCE_TICKS} early (as the Cross Sword and the Swordfish allow).
     * 纯函数：服务端看到松手时已按住 {@code heldTicks} 刻的蓄力是否算完成。客户端在自己的计数刚满时松手，因此松手可能提前最多
     * {@code BladeRules.RELEASE_TOLERANCE_TICKS} 刻到达服务端（十字剑与剑鱼允许同样的容差）。
     */
    public static boolean chargedAtRelease(int heldTicks) {
        return heldTicks >= Math.max(1, BarbarianRules.KNIFE_CHARGE_TICKS - BladeRules.RELEASE_TOLERANCE_TICKS);
    }

    /**
     * Records the real server-side release of {@code stack}, so a bare packet cannot skip the charge.
     * 记录服务端真实的松手，使单独的数据包无法跳过蓄力。
     */
    public static void recordServerRelease(ServerPlayerEntity holder, ItemStack stack, int heldTicks) {
        if (!chargedAtRelease(heldTicks) || heldHand(holder) == null
                || SparkTraitsApi.blocksWeaponAction(holder, stack)) {
            QUALIFIED_RELEASES.remove(holder.getUuid());
            return;
        }
        QUALIFIED_RELEASES.put(holder.getUuid(), holder.getServerWorld().getTime() + RELEASE_VALID_TICKS);
    }

    public static void clearPlayer(@Nullable ServerPlayerEntity player) {
        if (player != null) {
            QUALIFIED_RELEASES.remove(player.getUuid());
        }
    }

    /**
     * The stab packet of {@code attacker} at the entity {@code targetEntityId} (see the class comment for every gate).
     * {@code attacker} 发来的、刺向实体 {@code targetEntityId} 的刺击数据包（各项门槛见类注释）。
     */
    public static void use(ServerPlayerEntity attacker, int targetEntityId) {
        if (attacker == null) {
            return;
        }
        Long releaseExpiry = QUALIFIED_RELEASES.remove(attacker.getUuid());
        Hand hand = heldHand(attacker);
        if (hand == null || releaseExpiry == null || attacker.getServerWorld().getTime() > releaseExpiry
                || !RoundParticipants.LIVING_SURVIVOR.test(attacker)) {
            return;
        }
        ItemStack blade = attacker.getStackInHand(hand);
        if (attacker.getItemCooldownManager().isCoolingDown(blade.getItem())
                || SparkTraitsApi.blocksWeaponAction(attacker, blade)) {
            return;
        }
        // Raven Form seam: a crow in reach stands in for its owner; reach and sight were measured on the crow.
        // 化鸦接缝：距离内的乌鸦以其主人代入；距离与视线已按乌鸦量取。
        Entity entity = BlackRavenCrowHits.stabStandIn(attacker,
                attacker.getServerWorld().getEntityById(targetEntityId), REACH);
        if (SeekerDeviceHits.onBladeStab(attacker, entity, REACH)) {
            attacker.swingHand(hand, true);
            return;
        }
        if (!(entity instanceof ServerPlayerEntity target) || target == attacker) {
            return;
        }
        boolean standIn = BlackRavenCrowTargets.isSubstituted(target);
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getServerWorld());
        if (target.isSpectator() || !GameFunctions.isPlayerPlayingAndAlive(target)
                || !GameFunctions.isPlayerAliveAndSurvival(target)
                || !standIn && (attacker.squaredDistanceTo(target) > REACH * REACH || !attacker.canSee(target))
                || !SparkFactionApi.canAffectPlayer(attacker, target, SparkDlcDeathReasons.BARBARIAN_KNIFE, game)
                || SparkTraitsApi.isLastEscapeActive(target)) {
            return;
        }
        // The blade mechanic's gate, after the target checks and before anything a refused stab must not spend.
        // 刀刃机制的关口，位于目标检查之后、任何不应被一次遭拒的刺击消耗的东西之前。
        if (BladeStrike.refusesStab(attacker, target, PROFILE, standIn, hand)
                || SparkTraitsApi.shouldCancelMeleeAttack(attacker, target, blade)) {
            return;
        }
        AttackOutcome outcome = BladeStrike.stab(attacker, target, PROFILE)
                .throughStandIn(standIn)
                .onOutcome(result -> {
                    if (result != AttackOutcome.VOIDED) {
                        coolDown(attacker);
                    }
                })
                .strike(() -> GameFunctions.killPlayer(target, true, attacker, SparkDlcDeathReasons.BARBARIAN_KNIFE));
        if (outcome == AttackOutcome.VOIDED) {
            return;
        }
        GameRecordManager.recordItemUse(attacker, Registries.ITEM.getId(blade.getItem()), target, null);
        if (!BlackRavenCrowHits.playAtSubstitutedCrow(target, WatheSounds.ITEM_KNIFE_STAB, 1.0F, 1.0F)) {
            target.playSound(WatheSounds.ITEM_KNIFE_STAB, 1.0F, 1.0F);
        }
        attacker.swingHand(hand, true);
    }

    /** The blade's cooldown after an accepted blow. / 被接受的一击之后利刃的冷却。 */
    private static void coolDown(ServerPlayerEntity holder) {
        holder.getItemCooldownManager().set(SparkDlcItems.barbarianKnife(), BarbarianRules.KNIFE_COOLDOWN_TICKS);
    }

    private static @Nullable Hand heldHand(ServerPlayerEntity player) {
        if (BarbarianKnifeItem.isBlade(player.getMainHandStack())) {
            return Hand.MAIN_HAND;
        }
        return BarbarianKnifeItem.isBlade(player.getOffHandStack()) ? Hand.OFF_HAND : null;
    }

    /** Deletes every Barbarian Blade the player carries. / 删除玩家身上的所有野人利刃。 */
    static void removeBlades(ServerPlayerEntity player) {
        PlayerInventory inventory = player.getInventory();
        boolean changed = false;
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (BarbarianKnifeItem.isBlade(inventory.getStack(slot))) {
                inventory.setStack(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (BarbarianKnifeItem.isBlade(player.currentScreenHandler.getCursorStack())) {
            player.currentScreenHandler.setCursorStack(ItemStack.EMPTY);
            changed = true;
        }
        if (changed) {
            inventory.markDirty();
            player.currentScreenHandler.sendContentUpdates();
        }
    }
}
