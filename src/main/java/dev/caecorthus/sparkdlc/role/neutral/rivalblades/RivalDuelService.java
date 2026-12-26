/*
 * Derived from StarRailExpress RivalBladesRole (initializeMatchPairs, serverTick, onPlayerDeath, cleanupAfterGame) at
 * commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.entity.M67GrenadeEntity;
import dev.caecorthus.sparkdlc.event.ServerRoundStart;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPoolCoverage;
import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeAreas;
import dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeEntity;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.replay.api.SparkReplayApi;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.MomentTitle;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.GrenadeEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deals the duel and keeps its round state. Wathe draws the role as a group of two in one neutral slot
 * ({@link RivalBladesRules#SPAWN_GROUP_SIZE}); at the round start, on final roles, this service pairs the living Rival
 * Blades in world order (0 with 1, 2 with 3 …; even index 红刃 side 0, odd 蓝刃 side 1), gives each the starting
 * shields (the round's starting player count), an awakened longblade, the cloak and the glow, the larger body pool,
 * and fills the synced {@link RivalDuelWorldComponent}. An odd one out (a forced role, an admin) takes one plain
 * Civilian seat as its rival (never a killer, police, special civilian or other neutral); a lone one with no such seat
 * wins at once. A Rival Blades made mid-round (an admin's role change) is paired with the next one, or wins alone after
 * {@link RivalBladesRules#SOLO_GRACE_TICKS} (StarRailExpress's 5 s grace).
 *
 * <p>While a duel runs: the pool covers both duellists (×5, no conditions), nobody else can affect them nor they
 * anyone else ({@code PlayerAffectPolicy}), their deaths answer to {@link RivalDuelShields}, their clocks run in
 * {@link RivalDuelClock}. The duel ends when one dies, leaves or loses the role: the other wins
 * ({@link RivalDuelVictory}). The round start and end and Wathe's reset clear every state.</p>
 *
 * 发放决斗并保管其对局状态。Wathe 以一个中立名额两人一组抽取该职业（{@link RivalBladesRules#SPAWN_GROUP_SIZE}）；开局时按最终身份，
 * 本服务按世界顺序为存活的对立双刃配对（0 与 1、2 与 3……；偶数下标为红刃 0 号方，奇数为蓝刃 1 号方），给每人开局护盾（本局开局
 * 人数）、一把觉醒长刀、披风、发光与更大的部位血量池，并填写同步的 {@link RivalDuelWorldComponent}。落单者（强制身份、管理员）
 * 占用一个普通平民座位作为宿敌（绝不占杀手、警察、特殊平民或其他中立）；找不到这样的座位时落单者直接胜出。局中才成为对立双刃的
 * 玩家（管理员改身份）与下一名配对，或在 {@link RivalBladesRules#SOLO_GRACE_TICKS} 后独自胜出（StarRailExpress 的 5 秒宽限）。
 *
 * <p>决斗进行中：血量池覆盖两名决斗者（×5，无伤病状态），其他人无法影响他们、他们也无法影响其他人（{@code PlayerAffectPolicy}），
 * 他们的死亡交给 {@link RivalDuelShields}，他们的时钟在 {@link RivalDuelClock} 中运行。一方死亡、离开或失去职业时决斗结束，
 * 另一方胜出（{@link RivalDuelVictory}）。开局、结束与 Wathe 的重置会清空所有状态。</p>
 */
public final class RivalDuelService {
    /**
     * The role's own ON_FINISH_INITIALIZE phase, after the default one: roles are final there, the round still STARTING.
     * 该职业自有的 ON_FINISH_INITIALIZE 阶段，排在默认阶段之后：此时身份已是最终身份，对局仍处于 STARTING。
     */
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("rival_blades_finish_initialize");
    /** The pool-coverage rule and the condition exemption of a running duel. / 进行中决斗的血量池覆盖规则与伤病豁免。 */
    static final Identifier DUEL_POOL_ID = SparkDLC.id("rival_blades_duel");
    static final String ENTRY_KEY = "message.sparkdlc.rival_blades.entry";
    static final String ENTRY_TITLE_KEY = "message.sparkdlc.rival_blades.entry_title";
    static final String NO_RIVAL_KEY = "message.sparkdlc.rival_blades.no_rival";
    static final String PARTNER_SEAT_KEY = "message.sparkdlc.rival_blades.partner_seat";

