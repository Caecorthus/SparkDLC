package dev.caecorthus.sparkdlc.role.civilian.fisher.swordfish;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponTarget;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.item.blade.BladeProfile;
import dev.caecorthus.sparkdlc.item.blade.BladeProfiles;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.fisher.FisherRules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceRaycast;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEntity;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.AllowPlayerPunching;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server validation of a Swordfish stab, consumption and friendly-fire death. / 剑鱼刺杀校验、消耗与小脑。
 *
 * <p>Body-health mode ({@code item.blade}, owner 2026-11-30): the Swordfish is a blade ({@link #PROFILE}). Holding
 * it in use for {@code FisherRules.SWORDFISH_MIN_HOLD_TICKS} raises the stance, and the holder's client then sends
 * the same {@link SwordfishStabC2SPayload} from the stance with the attack key instead of from the release; for a
 * holder who may raise a stance a stab is accepted from the stance ({@code BladeStrike.accepts}) instead of a
 * qualified release, whatever it is aimed at. Stand-ins (Seeker devices, Magician puppets, Partygoers, a Raven Form
 * crow resolved to its owner) are what they were: an accepted stab ends them and costs the fish. A stab at a player
 * the pool covers deals 7 ({@code BladeRules.SWORDFISH_STAB_DAMAGE}) on the part it strikes, through armour, and the
 * kill call runs only when that leaves the pool lethal; the plain click is 0.1. The fish is consumed only by a blow
 * that costs a kill (lethal, absorbed by a shield, or parried as always), not by a wound; a lethal blow consumes it
 * right before the kill, as before. The civilian-kills-civilian death stays keyed on a real death. With health mode
 * off every stab is what it was.</p>
 *
 * <p>部位血量模式（{@code item.blade}，所有者 2026-11-30）：剑鱼是一把刀刃（{@link #PROFILE}）。持续使用达到
 * {@code FisherRules.SWORDFISH_MIN_HOLD_TICKS} 即举起架势，随后持有者的客户端改为在架势中用攻击键发送同一个
 * {@link SwordfishStabC2SPayload}，而不是在松手时发送；对可以举起架势的持有者，一刺凭架势（{@code BladeStrike.accepts}）而非
 * 合格的松手被接受，无论瞄准的是什么。替身（搜寻者装置、魔术师皮套、派对客、被解析为其主人的化鸦乌鸦）保持原样：被接受的一刺
 * 结束它们并消耗剑鱼。刺向血量池覆盖的玩家的一刺对其击中的部位经护甲造成 7（{@code BladeRules.SWORDFISH_STAB_DAMAGE}），只有
 * 当血量池因此致死时才执行击杀调用；普通左键为 0.1。剑鱼只被付出击杀代价的一击消耗（致命、被护盾吸收，或一如既往被格挡），
 * 未致死的伤害不消耗；致命一击与以往一样在击杀之前消耗它。平民杀平民的自杀惩罚仍以真实死亡为准。血量模式关闭时每一刺都与以往
 * 相同。</p>
 */
public final class SwordfishStabService {
    private static final Map<UUID, QualifiedRelease> RELEASES = new HashMap<>();
    private static boolean registered;

    /**
     * The Swordfish as a blade; its numbers are in {@code BladeRules} (owner's damage sheet, 2026-11-30). A plain
     * click that costs a kill consumes the fish like a stab, and one that kills a civilian with a civilian's fish
     * punishes as a stab does ({@link #beginPlainClick}).
     * 作为刀刃的剑鱼；数值见 {@code BladeRules}（所有者伤害表，2026-11-30）。付出击杀代价的普通左键与刺击一样消耗剑鱼，平民用
     * 剑鱼左键打死平民时与刺击一样受罚（{@link #beginPlainClick}）。
     */
    public static final BladeProfile PROFILE = BladeProfile
            .of(stack -> stack.getItem() instanceof SwordfishItem, SparkDlcDeathReasons.SWORDFISH_STAB)
            .stabDamage(BladeRules.SWORDFISH_STAB_DAMAGE)
            .reach(FisherRules.SWORDFISH_REACH)
            .stanceTicks(BladeRules.STANCE_TICKS)
            .sharpenedAfter((holder, stack) -> FisherRules.SWORDFISH_MIN_HOLD_TICKS)
            .plainClick(SwordfishStabService::beginPlainClick)
            .build();

    private SwordfishStabService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ResetPlayer.EVENT.register(SwordfishStabService::clearPlayer);
        RoleAssigned.EVENT.register((player, role) -> RELEASES.remove(player.getUuid()));
        KillPlayer.AFTER.register((victim, killer, reason) -> clearPlayer(victim));
        GameEvents.ON_GAME_START.register(mode -> RELEASES.clear());
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> RELEASES.clear());
        ServerDisconnectCleanup.register((player, server) -> clearPlayer(player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RELEASES.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> RELEASES.values().removeIf(release ->
                !SwordfishRules.qualifiedRelease(release.heldTicks(),
                        release.world().getTime() - release.releasedAt(), true, true)));
        // The fish's blade profile (body-health mode); a list entry, no event listener, so nothing moves.
        // 剑鱼的刀刃配置（部位血量模式）；只是登记一项，不注册事件监听器，因此没有任何东西改变位置。
        BladeProfiles.register(PROFILE);
        // Its plain click: Wathe lets a player hit another in a round only with the knife or when a listener allows
        // it, so the fish's poke (0.1, owner's sheet) exists only where the body pool covers the victim; with health
        // mode off its left-click stays what it was (refused). The event answers true if any listener does, so
        // appending one moves nothing. Wathe also asks the event every tick with attacker == victim to decide whether
        // the holder gets the knife's shove (+0.5 attack knockback); the fish answers no there, so it pokes without
        // the knife's shove, on both sides alike. / 它的普通左键：对局中 Wathe 只允许持刀或经监听器允许的玩家攻击另一名
        // 玩家，因此剑鱼的戳击（0.1，所有者伤害表）只在部位血量池覆盖受害者时存在；血量模式关闭时其左键保持原样（被拒绝）。该事件
        // 只要任一监听器回答 true 即为 true，因此追加一个监听器不会移动任何东西。Wathe 还会每刻以 attacker == victim 询问该事件，
        // 以决定持有者是否获得小刀的推击（+0.5 攻击击退）；剑鱼对此回答否，因此它的戳击不带小刀的推击，两端一致。
        AllowPlayerPunching.EVENT.register((attacker, victim) ->
                attacker != victim && attacker.getMainHandStack().getItem() instanceof SwordfishItem
                        && victim instanceof ServerPlayerEntity target && BodyDamageService.applies(target));
    }

    /** Called from the server release of {@link SwordfishItem}. / 由剑鱼的服务端松手调用。 */
    public static void recordServerRelease(ServerPlayerEntity player, int heldTicks) {
        if (player == null) {
            return;
        }
        clearPlayer(player);
        ItemStack stack = player.getMainHandStack();
        if (!SwordfishRules.qualifiedServerHold(heldTicks) || !player.isUsingItem()
                || player.getActiveHand() != Hand.MAIN_HAND || player.getActiveItem() != stack
                || !canUse(player, stack)) {
            return;
        }
        RELEASES.put(player.getUuid(), new QualifiedRelease(heldTicks, player.getServerWorld().getTime(),
                player.getServerWorld(), stack));
    }

    /** Handles {@link SwordfishStabC2SPayload}; the payload is untrusted. / 处理刺杀包；包内容不可信。 */
    public static void use(ServerPlayerEntity attacker, int targetEntityId) {
        if (attacker == null) {
            return;
        }
        // Remove before validation/callbacks: even a rejected or replayed request cannot reuse this release.
        // 在校验与回调前移除：被拒绝或重放的数据包也无法复用这次蓄力。
        QualifiedRelease release = RELEASES.remove(attacker.getUuid());
        // Body-health mode: a holder who may raise a stance stabs from it, which stands for the qualified release
        // (accepted below, once the target is known), with the fish in whichever hand the blade mechanic reads
        // (weaponStack). / 部位血量模式：能举起架势的持有者从架势刺出，架势即代表合格的松手（在下方确定目标之后接受），剑鱼在刀刃
        // 机制读取的那只手中（weaponStack）。
        boolean fromStance = BladeStance.maySharpen(attacker, PROFILE);
        ItemStack stack = weaponStack(attacker);
        if (!fromStance && (release == null || !SwordfishRules.qualifiedRelease(release.heldTicks(),
                attacker.getServerWorld().getTime() - release.releasedAt(),
                attacker.getServerWorld() == release.world(), stack == release.stack()))
                || !canUse(attacker, stack)) {
            return;
        }

        Entity submitted = attacker.getServerWorld().getEntityById(targetEntityId);
        // Raven Form seam: a crow the server's own ray enters before every other candidate stands in for its owner, so
        // the stab below (costs, parry, kill, friendly-fire death) runs on the Black Raven.
        // 化鸦接缝：服务端自身射线先于其他所有候选进入的乌鸦以其主人代入，因此下方的刺击（消耗、格挡、击杀、误伤致死）作用于黑羽鸦。
        ServerPlayerEntity crowOwner = resolveAimedCrow(attacker, submitted);
        Entity entity = crowOwner != null ? crowOwner : resolveAimedTarget(attacker, submitted);
        // A stance stab is taken here, once a target is known and before anything is spent.
        // 架势刺击在确定目标之后、消耗任何东西之前于此占用。
        if (fromStance && (entity == null || !BladeStrike.accepts(attacker, PROFILE))) {
            return;
        }
        if (entity instanceof SeekerDeviceEntity device) {
            if (SeekerDeviceHits.onSwordfishStab(attacker, device)) {
                consume(attacker, stack);
                playStab(attacker, stack, device);
            }
            return;
        }
        // Magician seam: a puppet takes an accepted stab like its copied player (consumed, stab played, no
        // friendly-fire death). / 魔术师接缝：皮套与其复制的玩家一样承受被接纳的刺击（消耗、播放刺击，无误伤致死）。
        if (entity instanceof MagicianPlaybackEntity puppet) {
            if (MagicianPuppetHits.onSwordfishStab(attacker, puppet)) {
                consume(attacker, stack);
                playStab(attacker, stack, puppet);
            }
            return;
        }
        // Partygoer seam (owner rule 2026-10-21): it dies to an accepted stab, which then costs the
        // Swordfish and plays the stab like a player hit; never friendly fire (a Partygoer is never an innocent).
        // 派对客接缝（所有者规则 2026-10-21）：被接纳的刺击打死它，随后与刺中玩家一样消耗剑鱼并播放刺击；
        // 永不触发小脑（派对客永远不是好人）。
        if (PartygoerWeaponTarget.isPartygoer(entity)) {
            if (PartygoerWeaponTarget.killByWeapon(attacker, entity, SparkDlcDeathReasons.SWORDFISH_STAB)) {
                consume(attacker, stack);
                playStab(attacker, stack, entity);
            }
            return;
        }
        if (!(entity instanceof ServerPlayerEntity target)) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getWorld());
        if (!SparkFactionApi.canAffectPlayer(attacker, target, SparkDlcDeathReasons.SWORDFISH_STAB, game)
                || SparkTraitsApi.isLastEscapeActive(target)) {
            return;
        }

        Identifier attackerFaction = SparkFactionApi.resolveEffectiveFaction(attacker, game);
        Identifier victimFaction = SparkFactionApi.resolveEffectiveFaction(target, game);
        boolean deadBefore = game.isPlayerDead(target.getUuid());
        // This trait check parries non-knife melee too. Query before costs while the exact stack is still nonempty;
        // Q4 consumes an accepted hit even when parried, shielded, revived, or met by Tofana retaliation.
        // 此词条检查也格挡非刀近战；在原栈尚非空、扣费前查询。Q4：有效命中被格挡、护盾、复活或托法娜反击也消耗。
        boolean parried = SparkTraitsApi.shouldCancelMeleeAttack(attacker, target, stack);
        // Body-health mode: where the pool covers the target (not a crow stand-in) the fish is consumed only by a
        // blow that costs a kill (owner, 2026-11-30); a parry still costs it, as Q4 says.
        // 部位血量模式：血量池覆盖目标（且不是乌鸦替身）时，剑鱼只被付出击杀代价的一击消耗（所有者，2026-11-30）；格挡仍按 Q4
        // 消耗它。
        boolean pooled = BladeStrike.poolApplies(target, crowOwner != null);
        if (!pooled || parried) {
            consume(attacker, stack);
        }
        playStab(attacker, stack, target);
        if (parried) {
            return;
        }
        // The kill call is unchanged; on the pool it runs only for a blow that leaves the pool lethal, and the fish
        // is consumed right before it there, as it always was before the kill.
        // 击杀调用保持不变；在血量池上只有使血量池致死的一击才执行它，剑鱼在它之前被消耗，与以往在击杀之前消耗一致。
        BladeStrike.Result blow = BladeStrike.strike(attacker, target, PROFILE, crowOwner != null, () -> {
            if (pooled) {
                consume(attacker, stack);
            }
            GameFunctions.killPlayer(target, true, attacker, SparkDlcDeathReasons.SWORDFISH_STAB);
        });
        if (blow == BladeStrike.Result.ABSORBED) {
            // A shield took the blow whole: it costs the fish like a kill. / 护盾整个吸收了这一击：与击杀一样消耗剑鱼。
            consume(attacker, stack);
        } else if (blow == BladeStrike.Result.WOUNDED) {
            // Owner 2026-12-02: a victim who bleeds out of this stab costs what the kill would have cost, at that
            // death: one fish the attacker still carries, and the friendly-fire rule with the factions read before
            // the stab. / 所有者 2026-12-02：受害者因这一刺流血而死时，在那次死亡时付出这次击杀本应付出的代价：攻击者仍携带的
            // 一条剑鱼，以及使用这一刺之前读取的阵营的误伤规则。
            BladeStrike.whenKillIsPaid(blow, attacker, target, () -> {
                consumeCarried(attacker, stack);
                if (SwordfishRules.shouldPunish(attackerFaction, victimFaction, deadBefore,
                        game.isPlayerDead(target.getUuid()), SparkTraitsApi.isLastStandDeathIntercepted(target),
                        SparkTraitsApi.isNonFinalKillPending(target, attacker))
                        && GameFunctions.isPlayerPlayingAndAlive(attacker)
                        && GameFunctions.isPlayerAliveAndSurvival(attacker)) {
                    GameFunctions.killPlayer(attacker, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
                }
            });
        }
        if (SwordfishRules.shouldPunish(attackerFaction, victimFaction, deadBefore,
                game.isPlayerDead(target.getUuid()), SparkTraitsApi.isLastStandDeathIntercepted(target),
                SparkTraitsApi.isNonFinalKillPending(target, attacker))
                && GameFunctions.isPlayerPlayingAndAlive(attacker)
                && GameFunctions.isPlayerAliveAndSurvival(attacker)) {
            GameFunctions.killPlayer(attacker, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
        }
    }

    /**
     * The Swordfish's part of a plain click on the pool ({@code BladeProfile.PlainClick}): the facts the
     * friendly-fire rule needs are read here, before the hit; one that costs a kill consumes the fish, and one that
     * really killed a civilian with a civilian's fish punishes as a stab does ({@link SwordfishRules#shouldPunish}).
     * 剑鱼在血量池上普通左键中的部分（{@code BladeProfile.PlainClick}）：误伤规则所需的事实在此处、命中之前读取；付出击杀代价的
     * 左键消耗剑鱼，真正以平民之手用剑鱼打死平民的左键与刺击一样受罚（{@link SwordfishRules#shouldPunish}）。
     */
    private static BladeProfile.PlainClick.Landed beginPlainClick(ServerPlayerEntity attacker,
                                                                  ServerPlayerEntity target) {
        GameWorldComponent game = GameWorldComponent.KEY.get(attacker.getWorld());
        ItemStack stack = attacker.getMainHandStack();
        Identifier attackerFaction = SparkFactionApi.resolveEffectiveFaction(attacker, game);
        Identifier victimFaction = SparkFactionApi.resolveEffectiveFaction(target, game);
        boolean deadBefore = game.isPlayerDead(target.getUuid());
        long clickedAt = attacker.getWorld().getTime();
        return costsAKill -> {
            if (!costsAKill) {
                return;
            }
            // Also what a bleed-out of this click pays, much later (owner 2026-12-02): the fish is then looked for
            // where it is carried. / 这也是因这一下左键流血而死时（在很久之后）所付的代价（所有者 2026-12-02）：届时到剑鱼被
            // 携带之处去找它。
            if (attacker.getWorld().getTime() == clickedAt) {
                consume(attacker, stack);
            } else {
                consumeCarried(attacker, stack);
            }
            if (SwordfishRules.shouldPunish(attackerFaction, victimFaction, deadBefore,
                    game.isPlayerDead(target.getUuid()), SparkTraitsApi.isLastStandDeathIntercepted(target),
                    SparkTraitsApi.isNonFinalKillPending(target, attacker))
                    && GameFunctions.isPlayerPlayingAndAlive(attacker)
                    && GameFunctions.isPlayerAliveAndSurvival(attacker)) {
                GameFunctions.killPlayer(attacker, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
            }
        };
    }

    static boolean canUse(ServerPlayerEntity player, ItemStack stack) {
        // A transferable weapon, not a role skill: silence/fear do not block ordinary knife use either.
        // 可转交的武器而非职业技能：沉默/恐惧同样不封锁普通刀的使用。
        return isParticipant(player) && stack != null && !stack.isEmpty()
                && stack == weaponStack(player) && stack.isOf(SparkDlcItems.swordfish())
                && !player.getItemCooldownManager().isCoolingDown(stack.getItem())
                && !ControlExpertStun.isStunned(player)
                && !SeekerRemoteSessionService.isLocked(player)
                && !SparkTraitsApi.blocksWeaponAction(player, stack);
    }

    /**
     * The stack the fish is used from: the main hand, as always; in body-health mode, where the holder may raise a
     * stance, the hand the blade mechanic reads instead (owner 2026-12-01: the off hand when only it holds a blade).
     * 剑鱼所用的物品堆：一如既往为主手；部位血量模式下持有者能举起架势时，改为刀刃机制读取的那只手（所有者 2026-12-01：只有副手
     * 持刀时即副手）。
     */
    static ItemStack weaponStack(PlayerEntity player) {
        return BladeStance.maySharpen(player, PROFILE) ? BladeStance.bladeStack(player) : player.getMainHandStack();
    }

    // The Fisher's living participant, then status exactly ACTIVE, then not an active Wraith.
    // 钓鱼佬的存活参与者，随后状态恰为 ACTIVE，再随后非激活冤魂。
    private static boolean isParticipant(ServerPlayerEntity player) {
        return RoundParticipants.SWORDFISH_TARGET.test(player);
    }

    private static boolean validPlayerGeometry(ServerPlayerEntity attacker, ServerPlayerEntity target) {
        return SwordfishRules.acceptsPlayerHit(isParticipant(target), attacker.getUuid().equals(target.getUuid()),
                attacker.squaredDistanceTo(target), attacker.canSee(target));
    }

    private static @Nullable Entity resolveAimedTarget(ServerPlayerEntity attacker, @Nullable Entity submitted) {
        if (!isAimCandidate(attacker, submitted)) {
            return null;
        }
        Vec3d start = attacker.getEyePos();
        Vec3d end = aimEnd(attacker, start);
        if (aimEntrySquared(start, end, submitted) < 0.0) {
            return null;
        }

        // Compare all eligible players and foreign devices on THIS ray, never on a ray toward the submitted id.
        // 在这一条射线上比较所有合格玩家与他人设备；绝不向数据包所报目标另发一条射线。
        List<Entity> candidates = rayCandidates(attacker, start, end);
        Entity nearest = SwordfishRules.nearestOnRay(candidates, candidate -> aimEntrySquared(start, end, candidate));
        // A nearer device intercepts; a different nearer player rejects the request instead of changing the victim.
        // 更近设备拦截；若另一个玩家更近则拒绝请求，不擅自更换受害者。
        if (nearest == submitted || nearest instanceof SeekerDeviceEntity) {
            return nearest;
        }
        // The client picks a Partygoer with a thinner aim box than this one; a near tie (its carried prey overlaps it)
        // keeps the Partygoer instead of wasting the released charge. / 客户端选派对客的瞄准盒比这里更薄；近乎等距时（其扛着的
        // 猎物与它重叠）保留派对客，而不是白白浪费已松开的蓄力。
        if (nearest != null && PartygoerWeaponTarget.isPartygoer(submitted)
                && SwordfishRules.withinPartygoerTie(
                aimEntrySquared(start, end, submitted),
                aimEntrySquared(start, end, nearest))) {
            return submitted;
        }
        return null;
    }

    /**
     * A crow submitted as the target: accepted when the server's own ray enters its lag-compensated volumes (grown by
     * {@link SwordfishRules#AIM_TOLERANCE}) strictly before every other candidate on that ray; returns the substituted
     * owner, else null (a refused crow stab does nothing, like a refused player stab).
     * 提交的目标为乌鸦时：服务端自身射线严格早于该射线上其他所有候选进入其延迟补偿体积（按 {@link SwordfishRules#AIM_TOLERANCE}
     * 扩大）则接受，返回被替身的主人；否则为 null（被拒的乌鸦刺击与被拒的玩家刺击一样毫无作用）。
     */
    private static @Nullable ServerPlayerEntity resolveAimedCrow(ServerPlayerEntity attacker,
                                                                 @Nullable Entity submitted) {
        if (!(submitted instanceof BlackRavenCrowEntity)) {
            return null;
        }
        Vec3d start = attacker.getEyePos();
        Vec3d end = aimEnd(attacker, start);
        double beat = Double.POSITIVE_INFINITY;
        for (Entity candidate : rayCandidates(attacker, start, end)) {
            double entry = aimEntrySquared(start, end, candidate);
            if (entry >= 0.0 && entry < beat) {
                beat = entry;
            }
        }
        return BlackRavenCrowHits.onSwordfishStab(attacker, submitted, start, end, SwordfishRules.AIM_TOLERANCE, beat);
    }

    /** The stab ray's end: the Swordfish reach along the look, cut at the first block. / 刺击射线终点。 */
    private static Vec3d aimEnd(ServerPlayerEntity attacker, Vec3d start) {
        Vec3d end = start.add(attacker.getRotationVec(1.0F).multiply(FisherRules.SWORDFISH_REACH));
        HitResult block = attacker.getWorld().raycast(new RaycastContext(start, end,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, attacker));
        return block.getType() != HitResult.Type.MISS ? block.getPos() : end;
    }

    /**
     * Eligible players, foreign devices, puppets and Partygoers around the stab ray. With health mode on a lying body
     * reaches further past its vanilla box than the search padding, so a player is kept when its whole drawn body
     * ({@link PlayerHitVolumes#envelope}) meets the search box, as the client's knife pick keeps it
     * ({@code health.hitbox.BodyPartRayPicks}); otherwise the submitted player could be missing here.
     * 刺击射线附近的合格玩家、他人设备、皮套与派对客。健康模式开启时，躺倒的身体伸出其原版碰撞箱的距离超过搜索外扩量，因此只要
     * 玩家整个绘制身体（{@link PlayerHitVolumes#envelope}）与搜索箱相交就保留该玩家，与客户端刀选取的保留方式一致
     * （{@code health.hitbox.BodyPartRayPicks}）；否则数据包所报的玩家可能不在这里。
     */
    private static List<Entity> rayCandidates(ServerPlayerEntity attacker, Vec3d start, Vec3d end) {
        Box search = new Box(start, end).expand(1.0);
        var candidates = new ArrayList<Entity>();
        ServerWorld world = attacker.getServerWorld();
        candidates.addAll(PlayerHitVolumes.usesBodyParts(world)
                ? world.getPlayers(target -> PlayerHitVolumes.envelope(target).intersects(search)
                        && isAimCandidate(attacker, target))
                : world.getEntitiesByClass(ServerPlayerEntity.class, search,
                        target -> isAimCandidate(attacker, target)));
        candidates.addAll(attacker.getServerWorld().getEntitiesByClass(SeekerDeviceEntity.class, search,
                device -> isAimCandidate(attacker, device)));
        // Magician puppets compete as players do (a nearer puppet rejects a stab submitted on a player behind it).
        // 魔术师皮套与玩家同等竞争（更近的皮套会使提交给其后方玩家的刺击被拒绝）。
        candidates.addAll(attacker.getServerWorld().getEntitiesByClass(MagicianPlaybackEntity.class, search,
                puppet -> isAimCandidate(attacker, puppet)));
        // Partygoers compete as players do too (listed last, so an exact tie keeps the earlier candidate).
        // 派对客同样与玩家同等竞争（列在最后，完全等距时保留先列出的候选）。
        candidates.addAll(attacker.getServerWorld().getOtherEntities(attacker, search,
                partygoer -> PartygoerWeaponTarget.isPartygoer(partygoer)
                        && isAimCandidate(attacker, partygoer)));
        return candidates;
    }

    private static boolean isAimCandidate(ServerPlayerEntity attacker, @Nullable Entity entity) {
        if (entity == null || entity.getWorld() != attacker.getWorld()) {
            return false;
        }
        if (entity instanceof ServerPlayerEntity target) {
            return validPlayerGeometry(attacker, target);
        }
        if (entity instanceof MagicianPlaybackEntity) {
            return MagicianPuppetHits.isHittablePuppet(attacker, entity);
        }
        if (PartygoerWeaponTarget.isPartygoer(entity)) {
            return SwordfishRules.acceptsPartygoerHit(PartygoerWeaponTarget.isKillable(entity),
                    attacker.squaredDistanceTo(entity), attacker.canSee(entity));
        }
        return entity instanceof SeekerDeviceEntity device && device.isAlive() && !device.isRemoved()
                && !SeekerDeviceRaycast.isOwnDevice(attacker, device);
    }

    private static Box aimBox(Entity entity) {
        double margin = entity instanceof SeekerDeviceEntity device ? Math.max(0.0, device.targetingMargin()) : 0.0;
        return entity.getBoundingBox().expand(margin + SwordfishRules.AIM_TOLERANCE);
    }

    /**
     * Squared distance from {@code start} to where the stab ray enters {@code entity}'s aim volume: 0 when it starts
     * inside, -1 on a miss ({@link SwordfishRules#entryDistanceSquared} on {@link #aimBox}). A player's aim volume is
     * its hit volumes grown by {@link SwordfishRules#AIM_TOLERANCE}: the vanilla box, or with health mode on its
     * body-part boxes ({@link PlayerHitVolumes}, owner 2026-12-03), the volumes the client's knife pick found it by.
     * 从 {@code start} 到刺击射线进入 {@code entity} 瞄准体积处的平方距离：起点在内部时为 0，未命中为 -1（对 {@link #aimBox}
     * 调用 {@link SwordfishRules#entryDistanceSquared}）。玩家的瞄准体积为其命中体积按 {@link SwordfishRules#AIM_TOLERANCE}
     * 扩大：原版碰撞箱；健康模式开启时为其身体部位箱体（{@link PlayerHitVolumes}，所有者 2026-12-03），即客户端刀选取找到它所用
     * 的体积。
     */
    private static double aimEntrySquared(Vec3d start, Vec3d end, Entity entity) {
        if (!(entity instanceof PlayerEntity player)) {
            return SwordfishRules.entryDistanceSquared(start, end, aimBox(entity));
        }
        return PlayerHitVolumes.entrySquared(player, start, end, SwordfishRules.AIM_TOLERANCE);
    }

    private static void consume(ServerPlayerEntity attacker, ItemStack stack) {
        // Capture/consume before nested kill hooks can move or clear the attacker's inventory.
        // 在嵌套击杀钩子移动或清空攻击者背包前，消耗已捕获的原栈。
        stack.decrement(1);
        attacker.getInventory().markDirty();
        attacker.currentScreenHandler.sendContentUpdates();
    }

    /**
     * Consumes one Swordfish the attacker carries, for a cost that may be paid long after the blow: {@code stack},
     * the fish the blow was made with, while it is still a fish in one of the attacker's hands; else the first fish
     * in the attacker's inventory; nothing when none is carried any more (a fish that is gone costs nothing more).
     * 消耗攻击者携带的一条剑鱼，用于可能在出手很久之后才支付的代价：{@code stack}（出手所用的那条鱼）仍是攻击者某只手中的剑鱼时
     * 消耗它；否则消耗攻击者物品栏中的第一条剑鱼；已不再携带任何剑鱼时什么都不做（鱼已不在时不再付出任何代价）。
     */
    private static void consumeCarried(ServerPlayerEntity attacker, ItemStack stack) {
        if (stack.isOf(SparkDlcItems.swordfish())
                && (attacker.getMainHandStack() == stack || attacker.getOffHandStack() == stack)) {
            consume(attacker, stack);
            return;
        }
        for (int slot = 0; slot < attacker.getInventory().size(); slot++) {
            ItemStack carried = attacker.getInventory().getStack(slot);
            if (carried.isOf(SparkDlcItems.swordfish())) {
                consume(attacker, carried);
                return;
            }
        }
    }

    private static void playStab(ServerPlayerEntity attacker, ItemStack fish, Entity target) {
        // A crow stand-in hears the stab where the crow was hit. / 乌鸦代入时在乌鸦被命中处播放刺击声。
        if (!BlackRavenCrowHits.playAtSubstitutedCrow(target, WatheSounds.ITEM_KNIFE_STAB, 1.0F, 1.0F)) {
            target.playSound(WatheSounds.ITEM_KNIFE_STAB, 1.0F, 1.0F);
        }
        // The hand the fish was used from (the off hand for an off-hand stance); a consumed fish leaves an empty stack,
        // so that hand is read by identity. / 剑鱼所用的那只手（副手架势即副手）；被消耗的剑鱼留下空物品堆，因此按引用判定那只手。
        attacker.swingHand(attacker.getOffHandStack() == fish ? Hand.OFF_HAND : Hand.MAIN_HAND, true);
    }

    public static void clearPlayer(ServerPlayerEntity player) {
        if (player != null) {
            RELEASES.remove(player.getUuid());
        }
    }

    private record QualifiedRelease(int heldTicks, long releasedAt, ServerWorld world, ItemStack stack) {
    }
}
