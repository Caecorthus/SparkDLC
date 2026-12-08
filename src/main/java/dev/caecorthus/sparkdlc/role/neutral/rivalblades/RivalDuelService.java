/*
 * Derived from StarRailExpress RivalBladesRole (initializeMatchPairs, cleanupAfterGame) at commit
 * 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.inventory.LimitedInventoryDelivery;
import dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeItem;
import dev.caecorthus.sparkdlc.replay.api.SparkReplayApi;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Choice;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Duellist;
import dev.caecorthus.sparkdlc.role.neutral.rivalblades.RivalDuelWorldComponent.Phase;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Deals the duel and keeps its round state. Wathe draws the role as a group of two in one neutral slot
 * ({@link RivalBladesRules#SPAWN_GROUP_SIZE}); at the round start, on final roles, this service pairs the living Rival
 * Blades in world order (0 with 1, 2 with 3 …; even index 红刃 side 0, odd 蓝刃 side 1), gives each the starting
 * shields (the round's starting player count), an awakened longblade, the cloak and the glow, and fills the synced
 * {@link RivalDuelWorldComponent}. An odd one out (a forced role, an admin) takes one plain Civilian seat as its rival
 * (never a killer, police, special civilian or other neutral); a lone one with no such seat wins at once (StarRailExpress
 * lets a partnerless one win after a 5 s grace). The round start and end and Wathe's reset clear every state.
 *
 * <p>What happens inside the duel (clocks, tiers, drain, items, combat, protections, the win and its aftermath) is
 * added on top of this service by the later work streams; its TODOs mark where.</p>
 *
 * 发放决斗并保管其对局状态。Wathe 以一个中立名额两人一组抽取该职业（{@link RivalBladesRules#SPAWN_GROUP_SIZE}）；开局时按最终身份，
 * 本服务按世界顺序为存活的对立双刃配对（0 与 1、2 与 3……；偶数下标为红刃 0 号方，奇数为蓝刃 1 号方），给每人开局护盾（本局开局
 * 人数）、一把觉醒长刀、披风与发光，并填写同步的 {@link RivalDuelWorldComponent}。落单者（强制身份、管理员）占用一个普通平民座位作为
 * 宿敌（绝不占杀手、警察、特殊平民或其他中立）；找不到这样的座位时落单者直接胜出（StarRailExpress 让无搭档者在 5 秒宽限后胜出）。
 * 开局、结束与 Wathe 的重置会清空所有状态。
 *
 * <p>决斗内部发生的事（计时、阶位、脱战惩罚、道具、战斗、保护、胜利及其后续）由后续工作在本服务之上添加；TODO 标出了位置。</p>
 */
public final class RivalDuelService {
    /**
     * The role's own ON_FINISH_INITIALIZE phase, after the default one: roles are final there, the round still STARTING.
     * 该职业自有的 ON_FINISH_INITIALIZE 阶段，排在默认阶段之后：此时身份已是最终身份，对局仍处于 STARTING。
     */
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("rival_blades_finish_initialize");
    static final String ENTRY_KEY = "message.sparkdlc.rival_blades.entry";
    static final String NO_RIVAL_KEY = "message.sparkdlc.rival_blades.no_rival";
    static final String PARTNER_SEAT_KEY = "message.sparkdlc.rival_blades.partner_seat";

    private static boolean registered;

