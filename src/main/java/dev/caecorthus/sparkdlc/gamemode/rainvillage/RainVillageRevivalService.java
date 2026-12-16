package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightMapComponent.SpawnPoint;
import dev.caecorthus.sparkdlc.health.vitality.VitalityService;
import dev.caecorthus.sparkdlc.replay.api.SparkReplayApi;
import dev.caecorthus.sparkdlc.role.BodyRevival;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostLoadoutService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.special.vengefulspirit.VengefulSpiritRole;
import dev.caecorthus.sparkdlc.round.mapreset.api.SlimeRuntimeAccess;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.voice.WatheVoiceGroups;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheEntities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;

/**
 * Nobody stays dead in a Rain-Prayer Village round (owner 2026-12-15): a soul comes back as what it was, a killed
 * Operator and whoever joins in the middle of the round come back as Vengeful Spirits.
 * <ul>
 *     <li>A death, or a join, only queues ({@link RainVillageRoundComponent#waiting}); the player stands up in a later
 *     tick of the mode, never inside the kill, whose outcome still has to find the victim dead. Until then the action
 *     bar counts down.</li>
 *     <li>Every death of a member is sealed ({@link FinalDeaths}): no other revival, and no turning into a Wraith,
 *     competes with this one, which ignores the seal.</li>
 *     <li>A soul keeps role, items, coins and mana; only its life is new. The Sack Ghost's component was reset by its
 *     death, so its stage and its start arts are given back, and its realm cooldown and the Shroud it has drawn are
 *     not forgotten ({@link RainVillageRoundComponent#ghostMemories}).</li>
 *     <li>A killed Operator and a joiner belong to the souls at once but get the role only when standing up: Wathe
 *     takes a role without a death for a living player. A round that ends before that gives it to them, marked dead
 *     ({@link #settleWaiting}).</li>
 *     <li>Wathe's own kill of a player who leaves ({@code ESCAPED}) queues nothing; joining again does. A wait stands
 *     still while its player is offline. A soul who left still counts for a while ({@link #soulsLeft}).</li>
 * </ul>
 * Server only.
 * 祈雨村的对局里没有人会一直死去（所有者 2026-12-15）：怨魂以原本的身份归来，被杀的干员与对局中途加入的人以怨灵归来。
 * <ul>
 *     <li>死亡或加入只会排队（{@link RainVillageRoundComponent#waiting}）；玩家在模式之后的某个 tick 站起，绝不在击杀过程之中——
 *     击杀的结果仍需看到死者已死。此前动作栏会倒计时。</li>
 *     <li>成员的每次死亡都会被封存（{@link FinalDeaths}）：没有别的复活、也没有冤魂转化与它竞争，而它自己无视封存。</li>
 *     <li>怨魂保留身份、物品、金币与魔力，只有生命是新的。布袋鬼的组件已随死亡重置，因此会归还其阶段与开局诡物，而里世界冷却与
 *     已抽到的隐身不会被忘记（{@link RainVillageRoundComponent#ghostMemories}）。</li>
 *     <li>被杀的干员与中途加入者立即属于怨魂，但站起时才获得身份：Wathe 会把有身份而没有死亡的人当作存活。若对局在此之前结束，
 *     则在标记死亡的情况下授予身份（{@link #settleWaiting}）。</li>
 *     <li>玩家离开时 Wathe 自己的击杀（{@code ESCAPED}）不排队；重新加入才排队。玩家离线期间等待停住不走。离开的怨魂在一段时间内
 *     仍算在场（{@link #soulsLeft}）。</li>
 * </ul>
 * 仅服务端。
 */
public final class RainVillageRevivalService {
    /** The replay's reason of the new role: {@code replay.sparkdlc.role_changed.cause.sparkdlc.rain_village_spirit}. / 回放中新身份的原因。 */
    private static final Identifier SPIRIT_CAUSE = SparkDLC.id("rain_village_spirit");
    private static final String LABEL = "Rain-Prayer Village revival";

    private RainVillageRevivalService() {
    }

    static void register() {
        // Before WraithConversion's listener, which reads the seal in the same death (RainVillageService is registered
        // before RoleEvents). / 先于 WraithConversion 的监听器，后者在同一次死亡中读取封存（RainVillageService 先于 RoleEvents 注册）。
        KillPlayer.AFTER.register(RainVillageRevivalService::afterKill);
        SlimeRuntimeAccess.onJoinInventoryWipe(player -> afterJoin(player,
                SlimeMaps.joinDestination(player.getServer())));
    }

