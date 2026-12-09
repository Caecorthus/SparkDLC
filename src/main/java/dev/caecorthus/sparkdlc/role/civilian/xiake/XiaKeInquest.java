package dev.caecorthus.sparkdlc.role.civilian.xiake;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaDeathCauseService;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.record.DeathSnapshot;
import dev.caecorthus.sparkdlc.role.AbilityLocks;
import dev.caecorthus.sparkdlc.role.FeigningVictims;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class XiaKeInquest {
    private static final int PRICE = 150;
    private static final double BODY_REACH = 4.5;
    private static final Set<AbilityLocks.Lock> LOCKS = AbilityLocks.of(AbilityLocks.Lock.ROLE_SKILL_BLOCK,
            AbilityLocks.Lock.ENGINEER_STUN, AbilityLocks.Lock.CONTROL_EXPERT_STUN, AbilityLocks.Lock.TAOTIE_DAZE,
            AbilityLocks.Lock.SWALLOWED);
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<ServerWorld, Map<UUID, Long>> PENDING = new HashMap<>();

    private XiaKeInquest() {}

    static void register() {
        ServerTickEvents.END_WORLD_TICK.register(XiaKeInquest::tick);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            PENDING.remove(world);
            SESSIONS.values().removeIf(session -> session.world() == world);
        });
        ServerDisconnectCleanup.register((player, server) -> SESSIONS.remove(player.getUuid()));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            SESSIONS.clear();
            PENDING.clear();
        });
    }

    static void request(ServerPlayerEntity player) {
        if (!canInvestigate(player)) return;
        Vec3d start = player.getEyePos();
        Vec3d aim = Vec3d.fromPolar(player.getPitch(), player.getYaw());
        Vec3d end = player.getWorld().raycast(new RaycastContext(start, start.add(aim.multiply(BODY_REACH)),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player)).getPos();
        Vec3d delta = end.subtract(start);
        var hit = ProjectileUtil.raycast(player, start, end, player.getBoundingBox().stretch(delta).expand(1),
                entity -> entity instanceof PlayerBodyEntity && entity.isAlive(), delta.lengthSquared());
        if (hit == null || !(hit.getEntity() instanceof PlayerBodyEntity body)) {
            player.sendMessage(Text.translatable("message.sparkdlc.xia_ke.aim_at_body"), true);
            return;
        }
        UUID token = open(player, body);
        if (token == null) {
            player.sendMessage(Text.translatable("message.sparkdlc.xia_ke.no_evidence"), true);
            return;
        }
        NbtList suspects = new NbtList();
        for (GameProfile profile : GameWorldComponent.KEY.get(player.getWorld()).getGameProfiles().values()) {
            NbtCompound suspect = new NbtCompound();
            suspect.putUuid("id", profile.getId());
            suspect.putString("name", profile.getName());
            suspects.add(suspect);
        }
        NbtCompound choices = new NbtCompound();
        choices.put("suspects", suspects);
        ServerPlayNetworking.send(player, new XiaKePackets.Menu(token, choices));
    }

    static @Nullable UUID open(ServerPlayerEntity player, PlayerBodyEntity body) {
        if (!canInvestigate(player) || !inReach(player, body)) return null;
        Evidence evidence = readEvidence(body);
        if (evidence == null) return null;
        UUID token = UUID.randomUUID();
        SESSIONS.put(player.getUuid(), new Session(player.getServerWorld(), body.getUuid(), token, evidence));
        return token;
    }

    static boolean submit(ServerPlayerEntity player, XiaKePackets.Submit guess) {
        Session session = SESSIONS.get(player.getUuid());
        ServerWorld world = player.getServerWorld();
        if (session == null || session.world() != world || !session.token().equals(guess.token())
                || !canInvestigate(player) || !(world.getEntity(session.body()) instanceof PlayerBodyEntity body)
                || !inReach(player, body) || !session.evidence().equals(readEvidence(body))) return false;
        // A verdict on a suspect who is offline, dead or already sentenced could never execute anyone, so it is refused
        // before the fee, whatever its answer, and the session stays open for another pick. Judged on the named suspect,
        // not on the real killer, so the refusal says nothing about whether the verdict was right.
        // 对已离线、已死亡或已被判处决的嫌疑人下判定永远不会处决任何人，因此无论答案对错都在收费前拒绝，并保留会话以便重选。
        // 依据的是所指认的嫌疑人而非真正的凶手，因此拒绝不会透露判定是否正确。
        String unavailable = unavailableSuspect(world, guess.killer());
        if (unavailable != null) {
            player.sendMessage(Text.translatable(unavailable), true);
            return false;
        }
        SESSIONS.remove(player.getUuid());
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(player);
        if (shop.getBalance() < PRICE) {
            player.sendMessage(Text.translatable("message.sparkdlc.xia_ke.poor"), true);
            return false;
        }
        shop.addToBalance(-PRICE);
        Evidence evidence = session.evidence();
        boolean correct = evidence.cause().equals(guess.cause()) && evidence.killer().equals(guess.killer())
                && evidence.role().equals(guess.role());
        if (!correct) {
            player.sendMessage(Text.translatable("message.sparkdlc.xia_ke.wrong"), true);
            return false;
        }
        // unavailableSuspect just confirmed the named (here: the real) killer is online, alive and not yet queued.
        // unavailableSuspect 刚确认所指认的（此处即真正的）凶手在线、存活且尚未排队。
        ServerPlayerEntity killer = (ServerPlayerEntity) world.getPlayerByUuid(evidence.killer());
        if (!executable(player, killer)) {
            player.sendMessage(Text.translatable("message.sparkdlc.xia_ke.correct_spared"), true);
            return true;
        }
        player.sendMessage(Text.translatable("message.sparkdlc.xia_ke.correct"), true);
        PENDING.computeIfAbsent(world, ignored -> new HashMap<>()).put(evidence.killer(), world.getTime() + 100);
        killer.sendMessage(Text.translatable("message.sparkdlc.xia_ke.warning"), true);
        return true;
    }

    /** The refusal message key for a suspect no verdict could execute, or null. / 无法被任何判定处决的嫌疑人的拒绝提示键，否则为 null。 */
    private static @Nullable String unavailableSuspect(ServerWorld world, UUID suspect) {
        if (!(world.getPlayerByUuid(suspect) instanceof ServerPlayerEntity online)
                || !GameFunctions.isPlayerPlayingAndAlive(online)) return "message.sparkdlc.xia_ke.suspect_gone";
        Map<UUID, Long> executions = PENDING.get(world);
        return executions != null && executions.containsKey(suspect) ? "message.sparkdlc.xia_ke.already_sentenced" : null;
    }

    /**
     * Owner decision 2026-12-01 (只处决非好人阵营): only a killer outside the good side is executed, never the Xia Ke
     * himself. "Good side" is the effective civilian faction ({@code SparkFactionApi.resolveEffectiveFaction}), the
     * check the other civilian-side rules use, so a recruited or converted player counts by the side he plays now.
     * 所有者决定 2026-12-01（只处决非好人阵营）：只处决不属于好人阵营的凶手，绝不处决侠客本人。“好人阵营”即有效阵营为平民
     * （{@code SparkFactionApi.resolveEffectiveFaction}），与其他平民侧规则所用的判断一致，因此被招募或被转化的玩家按其当前所在阵营计。
     */
    static boolean executable(ServerPlayerEntity xiaKe, ServerPlayerEntity killer) {
        return !killer.getUuid().equals(xiaKe.getUuid()) && !FactionIds.CIVILIAN.equals(
                SparkFactionApi.resolveEffectiveFaction(killer, GameWorldComponent.KEY.get(killer.getWorld())));
    }

    static void tick(ServerWorld world) {
        Map<UUID, Long> executions = PENDING.get(world);
        if (executions == null) return;
        if (GameWorldComponent.KEY.get(world).getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            PENDING.remove(world);
            return;
        }
        for (Iterator<Map.Entry<UUID, Long>> it = executions.entrySet().iterator(); it.hasNext();) {
            var execution = it.next();
            if (execution.getValue() > world.getTime()) continue;
            UUID target = execution.getKey();
            it.remove();
            // The side is read again at the deadline: a killer who joined the good side meanwhile is spared.
            // 到期时再次读取阵营：期间加入好人阵营的凶手不会被处决。
            if (world.getPlayerByUuid(target) instanceof ServerPlayerEntity victim
                    && GameFunctions.isPlayerPlayingAndAlive(victim) && !FactionIds.CIVILIAN.equals(
                            SparkFactionApi.resolveEffectiveFaction(victim, GameWorldComponent.KEY.get(world)))) {
                GameFunctions.killPlayer(victim, true, null, XiaKe.EXECUTION, true);
            }
        }
        if (executions.isEmpty()) PENDING.remove(world);
    }

    private static boolean canInvestigate(ServerPlayerEntity player) {
        return XiaKe.canAct(player, GameWorldComponent.KEY.get(player.getWorld()))
                && !AbilityLocks.isLocked(player, LOCKS) && !GrandWitchFearService.denyRoleSkillIfFeared(player);
    }

    private static boolean inReach(ServerPlayerEntity player, PlayerBodyEntity body) {
        return player.getWorld() == body.getWorld() && body.isAlive()
                && player.getEyePos().squaredDistanceTo(body.getBoundingBox().getCenter()) <= BODY_REACH * BODY_REACH
                && player.canSee(body);
    }

    /** Use the committed death at this body's tick, with the recorded killer role.
     * 使用该尸体死亡时刻的已提交记录及当时的凶手职业。 */
    private static @Nullable Evidence readEvidence(PlayerBodyEntity body) {
        GameWorldComponent game = GameWorldComponent.KEY.get(body.getWorld());
        UUID victim = body.getPlayerUuid();
        if (!game.isPlayerDead(victim) || FeigningVictims.isFakeBody(body) || SparkTraitsApi.isFakeDeathBody(body)
                || !GameRecordManager.hasActiveMatch()) return null;
        var match = GameRecordManager.getCurrentMatch();
        if (match == null || !match.getDimensionId().equals(body.getWorld().getRegistryKey().getValue())) return null;
        var events = match.getEvents();
        for (int i = events.size() - 1; i >= 0; i--) {
            var event = events.get(i);
            if (event.worldTick() < body.getDeathGameTime()) break;
            if (event.worldTick() != body.getDeathGameTime() || !GameRecordTypes.DEATH.equals(event.type())) continue;
            NbtCompound data = event.data();
            // Matched by the reason the death was recorded with (Remilia may have changed the one the corpse shows);
            // the evidence below still carries the cause the corpse shows.
            // 用死亡被记录时的死因比对（蕾米莉亚可能已改掉尸体显示的死因）；下面的证据仍带着尸体显示的死因。
            if (!data.containsUuid("target") || !victim.equals(data.getUuid("target"))
                    || !RemiliaDeathCauseService.recordedReason(body).toString().equals(data.getString("death_reason"))
                    || !data.containsUuid("actor")) continue;
            Identifier role = Identifier.tryParse(data.getString(DeathSnapshot.KEY_KILLER_ROLE));
            if (role != null && WatheRoles.getRole(role) != null) {
                return new Evidence(body.getDeathReason(), data.getUuid("actor"), role);
            }
        }
        return null;
    }

    private record Evidence(Identifier cause, UUID killer, Identifier role) {}
    private record Session(ServerWorld world, UUID body, UUID token, Evidence evidence) {}
}