    private RivalDuelService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                pairRound(serverWorld, game);
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                clearRound(serverWorld);
            }
        });
        ResetPlayer.EVENT.register(player -> RivalBladesPlayerComponent.KEY.get(player).clear());
        // TODO(rival-blades duel): a mid-round RoleAssigned to the role (admin change) pairs or settles it; a duellist's
        // death, disconnect or role loss ends its pair (spec §8.1).
        // TODO（对立双刃决斗）：局中通过 RoleAssigned 成为该职业（管理员更改）时配对或结算；决斗者死亡、断线或失去职业时结束其配对
        // （规格 §8.1）。
    }

    /**
     * Server: pairs the round's living Rival Blades and arms them (see the class comment). Idempotent per round: it
     * starts from an empty table. Public because it is the round-start entry, not a test hook.
     * 服务端：为本局存活的对立双刃配对并发放装备（见类注释）。每局幂等：从空表开始。公开是因为它是开局入口，不是测试钩子。
     */
    public static void pairRound(ServerWorld world, GameWorldComponent game) {
        RivalDuelWorldComponent duel = RivalDuelWorldComponent.KEY.get(world);
        duel.clear();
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
            } else if (takesPartnerSeat(current)) {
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
            ServerPlayerEntity first = duellists.get(i);
            ServerPlayerEntity second = duellists.get(i + 1);
            arm(world, duel, first, second.getUuid(), RivalBladesRules.sideOf(i), startingShields);
            arm(world, duel, second, first.getUuid(), RivalBladesRules.sideOf(i + 1), startingShields);
        }
        if (duellists.size() % 2 != 0) {
            settleLoneDuellist(duel, duellists.getLast());
        }
        duel.sync();
        // Announced to everyone, without names (StarRailExpress). / 向所有人播报，不点名（StarRailExpress）。
        // TODO(rival-blades presentation): StarRailExpress shows it as a broadcast title for the safe time.
        // TODO（对立双刃表现）：StarRailExpress 在安全时间内以广播标题显示。
        Text entry = Text.translatable(ENTRY_KEY).formatted(Formatting.YELLOW);
        for (ServerPlayerEntity player : world.getPlayers()) {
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
        SparkTraitsApi.replaceTraitsIneligibleForCurrentRole(seat, (lost, gained) -> {
        });
        seat.sendMessage(Text.translatable(PARTNER_SEAT_KEY).formatted(Formatting.RED), false);
        return true;
    }

    private static void arm(ServerWorld world, RivalDuelWorldComponent duel, ServerPlayerEntity player, UUID rival,
                            int side, int shields) {
        RivalBladesPlayerComponent.KEY.get(player).startDuel(shields, world.getRandom().nextBoolean());
        duel.put(new Duellist(player.getUuid(), rival, side, Phase.DUELING, Choice.NONE, true));
        giveLongblade(player, RivalLongbladeItem.createAwakened());
        glow(player);
        // TODO(rival-blades health): cover the duellist's body pool, scale its maxima by
        // RivalBladesRules.DUEL_POOL_SCALE_PERCENT and refill it; exempt it from conditions (owner decisions 1, 2).
        // TODO（对立双刃血量）：让决斗者的部位血量池生效，按 DUEL_POOL_SCALE_PERCENT 放大上限并回满；免除其异常状态（所有者决定 1、2）。
        // TODO(rival-blades presentation): the opening camera, roll and intro cue (spec §1.5).
        // TODO（对立双刃表现）：开场镜头、翻滚与开场提示（规格 §1.5）。
    }

    /**
     * A Rival Blades left without a rival wins at once: the winner's single shield, a blank longblade, phase
     * WON_PENDING. / 没有宿敌的对立双刃直接胜出：胜者的一层护盾、一把白板长刀、WON_PENDING 阶段。
     */
    private static void settleLoneDuellist(RivalDuelWorldComponent duel, ServerPlayerEntity player) {
        RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(player);
        state.startDuel(RivalBladesRules.WINNER_SHIELDS, false);
        duel.put(new Duellist(player.getUuid(), null, RivalBladesRules.SIDE_CRIMSON, Phase.WON_PENDING, Choice.NONE,
                true));
        giveLongblade(player, RivalLongbladeItem.createBlank());
        player.sendMessage(Text.translatable(NO_RIVAL_KEY).formatted(Formatting.GOLD), false);
        // TODO(rival-blades victory): the winner's aftermath (see-all, 「角争」, the faction screen) as for a defeated rival.
        // TODO（对立双刃胜利）：与击败宿敌时相同的胜者后续（全场透视、「角争」、阵营界面）。
    }

    /** One longblade per duellist: never a second. / 每名决斗者一把长刀：绝不第二把。 */
    private static void giveLongblade(ServerPlayerEntity player, ItemStack blade) {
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
     * Server, every tick while the table has rows: keeps every living DUELING duellist glowing (map-wide, owner text).
     * 服务端，表中有行时每刻调用：让每名存活且在决斗中的决斗者保持发光（全图可见，所有者原文）。
     */
    static void tick(ServerWorld world, RivalDuelWorldComponent duel) {
        if (!GameWorldComponent.KEY.get(world).isRunning()) {
            return;
        }
        boolean refresh = world.getTime() % RivalBladesRules.GLOW_REFRESH_TICKS == 0;
        for (Duellist row : List.copyOf(duel.duellists())) {
            if (!row.dueling() || !(world.getPlayerByUuid(row.id()) instanceof ServerPlayerEntity player)
                    || !player.isAlive() || player.isSpectator()) {
                continue;
            }
            if (refresh) {
                glow(player);
            }
            // TODO(rival-blades duel): the duel clock (paused in the safe time and a time stop), tiers, the
            // out-of-combat drain, the tactical items and the rival-gone check (spec §2.10, §3.1, §4.4, §8.1).
            // TODO（对立双刃决斗）：决斗时钟（安全时间与时停中暂停）、阶位、脱战惩罚、战术道具与宿敌消失检查。
        }
    }

    /**
     * Server: the round is over: the table and every player's duel state cleared. Wathe's own reset has already emptied
     * inventories and effects. / 服务端：对局结束：清空配对表与每名玩家的决斗状态。Wathe 自身的重置已清空物品栏与效果。
     */
    public static void clearRound(ServerWorld world) {
        RivalDuelWorldComponent.KEY.get(world).clear();
        for (ServerPlayerEntity player : world.getPlayers()) {
            RivalBladesPlayerComponent.KEY.get(player).clear();
        }
    }
}
