package dev.caecorthus.sparkdlc.role.killer.commander;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.economy.KillerTeamEconomyService;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoleRules;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaGrappleService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.session.RiftSessionService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.tablet.TabletAnonymousAliases;
import dev.caecorthus.sparkdlc.tablet.TabletChannel;
import dev.caecorthus.sparkdlc.tablet.TabletStateService;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The Commander (指挥官), a killer. After a 50 s opening lock he marks living non-killers as threats from a menu
 * (ability key; at most two, a third replaces the oldest). Every living effective killer sees the threats highlighted.
 * When a threat dies by an effective killer's hand, the killer team purse gets {@code (living killers + 1) * 25}, the
 * killer's weapon cooldown is halved, and marking locks for 30 s. He learns the roles of Conscience traitors at the
 * start and hears when a traitor or an Undercover dies; his death is announced to the killers and clears his marks.
 * As the last living killer he unlocks the grenade and psycho mode in his shop and a 30% shorter revolver cooldown
 * ({@link CommanderShop}). In the killer tablet channel an unlinked Commander reads as "Commander" instead of "???".
 * 指挥官，杀手职业。开局锁定 50 秒后，可通过技能键菜单把存活的非杀手标记为威胁（最多两个，第三个替换最早的）。所有存活的
 * 有效杀手都能看到威胁高亮。威胁死于有效杀手之手时，杀手团队钱包获得（存活杀手数 + 1）× 25，击杀者的武器冷却减半，标记锁定
 * 30 秒。开局得知善良背叛者的职业，背叛者或卧底死亡时收到通知；指挥官死亡会通知杀手并清空其标记。成为最后存活的杀手时，
 * 商店解锁手雷与疯魔模式，左轮冷却缩短 30%（{@link CommanderShop}）。杀手平板频道中未互认的指挥官显示为“指挥官”而非「???」。
 */
public final class CommanderRole {
    public static final Identifier ID = SparkDLC.id("commander");
    public static final String NAME_KEY = "announcement.role.sparkdlc.commander";
    public static final int COLOR = 0x969696;
    public static final int THREAT_COLOR = 0xFF9B36;
    static final int OPENING_COOLDOWN = 50 * 20;
    static final int THREAT_DEATH_COOLDOWN = 30 * 20;
    private static final Map<ServerWorld, Round> ROUNDS = new HashMap<>();
    /** The local player's last status, client side only (shop building and the instinct colour read it).
     *  本地玩家最近一次收到的状态，仅客户端使用（构建商店与本能颜色读取）。 */
    private static CommanderPackets.Status clientStatus = CommanderPackets.Status.EMPTY;

    private static int clientCooldownSeconds;

    private CommanderRole() {}

    private static final class Round {
        final Map<UUID, State> commanders = new HashMap<>();
        final Map<UUID, CommanderPackets.Status> sent = new HashMap<>();
    }

    private static final class State {
        final LinkedHashSet<UUID> threats = new LinkedHashSet<>();
        long cooldownUntil;
        int sentCooldownSeconds = -1;
        long openedAt = Long.MIN_VALUE;
        int selectionToken;
        boolean menuOpen;
        boolean lastKiller;

        State(long now) {
            cooldownUntil = now + OPENING_COOLDOWN;
        }
    }