    /** Rival Blades made mid-round, waiting for a rival: player → world time first seen. / 局中产生、等待宿敌的对立双刃。 */
    private static final Map<UUID, Long> ORPHANS = new ConcurrentHashMap<>();
    private static boolean registered;

    private RivalDuelService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        RivalBladesFactions.register();
        RivalDuelShields.register();
        // Both sides read these from the synced table, so a client answers as the server does (common initialisation).
        // 两端都从同步的表读取，因此客户端与服务端回答一致（通用初始化）。
        BodyPoolCoverage.register(DUEL_POOL_ID, RivalDuelWorldComponent::isDueling);
        BodyConditions.registerExemption(DUEL_POOL_ID, RivalDuelWorldComponent::isDueling);
        SparkFactionApi.registerPlayerAffectPolicy((actor, target, action, game) -> canAffect(actor, target));
        ServerEntityEvents.ENTITY_LOAD.register(RivalDuelService::onGrenadeThrown);
        BodyDamageService.registerWoundListener((hit, lost) -> {
            if (hit.killer() != null && RivalDuelWorldComponent.isDuelPair(hit.killer(), hit.victim())) {
                markCombat(hit.killer(), hit.victim());
            }
        });
        KillPlayer.AFTER.register(RivalDuelService::afterKill);
        // The drain is the role's own forced death: no trait saves it. Read at kill time, so server start is early
        // enough. / 脱战惩罚是该职业自身的强制死亡：任何词条都不救。击杀时实时读取，服务端启动时登记即足够早。
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(SparkDlcDeathReasons.RIVAL_OUT_OF_COMBAT));
        // Before Wathe's ESCAPED kill: a leaver's duel ends here, so its rival wins and the saver lets that kill pass.
        // 先于 Wathe 的 ESCAPED 击杀：离开者的决斗在此结束，其宿敌胜出，拯救也放行那次击杀。
        ServerDisconnectCleanup.register((player, server) -> {
            if (player.getWorld() instanceof ServerWorld world) {
                Duellist row = RivalDuelWorldComponent.KEY.get(world).get(player.getUuid());
                if (row != null && row.dueling()) {
                    endDuelOf(world, player, row);
                }
            }
            ORPHANS.remove(player.getUuid());
        });
        ServerRoundStart.registerAfterDefault(FINISH_INITIALIZE_PHASE, RivalDuelService::pairRound);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                clearRound(serverWorld);
            }
        });
        // A Rival Blades made mid-round waits for a rival (spec §8.1). / 局中成为对立双刃的玩家等待宿敌（规格 §8.1）。
        RoleAssigned.EVENT.register((player, role) -> {
            if (role == SparkDlcRoles.rivalBlades() && player instanceof ServerPlayerEntity serverPlayer
                    && GameWorldComponent.KEY.get(serverPlayer.getWorld()).getGameStatus()
                    == GameWorldComponent.GameStatus.ACTIVE
                    && RivalDuelWorldComponent.entry(serverPlayer) == null) {
                if (hasBodyTrait(serverPlayer)) {
                    revalidateTraits(serverPlayer);
                }
                ORPHANS.putIfAbsent(serverPlayer.getUuid(), serverPlayer.getWorld().getTime());
            }
        });
        ResetPlayer.EVENT.register(player -> {
            RivalBladesPlayerComponent.KEY.get(player).clear();
            if (player instanceof ServerPlayerEntity serverPlayer) {
                RivalDuelClock.clearAttackSpeed(serverPlayer);
            }
            ORPHANS.remove(player.getUuid());
        });
    }

    // Wathe and area grenades spawn with their owner; a drone's M67 conceals its thrower.
    // Wathe 手雷和区域手雷生成时已设置主人，无人机投下的 M67 则隐藏投掷者。
    private static void onGrenadeThrown(Entity entity, ServerWorld world) {
        if (entity instanceof M67GrenadeEntity m67) {
            RivalDuelWorldComponent.KEY.get(world).recordGrenade(entity.getUuid(), m67.getThrowerUuid());
        } else if ((entity instanceof GrenadeEntity || entity instanceof AreaGrenadeEntity)
                && ((ProjectileEntity) entity).getOwner() instanceof ServerPlayerEntity owner) {
            RivalDuelWorldComponent.KEY.get(world).recordGrenade(entity.getUuid(), owner.getUuid());
        }
    }

    /**
     * Both sides: a running duel is sealed off: a duellist affects and is affected by its rival only (every action).
     * Anyone else, a pending or decided winner among them, is untouched by this policy.
     * 两端通用：进行中的决斗与外界隔绝：决斗者只能影响宿敌、也只受宿敌影响（所有动作）。其他任何人（包括待选择或已选择的胜者）
     * 不受此策略影响。
     */
    static boolean canAffect(PlayerEntity actor, PlayerEntity target) {
        if (actor == target) {
            return true;
        }
        boolean actorDueling = RivalDuelWorldComponent.isDueling(actor);
        boolean targetDueling = RivalDuelWorldComponent.isDueling(target);
        if (!actorDueling && !targetDueling) {
            return true;
        }
        return RivalDuelWorldComponent.isDuelPair(actor, target);
    }

    /**
     * Server: the two duellists exchanged a blow (a hit, a parry, a clash, a wound): both clocks count the exchange,
     * which unlocks the item grants and holds off the out-of-combat drain. For the combat stream too.
     * 服务端：两名决斗者交手了一次（命中、格挡、拼刀、伤口）：双方时钟都计入此次交手，用于解锁道具发放并推迟脱战惩罚。战斗部分
     * 也调用它。
     */
    public static void markCombat(ServerPlayerEntity first, ServerPlayerEntity second) {
        long now = first.getWorld().getTime();
        RivalBladesPlayerComponent.KEY.get(first).markCombat(now);
        RivalBladesPlayerComponent.KEY.get(second).markCombat(now);
    }

    /**
     * Server: pairs the round's living Rival Blades and arms them (see the class comment). Idempotent per round: it
     * starts from an empty table. Public because it is the round-start entry, not a test hook.
     * 服务端：为本局存活的对立双刃配对并发放装备（见类注释）。每局幂等：从空表开始。公开是因为它是开局入口，不是测试钩子。
     */
    public static void pairRound(ServerWorld world, GameWorldComponent game) {
        RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
        duel.clear();
        ORPHANS.clear();
        Role role = SparkDlcRoles.rivalBlades();
        List<ServerPlayerEntity> duellists = new ArrayList<>();
        List<ServerPlayerEntity> plainCivilians = new ArrayList<>();
        for (ServerPlayerEntity player : List.copyOf(world.getPlayers())) {
            // The round is still STARTING here, so the running-state helper would reject every player.
            // 此时对局仍处于 STARTING，运行态判定会拒绝所有玩家。
            if (!game.hasAnyRole(player) || game.isPlayerDead(player.getUuid())) {
                continue;
            }
            Role current = game.getRole(player);
            if (current == role) {
                duellists.add(player);
            } else if (takesPartnerSeat(current) && !hasBodyTrait(player)) {
                // Traits are already committed, but role-change revalidation cannot remove Pig or Childish while STARTING.
                // 此时词条已提交，但 STARTING 期间换身份复核无法去掉猪或幼稚。
                plainCivilians.add(player);
            }
        }
        if (duellists.isEmpty()) {
            return;
        }
        if (duellists.size() % 2 != 0 && !plainCivilians.isEmpty()) {
            ServerPlayerEntity seat = plainCivilians.get(world.getRandom().nextInt(plainCivilians.size()));
            if (convertPartnerSeat(seat, game, role)) {
                duellists.add(seat);
            }
        }
        int startingShields = RivalBladesRules.startingShields(game.getAllPlayers().size());
        for (int i = 0; i + 1 < duellists.size(); i += 2) {
            armPair(world, duel, duellists.get(i), duellists.get(i + 1), startingShields);
        }
        if (duellists.size() % 2 != 0) {
            // Settled on the first ACTIVE tick, not now: the faction pick is refused while the round is STARTING.
            // 在第一个 ACTIVE 刻结算而非此刻：对局处于 STARTING 时阵营选择会被拒绝。
            ORPHANS.put(duellists.getLast().getUuid(), world.getTime() - RivalBladesRules.SOLO_GRACE_TICKS);
        }
        duel.sync();
        for (int i = 0; i + 1 < duellists.size(); i += 2) {
            presentPair(duellists.get(i), duellists.get(i + 1));
        }
        // Announced to everyone, without names, as a title and a chat line (StarRailExpress's broadcast).
        // 以标题与聊天消息向所有人播报，不点名（StarRailExpress 的广播）。
        Text title = Text.translatable(ENTRY_TITLE_KEY).withColor(RivalBladesRules.COLOR);
        Text entry = Text.translatable(ENTRY_KEY).formatted(Formatting.YELLOW);
        for (ServerPlayerEntity player : world.getPlayers()) {
            MomentTitle.show(player, title, entry);
            player.sendMessage(entry, false);
        }
    }

    /**
     * Only a plain Civilian seat may become the odd one's rival: never a killer, police, special civilian or neutral.
     * 只有普通平民座位可以成为落单者的宿敌：绝不是杀手、警察、特殊平民或中立。
     */
    static boolean takesPartnerSeat(@Nullable Role role) {
        return role == WatheRoles.CIVILIAN;
    }

    /**
     * Writes the role on the seat under the replay cause, then the steps of a role change (Schrödinger's Cat template):
     * {@code RoleAssigned}, the shop rebuilt, ineligible traits swapped, and a line to the player.
     * 在回放原因下把职业写到该座位，然后执行身份变更的各步（薛定谔之猫的写法）：{@code RoleAssigned}、重建商店、替换不合资格的
     * 词条，并告知该玩家。
     */
    private static boolean convertPartnerSeat(ServerPlayerEntity seat, GameWorldComponent game, Role role) {
        SparkReplayApi.withRoleChangeCause(RivalBladesRules.PARTNER_SEAT_CAUSE, (UUID) null,
                () -> game.addRole(seat, role));
        if (game.getRole(seat) != role) {
            SparkDLC.LOGGER.warn("Rival Blades could not take the partner seat of {}", seat.getUuid());
            return false;
        }
        try {
            RoleAssigned.EVENT.invoker().assignRole(seat, role);
        } catch (RuntimeException exception) {
            // The role is committed: log the listener failure, never undo. / 身份已提交：记录监听器故障，绝不撤销。
            SparkDLC.LOGGER.error("Rival Blades partner seat committed but a role-assignment listener failed for {}",
                    seat.getUuid(), exception);
        }
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(seat);
        shop.initializeShop(ShopUtils.getShopEntriesForPlayer(seat));
        shop.sync();
        game.sync();
        revalidateTraits(seat);
        seat.sendMessage(Text.translatable(PARTNER_SEAT_KEY).formatted(Formatting.RED), false);
        return true;
    }

    private static boolean hasBodyTrait(ServerPlayerEntity player) {
        return !Collections.disjoint(SparkTraitsApi.getActiveTraitIds(player), RivalBladesFeatureService.BODY_TRAITS);
    }

    private static void revalidateTraits(ServerPlayerEntity player) {
        SparkTraitsApi.replaceTraitsIneligibleForCurrentRole(player, (lost, gained) -> {
        });
    }

    /**
     * Arms two players as each other's rival; even side first. The caller syncs the table, then calls
     * {@link #presentPair}. / 让两人互为宿敌，偶数方在前。由调用方同步表格，再调用 {@link #presentPair}。
     */
    private static void armPair(ServerWorld world, RivalDuelWorldComponent duel, ServerPlayerEntity first,
                                ServerPlayerEntity second, int shields) {
        arm(world, duel, first, second, RivalBladesRules.SIDE_CRIMSON, shields);
        arm(world, duel, second, first, RivalBladesRules.SIDE_AZURE, shields);
    }

    /**
     * After the rows are synced: map-wide tracking and the opening cue (spec §1.5: camera and the 战斗开始 overlay on the
     * client; no movement lock). / 行同步之后：全图追踪与开场提示（规格 §1.5：客户端的镜头与“战斗开始”画面；不锁定移动）。
     */
    private static void presentPair(ServerPlayerEntity first, ServerPlayerEntity second) {
        RivalBladesPresentation.refreshTracking(first);
        RivalBladesPresentation.refreshTracking(second);
        RivalBladesPresentation.introCue(first, second);
        RivalBladesPresentation.introCue(second, first);
    }

    private static void arm(ServerWorld world, RivalDuelWorldComponent duel, ServerPlayerEntity player,
                            ServerPlayerEntity rival, int side, int shields) {
        ORPHANS.remove(player.getUuid());
        RivalBladesPlayerComponent.KEY.get(player).startDuel(shields, world.getRandom().nextBoolean());
        duel.put(new Duellist(player.getUuid(), rival.getUuid(), side, Phase.DUELING, Choice.NONE, true));
        giveLongblade(player, RivalLongbladeItem.createAwakened());
        glow(player);
        // The pool covers him from now on (the row says DUELING): ×5 and full, no condition left over (owner
        // decisions 1, 2). / 从此刻起血量池覆盖他（行为 DUELING）：×5 并回满，不留任何伤病状态（所有者决定 1、2）。
        BodyHealthComponent.KEY.get(player).scaleMaxAndFill(RivalBladesRules.DUEL_POOL_SCALE_PERCENT / 100.0);
        BodyConditions.clearAll(player);
    }

    /**
     * A Rival Blades left without a rival wins at once, with the same aftermath as beating one (no banner kill line).
     * 没有宿敌的对立双刃直接胜出，后续与击败宿敌相同（播报不写击杀）。
     */
    private static void settleLoneDuellist(RivalDuelWorldComponent duel, ServerPlayerEntity player) {
        ORPHANS.remove(player.getUuid());
        RivalBladesPlayerComponent.KEY.get(player).startDuel(0, false);
        duel.put(new Duellist(player.getUuid(), null, RivalBladesRules.SIDE_CRIMSON, Phase.DUELING, Choice.NONE,
                true));
        player.sendMessage(Text.translatable(NO_RIVAL_KEY).formatted(Formatting.GOLD), false);
        RivalDuelVictory.declareWinner(player.getServerWorld(), player, false, null);
    }

    /** One longblade per duellist: never a second. / 每名决斗者一把长刀：绝不第二把。 */
    static void giveLongblade(ServerPlayerEntity player, ItemStack blade) {
        if (player.getInventory().contains(RivalLongbladeItem::isLongblade)) {
            return;
        }
        // Shown slot first (hotbar, then the limited inventory's second row), so it is in reach.
        // 优先放入显示栏位（快捷栏，再受限物品栏第二行），保证拿得到。
        if (!LimitedInventoryDelivery.insertInShownSlot(player, blade)) {
            player.getInventory().insertStack(blade);
        }
        player.getInventory().markDirty();
        player.currentScreenHandler.sendContentUpdates();
    }

    private static void glow(ServerPlayerEntity player) {
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, RivalBladesRules.GLOW_TICKS, 0,
                false, false, false));
    }

    /**
     * Inside a committed death: a duellist killed ends the duel, its rival wins; "亲手斩杀" when the rival answers for
     * the death ({@link DeathCause#of}, valid here). / 已生效的死亡中：决斗者死亡结束决斗，其宿敌胜出；由宿敌为此死亡负责时
     * （{@link DeathCause#of}，此处有效）记为“亲手斩杀”。
     */
    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
        ServerWorld world = victim.getServerWorld();
        Duellist row = RivalDuelWorldComponent.KEY.get(world).get(victim.getUuid());
        if (row == null || !row.dueling()) {
            return;
        }
        ServerPlayerEntity attacker = DeathCause.of(victim, reason).attacker();
        if (attacker == null) {
            attacker = killer;
        }
        boolean byRival = attacker != null && attacker.getUuid().equals(row.rival());
        endDuelOf(world, victim, row, byRival);
    }

    private static void endDuelOf(ServerWorld world, ServerPlayerEntity loser, Duellist row) {
        endDuelOf(world, loser, row, false);
    }

    /**
     * Server: {@code loser}'s duel is over (death, departure, role lost): its row and duel state go, its pool returns
     * to normal, and its rival, if still DUELING, wins. / 服务端：{@code loser} 的决斗结束（死亡、离开、失去职业）：其行与决斗
     * 状态移除，血量池恢复正常，其宿敌若仍在决斗中则胜出。
     */
    private static void endDuelOf(ServerWorld world, ServerPlayerEntity loser, Duellist row, boolean byRival) {
        RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
        duel.remove(loser.getUuid());
        duel.sync();
        release(loser);
        if (row.rival() != null && world.getServer().getPlayerManager().getPlayer(row.rival())
                instanceof ServerPlayerEntity rival && RivalDuelWorldComponent.isDueling(rival)) {
            RivalDuelVictory.declareWinner(rival.getServerWorld(), rival, byRival, loser.getPos());
        }
    }

    /**
     * Server: the pair's out-of-combat drains kill both on the same tick, so the duel ends with no winner. Both rows go
     * first, so neither death declares the other the winner; the caller then kills both.
     * 服务端：双方的脱战惩罚在同一刻同时致死，决斗无人胜出。先移除两行，这样任何一方的死亡都不会判另一方胜出；随后由调用方击杀两人。
     */
    static void endWithoutWinner(ServerWorld world, ServerPlayerEntity first, ServerPlayerEntity second) {
        RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
        duel.remove(first.getUuid());
        duel.remove(second.getUuid());
        duel.sync();
        release(first);
        release(second);
    }

    /**
     * A row just removed: his grenade areas closed; tracking, attack speed, duel state and pool back to normal.
     * 刚移除行后：关闭其手雷区域；追踪、攻速、决斗状态与血量池恢复正常。
     */
    private static void release(ServerPlayerEntity player) {
        AreaGrenadeAreas.closeAreasOf(player.getServerWorld(), player.getUuid());
        RivalBladesPresentation.refreshTracking(player);
        RivalDuelClock.clearAttackSpeed(player);
        RivalBladesPlayerComponent.KEY.get(player).clear();
        BodyHealthComponent.KEY.get(player).restoreAll();
    }

    /**
     * Server, every tick while the table has rows or a mid-round Rival Blades waits: glow, clocks, the rival-gone
     * and role-lost checks, the waiting ones, and the pending winners' screen counts.
     * 服务端，表中有行或有局中产生的对立双刃等待时每刻调用：发光、时钟、宿敌消失与失去职业检查、等待者，以及待选择胜者界面的人数。
     */
    static void tick(ServerWorld world, RivalDuelWorldComponent duel) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!game.isRunning()) {
            return;
        }
        boolean everySecond = world.getTime() % RivalBladesRules.GLOW_REFRESH_TICKS == 0;
        Role role = SparkDlcRoles.rivalBlades();
        for (Duellist snapshot : List.copyOf(duel.duellists())) {
            // Re-read: an earlier row of this loop may have ended this one's duel. / 重新读取：本循环前面的行可能已结束本行的决斗。
            Duellist row = duel.get(snapshot.id());
            if (row == null || !(world.getPlayerByUuid(row.id()) instanceof ServerPlayerEntity player)) {
                continue;
            }
            if (!row.dueling()) {
                if (everySecond && row.phase() == Phase.WON_PENDING && GameFunctions.isPlayerPlayingAndAlive(player)) {
                    RivalDuelVictory.sendFactionScreen(player, false);
                }
                continue;
            }
            if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
                continue;
            }
            if (game.getRole(player) != role) {
                // An admin took the role: the duel is over for him, the rival wins. / 管理员收回了身份：决斗结束，宿敌胜出。
                endDuelOf(world, player, row);
                continue;
            }
            if (rivalGone(world, row)) {
                ServerPlayerEntity rival = row.rival() == null ? null
                        : world.getServer().getPlayerManager().getPlayer(row.rival());
                RivalDuelVictory.declareWinner(world, player, false, rival == null ? null : rival.getPos());
                continue;
            }
            if (everySecond) {
                glow(player);
            }
            RivalDuelClock.tick(world, player);
        }
        // Every tick (the map is tiny): the round-start lone one settles on the first ACTIVE tick.
        // 每刻执行（映射极小）：开局落单者在第一个 ACTIVE 刻结算。
        if (!ORPHANS.isEmpty()) {
            settleOrphans(world, duel, game);
        }
    }

    /** The rival left, died, or is no longer in this duel. / 宿敌离开、死亡，或已不在本场决斗中。 */
    private static boolean rivalGone(ServerWorld world, Duellist row) {
        if (row.rival() == null) {
            return true;
        }
        ServerPlayerEntity rival = world.getServer().getPlayerManager().getPlayer(row.rival());
        if (rival == null || rival.getServerWorld() != world || !GameFunctions.isPlayerPlayingAndAlive(rival)) {
            return true;
        }
        Duellist other = RivalDuelWorldComponent.KEY.get(world).get(rival.getUuid());
        return other == null || !other.dueling() || !row.id().equals(other.rival());
    }

    /**
     * Pairs the Rival Blades made mid-round two by two; one left alone past the grace wins alone.
     * 把局中产生的对立双刃两两配对；宽限后仍独自一人的直接胜出。
     */
    private static void settleOrphans(ServerWorld world, RivalDuelWorldComponent duel, GameWorldComponent game) {
        Role role = SparkDlcRoles.rivalBlades();
        List<ServerPlayerEntity> waiting = new ArrayList<>();
        for (Map.Entry<UUID, Long> orphan : List.copyOf(ORPHANS.entrySet())) {
            if (!(world.getServer().getPlayerManager().getPlayer(orphan.getKey()) instanceof ServerPlayerEntity player)
                    || player.getServerWorld() != world) {
                continue;
            }
            if (!GameFunctions.isPlayerPlayingAndAlive(player) || game.getRole(player) != role
                    || duel.get(player.getUuid()) != null) {
                ORPHANS.remove(orphan.getKey());
                continue;
            }
            waiting.add(player);
        }
        int startingShields = RivalBladesRules.startingShields(game.getAllPlayers().size());
        int paired = 0;
        for (; paired + 1 < waiting.size(); paired += 2) {
            armPair(world, duel, waiting.get(paired), waiting.get(paired + 1), startingShields);
        }
        if (paired < waiting.size()) {
            ServerPlayerEntity lone = waiting.get(paired);
            Long since = ORPHANS.get(lone.getUuid());
            if (since != null && world.getTime() - since >= RivalBladesRules.SOLO_GRACE_TICKS
                    && game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE) {
                settleLoneDuellist(duel, lone);
            }
        }
        duel.sync();
        for (int i = 0; i + 1 < paired; i += 2) {
            presentPair(waiting.get(i), waiting.get(i + 1));
        }
    }

    /** Whether a mid-round Rival Blades waits for a rival (the table ticks then too). / 是否有局中产生的对立双刃在等待。 */
    static boolean hasWaiting() {
        return !ORPHANS.isEmpty();
    }

    /**
     * Server: the round is over: the table and every player's duel state cleared, pools and attack speed back to
     * normal. Wathe's own reset has already emptied inventories and effects.
     * 服务端：对局结束：清空配对表与每名玩家的决斗状态，血量池与攻速恢复正常。Wathe 自身的重置已清空物品栏与效果。
     */
    public static void clearRound(ServerWorld world) {
        RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
        for (Duellist row : List.copyOf(duel.duellists())) {
            if (world.getPlayerByUuid(row.id()) instanceof ServerPlayerEntity player) {
                RivalDuelClock.clearAttackSpeed(player);
                BodyHealthComponent.KEY.get(player).restoreAll();
            }
        }
        List<Duellist> rows = List.copyOf(duel.duellists());
        duel.clear();
        ORPHANS.clear();
        for (ServerPlayerEntity player : world.getPlayers()) {
            RivalBladesPlayerComponent.KEY.get(player).clear();
        }
        for (Duellist row : rows) {
            if (world.getPlayerByUuid(row.id()) instanceof ServerPlayerEntity player) {
                RivalBladesPresentation.refreshTracking(player);
            }
        }
    }
}