    private static void afterKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer,
                                  Identifier deathReason) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(victim.getWorld());
        if (!round.isMember(victim) || round.decided()) {
            return;
        }
        FinalDeaths.seal(victim);
        boolean ghost = SackGhostRules.isSackGhost(GameWorldComponent.KEY.get(victim.getWorld()).getRole(victim));
        if (ghost) {
            rememberGhost(round, victim);
        }
        if (!GameConstants.DeathReasons.ESCAPED.equals(deathReason)) {
            round.setSide(victim.getUuid(), RainVillageSide.VENGEFUL_SOULS);
            queue(round, victim, ghost ? RainVillageRules.GHOST_RETURN_TICKS : RainVillageRules.SPIRIT_RETURN_TICKS);
        }
    }

    // Inside the kill, after the realm the ghost may have had open was ended (which starts its cooldown) and before the
    // role's own next tick wipes the component.
    // 位于击杀过程之中：布袋鬼可能开启着的里世界已经结束（冷却由此开始），而职业自己的下一个 tick 尚未清空组件。
    private static void rememberGhost(RainVillageRoundComponent round, ServerPlayerEntity victim) {
        SackGhostComponent ghost = SackGhostComponent.KEY.get(victim);
        if (ghost.started()) {
            round.ghostMemories().put(victim.getUuid(), new RainVillageRoundComponent.GhostMemory(
                    victim.getWorld().getTime() + ghost.realmCooldown(), ghost.shroudDrawn()));
        }
    }

    /** {@code world} is where the joining player was sent to watch, the running match copy. / {@code world} 是加入者被送去观战的地方，即进行中的对局副本。 */
    static void afterJoin(ServerPlayerEntity player, ServerWorld world) {
        RainVillageRoundComponent round = RainVillageRoundComponent.KEY.get(world);
        if (!round.active() || round.decided()) {
            return;
        }
        round.setSide(player.getUuid(), RainVillageSide.VENGEFUL_SOULS);
        // Wathe writes an end row only for a profile it knows; who leaves again before the role is given has none.
        // Wathe 只为已知档案的玩家写入结算行；获得身份前又离开的玩家没有档案。
        GameWorldComponent.KEY.get(world).getGameProfiles().put(player.getUuid(), player.getGameProfile());
        queue(round, player, RainVillageRules.JOIN_RETURN_TICKS);
    }

    // Leaving and joining again never shortens a wait. / 退出再加入不会缩短等待。
    private static void queue(RainVillageRoundComponent round, ServerPlayerEntity player, int ticks) {
        round.waiting().merge(player.getUuid(), ticks, Math::max);
    }

    static void tick(ServerWorld world, RainVillageRoundComponent round) {
        for (Map.Entry<UUID, Integer> entry : Map.copyOf(round.waiting()).entrySet()) {
            UUID id = entry.getKey();
            int left = entry.getValue() - 1;
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(id);
            if (player == null || SlimeMaps.joinPending(id)) {
                // The rest of the wait is kept for when the player joins again; a life given before the join is routed
                // would be taken away by it. / 剩余的等待会保留到玩家重新加入；若在加入分流完成前复活，分流会把这条命收走。
                continue;
            }
            if (left <= 0) {
                round.waiting().remove(id);
                standUp(world, round, player);
            } else {
                round.waiting().put(id, left);
                if (left % 20 == 0) {
                    player.sendMessage(Text.translatable("message.sparkdlc.rain_village.returning", left / 20)
                            .formatted(Formatting.YELLOW), true);
                }
            }
        }
    }

    /** Once a tick, before the result is asked: for how long each soul has been gone. / 每 tick 一次，先于判定结果：每名怨魂已离开多久。 */
    static void countAway(ServerWorld world, RainVillageRoundComponent round) {
        round.sides().forEach((id, side) -> {
            PlayerEntity here = world.getPlayerByUuid(id);
            if (side != RainVillageSide.VENGEFUL_SOULS || here != null && GameFunctions.isPlayerPlayingAndAlive(here)
                    || round.waiting().containsKey(id) && world.getServer().getPlayerManager().getPlayer(id) != null) {
                round.away().remove(id);
            } else if (!SlimeMaps.joinPending(id)) {
                round.away().merge(id, 1, Integer::sum);
            }
        });
    }

    /** The souls alive, waiting, or gone for no longer than the grace. / 存活、等待归来，或离开未超过宽限时间的怨魂数。 */
    static int soulsLeft(RainVillageRoundComponent round) {
        int souls = 0;
        for (Map.Entry<UUID, RainVillageSide> member : round.sides().entrySet()) {
            if (member.getValue() == RainVillageSide.VENGEFUL_SOULS
                    && round.away().getOrDefault(member.getKey(), 0) <= RainVillageRules.AWAY_GRACE_TICKS) {
                souls++;
            }
        }
        return souls;
    }

    /**
     * Before the settlement is written: every soul still waiting for its role has it now, so that the round's end rows
     * show what it was when the round ended. Marked dead, because a role without a death counts as alive.
     * 写入结算之前：每名仍在等待身份的怨魂此刻就获得身份，使结算行显示对局结束时的实际身份。同时标记为死亡，因为有身份而没有死亡
     * 会被当作存活。
     */
    static void settleWaiting(ServerWorld world, RainVillageRoundComponent round) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        round.sides().forEach((id, side) -> {
            if (side != RainVillageSide.VENGEFUL_SOULS || isSoulRole(game.getRole(id))) {
                return;
            }
            game.markPlayerDead(id);
            ServerPlayerEntity player = world.getServer().getPlayerManager().getPlayer(id);
            SparkReplayApi.withRoleChangeCause(SPIRIT_CAUSE, (UUID) null, () -> {
                if (player != null) {
                    game.addRole(player, VengefulSpiritRole.ROLE);
                } else {
                    game.addRole(id, VengefulSpiritRole.ROLE);
                }
            });
        });
    }

    private static boolean isSoulRole(@Nullable Role role) {
        return role == VengefulSpiritRole.ROLE || SackGhostRules.isSackGhost(role);
    }

    private static void standUp(ServerWorld world, RainVillageRoundComponent round, ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Role role = game.getRole(player);

        world.getEntitiesByType(WatheEntities.PLAYER_BODY, body -> player.getUuid().equals(body.getPlayerUuid()))
                .forEach(Entity::discard);
        player.stopRiding();
        player.extinguish();
        SpawnPoint spawn = RainVillagePhaseService.randomSpawn(world, round.phase(), RainVillageSide.VENGEFUL_SOULS);
        BodyRevival.backToLife(world, player, new Vec3d(spawn.x(), spawn.y(), spawn.z()), spawn.yaw(), spawn.pitch());
        PlayerMoodComponent.KEY.get(player).reset();
        PlayerStaminaComponent.KEY.get(player).reset();
        if (!isSoulRole(role)) {
            becomeSpirit(world, player);
        } else {
            if (SackGhostRules.isSackGhost(role)) {
                restoreGhost(world, round, player);
            }
            WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(player);
            if (!mana.hasManaSystem()) {
                // The lobby a player passes through when joining again takes the mana away (WitchManaService).
                // 重新加入时经过的大厅会收走魔力（WitchManaService）。
                mana.setMana(RainVillageRules.START_MANA);
            }
        }
        startSoulLife(world, round, player);
        WatheVoiceGroups.resetPlayer(player.getUuid(), "Unable to reset the voice chat group after a " + LABEL);
    }

    private static void becomeSpirit(ServerWorld world, ServerPlayerEntity player) {
        player.getInventory().clear();
        // What the Operator's life left, its part maxima among it; before the role event, which fills some of it anew.
        // 干员的生命留下的一切，包括其部位上限；须在身份事件之前，后者会重新填入其中一部分。
        ResetPlayer.EVENT.invoker().onReset(player);
        BodyRevival.takeRole(world, player, VengefulSpiritRole.ROLE, SPIRIT_CAUSE, RainVillageRules.SPIRIT_COINS,
                LABEL);
        WitchPlayerComponent.KEY.get(player).setMana(RainVillageRules.START_MANA);
        RainVillageService.announce(player, RainVillageSide.VENGEFUL_SOULS, VengefulSpiritRole.ROLE);
    }

    // Begun here rather than by the role's own next tick, so that the stage it had is not announced as a new one.
    // 在此处启动而不等职业自己的下一个 tick，以免把原有的阶段当作新阶段播报。
    private static void restoreGhost(ServerWorld world, RainVillageRoundComponent round, ServerPlayerEntity player) {
        SackGhostComponent ghost = SackGhostComponent.KEY.get(player);
        ghost.begin(round.startPlayers());
        if (round.inUnderworld()) {
            int stage = RainVillagePhaseService.ghostStage(world);
            ghost.setStage(stage);
            ghost.setAnnouncedStage(stage);
        }
        RainVillageRoundComponent.GhostMemory memory = round.ghostMemories().remove(player.getUuid());
        if (memory != null) {
            ghost.setRealmCooldown((int) Math.max(0L, memory.realmReadyAt() - world.getTime()));
            ghost.setShroudDrawn(memory.shroudDrawn());
        }
        SackGhostLoadoutService.grantArts(player);
    }

    /** A full life for a soul, sized by its role and by the round's start. / 给怨魂一条满的生命，大小取决于身份与开局人数。 */
    static void startSoulLife(ServerWorld world, RainVillageRoundComponent round, ServerPlayerEntity player) {
        boolean ghost = SackGhostRules.isSackGhost(GameWorldComponent.KEY.get(world).getRole(player));
        int hp = RainVillageRules.soulHp(round.operatorTotal(), ghost, round.startPlayers());
        VitalityService.start(player, hp, hp);
    }
}