    public static void register() {
        CommanderShop.register();
        // Fixed Master Saboteur, never Conscience or Paranoid (owner rule), through the trait feature's role hooks.
        // 固定破坏大师，永不获得善良或偏执（所有者规则），经由天赋功能的职业钩子登记。
        SparkTraitsApi.registerRoleRequiredTrait(CommanderRole::isCommander, TraitIds.MASTER_SABOTEUR);
        SparkTraitsApi.registerRoleExcludedTraits(CommanderRole::isCommander,
                Set.of(TraitIds.CONSCIENCE, TraitIds.PARANOID));
        // Common start-up on both sides, so the client knows the alias key. / 双端公共启动，客户端因此知道别名键。
        TabletAnonymousAliases.register(NAME_KEY, (game, channel, member) ->
                channel == TabletChannel.KILLER && isCommander(game.getRole(member)));
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity server) {
                remove(server);
                if (isCommander(role)) stateFor(server);
            }
        });
        ResetPlayer.EVENT.register(CommanderRole::remove);
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> {
            if (!(world instanceof ServerWorld server)) return;
            for (ServerPlayerEntity commander : server.getPlayers()) {
                if (!isCommander(game.getRole(commander))) continue;
                State state = stateFor(commander);
                state.cooldownUntil = world.getTime() + OPENING_COOLDOWN;
                for (ServerPlayerEntity candidate : server.getPlayers()) {
                    if (isTraitor(candidate, game)) {
                        sendNotice(commander, Text.translatable("message.sparkdlc.commander.traitor_role",
                                Text.translatable("announcement.role." + game.getRole(candidate).identifier().getPath())));
                    }
                }
            }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(
                server -> ROUNDS.keySet().removeIf(world -> world.getServer() == server));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld server) clearRound(server);
        });
        ServerTickEvents.END_WORLD_TICK.register(CommanderRole::tick);
    }

    public static boolean isCommander(@Nullable Role role) {
        return role != null && ID.equals(role.identifier());
    }

    public static boolean isCommander(PlayerEntity player) {
        return isCommander(GameWorldComponent.KEY.get(player.getWorld()).getRole(player));
    }

    public static boolean isEffectiveKiller(PlayerEntity player, GameWorldComponent game) {
        return FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(player, game));
    }

    /** An original killer turned civilian by Conscience. / 被善良翻为好人的原始杀手。 */
    public static boolean isTraitor(ServerPlayerEntity player, GameWorldComponent game) {
        Role role = game.getRole(player);
        return role != null && role.canUseKiller() && SparkTraitsApi.hasActiveTrait(player, TraitIds.CONSCIENCE);
    }

    private static boolean alive(ServerPlayerEntity player) {
        return !player.isSpectator() && GameFunctions.isPlayerPlayingAndAlive(player);
    }

    static boolean active(ServerPlayerEntity player) {
        return GameWorldComponent.KEY.get(player.getWorld()).getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && alive(player);
    }

    private static State stateFor(ServerPlayerEntity player) {
        return ROUNDS.computeIfAbsent(player.getServerWorld(), ignored -> new Round()).commanders
                .computeIfAbsent(player.getUuid(), ignored -> new State(player.getWorld().getTime()));
    }

    private static @Nullable State findState(ServerPlayerEntity player) {
        Round round = ROUNDS.get(player.getServerWorld());
        return round == null ? null : round.commanders.get(player.getUuid());
    }

    private static void remove(ServerPlayerEntity player) {
        Round round = ROUNDS.get(player.getServerWorld());
        if (round != null) {
            round.commanders.remove(player.getUuid());
            if (round.sent.remove(player.getUuid()) != null) sendStatus(player, CommanderPackets.Status.EMPTY);
        }
    }

    private static void clearRound(ServerWorld world) {
        Round round = ROUNDS.remove(world);
        if (round != null) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (round.sent.containsKey(player.getUuid())) sendStatus(player, CommanderPackets.Status.EMPTY);
            }
        }
    }

    static void tick(ServerWorld world) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return;
        Round round = ROUNDS.get(world);
        // Restoring an ACTIVE roster does not fire RoleAssigned or ON_FINISH_INITIALIZE.
        // 恢复进行中的对局名单时不会触发 RoleAssigned 或 ON_FINISH_INITIALIZE。
        if (round == null) {
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (isCommander(game.getRole(player)) && alive(player)) {
                    stateFor(player);
                    round = ROUNDS.get(world);
                    break;
                }
            }
            if (round == null) {
                return;
            }
        }
        syncRound(world, game, round, livingKillers(world, game));
    }

    /** The living effective killers online in this world, the ones messages reach. / 本世界在线的存活有效杀手，即消息的接收者。 */
    private static List<ServerPlayerEntity> livingKillers(ServerWorld world, GameWorldComponent game) {
        // A feign can put a living killer in spectator mode without committing a death.
        // 假死可能让仍然存活的杀手进入旁观模式，阵营存活人数以实际死亡记录为准。
        return world.getPlayers(player -> game.hasAnyRole(player) && !game.isPlayerDead(player.getUuid())
                && isEffectiveKiller(player, game));
    }

    /**
     * How many killers are still alive by the round's death record, a disconnected one included (Wathe keeps a player
     * who left alive): leaving must not make the Commander the last killer. An offline player's faction is that of
     * the role, since the effective faction needs the player.
     * 按本局死亡记录仍存活的杀手人数，包括已断线者（Wathe 让离线玩家保持存活）：有人退出不能让指挥官成为最后的杀手。离线玩家
     * 的阵营按其职业判断，因为有效阵营需要玩家实体。
     */
    static int livingKillerCount(ServerWorld world, GameWorldComponent game) {
        int count = 0;
        for (UUID id : game.getAllAlivePlayers()) {
            ServerPlayerEntity online = world.getServer().getPlayerManager().getPlayer(id);
            Identifier faction = online != null ? SparkFactionApi.resolveEffectiveFaction(online, game)
                    : SparkFactionApi.resolveEffectiveFaction(game.getRole(id));
            if (FactionIds.KILLER.equals(faction)) count++;
        }
        return count;
    }

    private static void syncRound(ServerWorld world, GameWorldComponent game, Round round,
                                  List<ServerPlayerEntity> killers) {
        if (killers.size() == 1 && isCommander(game.getRole(killers.getFirst())) && livingKillerCount(world, game) == 1) {
            ServerPlayerEntity last = killers.getFirst();
            // Death clears the marks, but a same-role revival skips RoleAssigned.
            // 死亡会清掉标记，原身份复活却不会触发 RoleAssigned。
            State state = stateFor(last);
            if (!state.lastKiller) {
                state.lastKiller = true;
                int remaining = ExactItemCooldowns.remainingTicks(last, WatheItems.REVOLVER);
                if (remaining > 0) ExactItemCooldowns.setPastModifiers(last, WatheItems.REVOLVER, remaining * 7 / 10);
            }
        }
        Set<UUID> threats = new TreeSet<>();
        round.commanders.values().forEach(state -> threats.addAll(state.threats));
        for (ServerPlayerEntity player : world.getPlayers()) {
            UUID id = player.getUuid();
            State state = round.commanders.get(id);
            if (state != null && alive(player) && isCommander(game.getRole(player))) {
                int seconds = (int) ((Math.max(0L, state.cooldownUntil - world.getTime()) + 19L) / 20L);
                if (seconds != state.sentCooldownSeconds && player.networkHandler != null
                        && ServerPlayNetworking.canSend(player, CommanderPackets.Cooldown.ID)) {
                    ServerPlayNetworking.send(player, new CommanderPackets.Cooldown(seconds));
                    state.sentCooldownSeconds = seconds;
                }
            }
            CommanderPackets.Status next = alive(player) && isEffectiveKiller(player, game)
                    ? new CommanderPackets.Status(state != null && state.lastKiller, List.copyOf(threats))
                    : CommanderPackets.Status.EMPTY;
            if (next.equals(round.sent.getOrDefault(id, CommanderPackets.Status.EMPTY))) continue;
            if (sendStatus(player, next)) {
                if (next.equals(CommanderPackets.Status.EMPTY)) round.sent.remove(id);
                else round.sent.put(id, next);
            }
        }
        // A player who left this world but is still online elsewhere is told to clear, not just forgotten.
        // 离开本世界但仍在线的玩家会收到清空状态，而不是仅被遗忘。
        round.sent.keySet().removeIf(id -> {
            if (world.getPlayerByUuid(id) != null) return false;
            ServerPlayerEntity elsewhere = world.getServer().getPlayerManager().getPlayer(id);
            if (elsewhere != null) sendStatus(elsewhere, CommanderPackets.Status.EMPTY);
            return true;
        });
    }

    private static boolean sendStatus(ServerPlayerEntity player, CommanderPackets.Status status) {
        if (player.networkHandler == null || !ServerPlayNetworking.canSend(player, CommanderPackets.Status.ID)) return false;
        ServerPlayNetworking.send(player, status);
        return true;
    }

    public static void setClientStatus(CommanderPackets.Status status) {
        clientStatus = status;
    }

    public static int clientCooldownSeconds() {
        return clientCooldownSeconds;
    }

    public static void setClientCooldownSeconds(int seconds) {
        clientCooldownSeconds = seconds;
    }

    public static boolean isClientThreat(UUID player) {
        return clientStatus.threats().contains(player);
    }

    public static boolean lastKillerUnlocked(PlayerEntity player) {
        if (player.getWorld().isClient) return clientStatus.lastKiller();
        if (!(player instanceof ServerPlayerEntity server)) return false;
        State state = findState(server);
        return state != null && state.lastKiller;
    }

    private static boolean mayUse(ServerPlayerEntity player, State state) {
        long now = player.getWorld().getTime();
        if (now < state.cooldownUntil) {
            player.sendMessage(Text.translatable("message.sparkdlc.commander.cooldown",
                    (state.cooldownUntil - now + 19) / 20), true);
            return false;
        }
        return !NinjaGrappleService.isHeld(player) && !ControlExpertStun.isStunned(player)
                && !NoellesTaotieSeekerBridge.isSwallowed(player) && !NoellesSilenceBridge.isSilenced(player)
                && !RiftSessionService.isInside(player) && !SparkTraitsApi.isRoleSkillBlocked(player)
                && !GrandWitchFearService.denyRoleSkillIfFeared(player);
    }

    static void requestMenu(ServerPlayerEntity player) {
        if (!active(player) || !isCommander(player)) return;
        State state = stateFor(player);
        long now = player.getWorld().getTime();
        if (state.openedAt == now || !mayUse(player, state)
                || !ServerPlayNetworking.canSend(player, CommanderPackets.Menu.ID)) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        List<ServerPlayerEntity> targets = player.getServerWorld().getPlayers(target -> isMarkable(player, target, game));
        state.openedAt = now;
        state.menuOpen = true;
        ServerPlayNetworking.send(player, new CommanderPackets.Menu(++state.selectionToken,
                targets.stream().map(PlayerEntity::getUuid).toList(),
                targets.stream().map(target -> target.getGameProfile().getName()).toList()));
    }

    static void select(ServerPlayerEntity player, UUID targetId, int token) {
        State state = findState(player);
        if (!active(player) || !isCommander(player) || state == null
                || !state.menuOpen || state.selectionToken != token || !mayUse(player, state)) return;
        state.menuOpen = false;
        if (player.getServerWorld().getPlayerByUuid(targetId) instanceof ServerPlayerEntity target) mark(player, target);
    }

    /**
     * A threat is a living player other than the Commander who is not an effective killer: a Conscience traitor or an
     * Undercover can be marked, a teammate cannot (a teammate's death must not pay the threat bounty).
     * 威胁是指挥官以外、非有效杀手的存活玩家：善良背叛者或卧底可以被标记，队友不行（队友死亡不得领取威胁奖励）。
     */
    static boolean isMarkable(ServerPlayerEntity commander, ServerPlayerEntity target, GameWorldComponent game) {
        return target != commander && alive(target) && target.getWorld() == commander.getWorld()
                && !isEffectiveKiller(target, game) && DirectSkillTargeting.allows(commander, target);
    }

    static boolean mark(ServerPlayerEntity player, ServerPlayerEntity target) {
        ServerWorld world = player.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (!active(player) || !isCommander(player) || !isMarkable(player, target, game)) return false;
        State state = stateFor(player);
        if (player.getWorld().getTime() < state.cooldownUntil || !state.threats.add(target.getUuid())) return false;
        if (state.threats.size() > 2) state.threats.removeFirst();
        List<ServerPlayerEntity> killers = livingKillers(world, game);
        Text message = Text.translatable("message.sparkdlc.commander.marked", target.getGameProfile().getName());
        for (ServerPlayerEntity killer : killers) if (alive(killer)) killer.sendMessage(message, true);
        NbtCompound replay = new NbtCompound();
        replay.putString("action", "mark_threat");
        dev.doctor4t.wathe.record.GameRecordManager.recordSkillUse(player, ID, target, replay);
        syncRound(world, game, ROUNDS.get(world), killers);
        return true;
    }

    /** Called after death interception has settled; {@code traitor} and {@code needle} were read before Wathe reset
     *  the victim. A threat killed by an effective killer pays the team purse and halves the killer's weapon cooldown.
     *  在死亡拦截结算之后调用；traitor 与 needle 在 Wathe 重置受害者之前读取。威胁死于有效杀手之手时向团队钱包付款，并将
     *  击杀者的武器冷却减半。 */
    public static void confirmedDeath(ServerPlayerEntity victim, @Nullable ServerPlayerEntity actor, Identifier reason,
                                      boolean traitor, boolean needle) {
        ServerWorld world = victim.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Round round = ROUNDS.get(world);
        if (round == null || game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) return;
        UUID id = victim.getUuid();
        round.commanders.remove(id);
        List<ServerPlayerEntity> killers = livingKillers(world, game);
        Role victimRole = game.getRole(victim);
        boolean undercover = UndercoverRoleRules.isUndercover(victimRole);
        if (isCommander(victimRole)) {
            Text message = Text.translatable("message.sparkdlc.commander.died", victim.getGameProfile().getName());
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (alive(player) && (isEffectiveKiller(player, game)
                        || UndercoverRoleRules.isUndercover(game.getRole(player)))) sendNotice(player, message);
            }
        }
        boolean marked = false;
        for (ServerPlayerEntity commander : world.getPlayers()) {
            State state = round.commanders.get(commander.getUuid());
            if (state == null || !alive(commander) || !isCommander(game.getRole(commander))) continue;
            if (state.threats.remove(id)) {
                marked = true;
                state.cooldownUntil = world.getTime() + THREAT_DEATH_COOLDOWN;
                state.menuOpen = false;
            }
            if (traitor || undercover) {
                sendNotice(commander, Text.translatable(undercover ? "message.sparkdlc.commander.undercover_dead"
                        : "message.sparkdlc.commander.traitor_dead", victim.getGameProfile().getName()));
            }
        }
        if (marked && actor != null && actor.getWorld() == world && isEffectiveKiller(actor, game)) {
            SparkTraitsApi.halveKillWeaponCooldown(actor, victim, reason, needle);
            KillerTeamEconomyService.creditBonus(world, (livingKillerCount(world, game) + 1) * 25);
            Text message = Text.translatable("message.sparkdlc.commander.cleared", victim.getGameProfile().getName());
            for (ServerPlayerEntity killer : killers) if (alive(killer)) sendNotice(killer, message);
        }
        syncRound(world, game, round, killers);
    }

    private static void sendNotice(ServerPlayerEntity recipient, Text message) {
        TabletStateService.sendPrivateNotice(recipient, TabletChannel.KILLER, message);
    }
}
