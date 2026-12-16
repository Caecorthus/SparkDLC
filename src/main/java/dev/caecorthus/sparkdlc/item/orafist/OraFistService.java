/*
 * Derived from StarRailExpress OraPunchManager and BowenBadgeItem at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.orafist;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyHurt;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.item.InnocentKillPunishment;
import dev.caecorthus.sparkdlc.item.rope.RopeStrangleHold;
import dev.caecorthus.sparkdlc.item.rope.RopeTargeting;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertTaserTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Ora Fist's rush (owner 2026-12-09: "右键进入攻击期间，对第一个打到的目标与自身绑定；除非自身或目标死亡，否则切换物品无法
 * 取消锁定。攻击期间目标无法移动并始终固定在你前方。6秒内右键攻击20次即可击杀目标。超时未完成则进入一半冷却（6秒），成功击杀
 * 进入冷却12秒"). Server only; the item works for whoever holds it and nothing here reads a role (iron rule).
 *
 * <p>A right click that hits a living player on the 4-block aim ray binds him: that click is punch 1. While bound he is
 * held ({@link OraFistHold}, the Control Expert stun seam: no movement keys, no item, no skill) and put, every server
 * tick, 1.6 blocks in front of the holder along the holder's horizontal look, pulled back before the first wall. The
 * holder stays free. Each further click whose ray hits the bound player counts once (at least 2 ticks apart) and only
 * shows: the hurt flash without damage, the swing of alternating hands, particles and sounds. Punch 20 is ONE attack,
 * built once and struck through {@code Attacks.strike} as an outright kill with the fist's death reason and the holder
 * as killer, so every protection answers it and both damage modes land it the same way; then the item cools down 12 s.
 * A rush that runs 6 s without its 20th punch lets go and the item cools down 6 s. The holder's or the bound player's
 * death, leaving, a reset or the round's end let go without a cooldown; changing the held item never does.</p>
 *
 * <p>Seam: the 6 s are counted on this class's own server-tick counter, not on the world clock, which stands still in
 * a time stop; a frozen player can be bound and punched, and the count runs on.</p>
 *
 * 欧拉一拳的连打（所有者 2026-12-09）。仅服务端；物品谁拿着谁就能用，此处不读取任何职业（铁令）。
 *
 * <p>右键命中 4 格瞄准射线上的存活玩家即绑定他：这一下算第 1 拳。绑定期间他被定身（{@link OraFistHold}，控场专家眩晕接缝：不能
 * 移动、不能用物品、不能用技能），并在每个服务端刻被放到持有者水平视线前方 1.6 格处，遇墙则退到墙前。持有者保持自由。之后每次射线
 * 命中被绑定玩家的右键计一拳（至少间隔 2 刻），且只做展示：无伤害的受击闪红、左右手交替挥动、粒子与音效。第 20 拳是“一次”攻击，
 * 只构建一次并经 {@code Attacks.strike} 作为直接击杀发出，死因为欧拉一拳、击杀者为持有者，因此所有防护都会应答，两种伤害模式以同样
 * 方式落地；随后物品冷却 12 秒。6 秒内没打出第 20 拳的连打会松开，物品冷却 6 秒。持有者或被绑定玩家死亡、离开、重置或对局结束时
 * 松开且不进入冷却；切换手持物品不会松开。</p>
 *
 * <p>接缝：这 6 秒按本类自己的服务端刻计数，而不是按在时停中静止的世界时钟；被冻结的玩家可以被绑定和击打，计数照常进行。</p>
 */
public final class OraFistService {
    private static final Vector3f GOLD = new Vector3f(1.0F, 0.84F, 0.18F);

    /** One running rush. Server thread only. / 一次进行中的连打。仅服务端线程。 */
    private static final class Session {
        final UUID holder;
        final UUID target;
        int punches;
        int ticksLeft = OraFistRules.RUSH_TICKS;
        long lastPunchTick;

        Session(UUID holder, UUID target, long now) {
            this.holder = holder;
            this.target = target;
            this.punches = 1;
            this.lastPunchTick = now;
        }
    }

    private static final Map<UUID, Session> BY_HOLDER = new HashMap<>();
    private static final Map<UUID, Session> BY_TARGET = new HashMap<>();
    /** Counts server ticks, also through a time stop. / 服务端刻计数，时停期间照常递增。 */
    private static long serverTicks;
    private static boolean registered;

    private OraFistService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        OraFistDoors.register();
        ServerTickEvents.END_SERVER_TICK.register(OraFistService::tick);
        // Death of either side ends the rush without a cooldown; only bookkeeping, the kill is never touched.
        // 任一方死亡都会结束连打且不进入冷却；仅做记录，从不改动击杀。
        KillPlayer.AFTER.register((victim, killer, reason) -> release(victim));
        ServerDisconnectCleanup.register((player, server) -> release(player));
        ResetPlayer.EVENT.register(player -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                release(serverPlayer);
            }
        });
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                releaseAll(serverWorld.getServer());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            BY_HOLDER.clear();
            BY_TARGET.clear();
        });
    }

    /** The side {@code player} has in a running rush. / {@code player} 在进行中连打里的角色。 */
    static OraFistComponent.Side serverSide(PlayerEntity player) {
        UUID id = player.getUuid();
        if (BY_TARGET.containsKey(id)) {
            return OraFistComponent.Side.BOUND;
        }
        return BY_HOLDER.containsKey(id) ? OraFistComponent.Side.RUSHING : OraFistComponent.Side.NONE;
    }

    /** Punches landed in {@code holder}'s running rush, 0 without one. / {@code holder} 进行中连打已打出的拳数，没有则为 0。 */
    public static int punches(ServerPlayerEntity holder) {
        Session session = BY_HOLDER.get(holder.getUuid());
        return session == null ? 0 : session.punches;
    }

    /**
     * One right click with the fist. Returns whether the click did anything.
     * 用欧拉一拳的一次右键。返回这次点击是否产生了效果。
     */
    public static boolean punch(ServerPlayerEntity holder) {
        Session session = BY_HOLDER.get(holder.getUuid());
        return session != null ? rushPunch(holder, session) : bind(holder);
    }

    private static boolean bind(ServerPlayerEntity holder) {
        ServerWorld world = holder.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        ItemStack fist = heldFist(holder);
        if (fist.isEmpty()
                || game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !RopeTargeting.isParticipant(holder)
                || serverSide(holder) != OraFistComponent.Side.NONE
                || RopeStrangleHold.isHeld(holder)
                || RopeTargeting.isControlled(holder)
                || SparkTraitsApi.blocksWeaponAction(holder, fist)) {
            return false;
        }
        ServerPlayerEntity target = ControlExpertTaserTargeting.findTarget(holder, OraFistRules.RANGE,
                world.getPlayers(),
                candidate -> mayBind(holder, candidate, game),
                candidate -> PlayerHitboxHistory.hitVolumes(holder, candidate, OraFistRules.TARGET_BOX_EXPANSION));
        if (SeekerDeviceHits.rayBlocks(holder, target, OraFistRules.RANGE, SeekerBreakSource.ORA_FIST)) {
            return true;
        }
        if (target == null) {
            return false;
        }
        // An accepted melee boundary: a counter (Close Quarters) answers here, before anything starts.
        // 已接受的近战边界：反制（近身格斗）在此应答，早于任何效果开始。
        if (SparkTraitsApi.shouldCancelMeleeAttack(holder, target, fist)) {
            return true;
        }
        Session session = new Session(holder.getUuid(), target.getUuid(), serverTicks);
        BY_HOLDER.put(session.holder, session);
        BY_TARGET.put(session.target, session);
        OraFistComponent.KEY.get(holder).set(OraFistComponent.Side.RUSHING);
        OraFistComponent.KEY.get(target).set(OraFistComponent.Side.BOUND);
        target.sendMessage(Text.translatable(OraFistRules.BOUND_KEY).formatted(Formatting.RED), true);
        hold(holder, target);
        showPunch(holder, target, session.punches);
        tellRush(holder, session);
        return true;
    }

    /**
     * The bind gate on the target: another living participant in the holder's world whom the faction core lets the
     * holder affect (action id = the death reason the kill will carry), not hidden or untouchable (the Rope's list:
     * Last Escape, Last Stand, swallowed, feigning, a Cat spectre, inside a Rift, in Raven Form, carried by the
     * Kidnapper, hanging on a noose), in no strangle and in no rush on either side. A time-frozen player passes.
     * 目标的绑定门槛：与持有者同一世界的另一名存活参与者，阵营核心允许持有者影响他（动作 id 即击杀将携带的死因），未被隐藏或不可
     * 触碰（与绳索相同的名单），不在任何勒杀中，也不在任何连打的任一方。被时停冻结的玩家可以通过。
     */
    private static boolean mayBind(ServerPlayerEntity holder, ServerPlayerEntity target, GameWorldComponent game) {
        return target != holder
                && target.getWorld() == holder.getWorld()
                && RopeTargeting.staysVictim(target)
                && !RopeStrangleHold.isHeld(target)
                && serverSide(target) == OraFistComponent.Side.NONE
                && SparkFactionApi.canAffectPlayer(holder, target, SparkDlcDeathReasons.ORA_FIST, game);
    }

    private static boolean rushPunch(ServerPlayerEntity holder, Session session) {
        ServerPlayerEntity target = holder.getServer().getPlayerManager().getPlayer(session.target);
        if (target == null || heldFist(holder).isEmpty()) {
            return false;
        }
        // Only the bound player counts, and only when the ray really hits him.
        // 只有被绑定的玩家才计数，而且射线必须确实命中他。
        ServerPlayerEntity hit = ControlExpertTaserTargeting.findTarget(holder, OraFistRules.RANGE, List.of(target),
                candidate -> true,
                candidate -> PlayerHitboxHistory.hitVolumes(holder, candidate, OraFistRules.TARGET_BOX_EXPANSION));
        if (hit == null) {
            return false;
        }
        switch (OraFistRules.punch(session.punches, serverTicks - session.lastPunchTick)) {
            case TOO_SOON -> {
                return false;
            }
            case COUNTED -> {
                session.punches++;
                session.lastPunchTick = serverTicks;
                showPunch(holder, target, session.punches);
                tellRush(holder, session);
            }
            case FINISHING -> {
                session.punches++;
                showPunch(holder, target, session.punches);
                // Let go first: the kill's own listeners must find no rush left to end.
                // 先松开：击杀自身的监听器不应再看到需要结束的连打。
                end(holder.getServer(), session);
                holder.getItemCooldownManager().set(SparkDlcItems.oraFist(), OraFistRules.KILL_COOLDOWN_TICKS);
                strike(holder, target);
            }
        }
        return true;
    }

    /**
     * Punch 20: one attack, outright in both damage modes (no part is aimed at, so it carries no pool damage and lands
     * as the kill), offered to every protection; nothing is pierced or ignored. A holder of the civilian side who
     * kills a player of the civilian side with it dies of {@code wathe:shot_innocent} ({@link InnocentKillPunishment},
     * StarRailExpress's 小脑 for its {@code bowen}).
     * 第 20 拳：一次攻击，在两种伤害模式下都是直接击杀（没有瞄准任何部位，因此不带血量池伤害，按击杀落下），交给所有防护应答；
     * 不穿透、不无视任何防护。平民一方的持有者用它杀死平民一方的玩家时，死于 {@code wathe:shot_innocent}
     * （{@link InnocentKillPunishment}，即 StarRailExpress 对其 {@code bowen} 的小脑）。
     */
    private static void strike(ServerPlayerEntity holder, ServerPlayerEntity target) {
        Attacks.strike(BodyHit
                        .of(target, holder.getDamageSources().playerAttack(holder), holder,
                                SparkDlcDeathReasons.ORA_FIST)
                        .onEachPart(new float[BodyPart.values().length])
                        .from(holder.getEyePos())
                        .outright()
                        .whenVictimDies(InnocentKillPunishment.before(holder, target))
                        .build(),
                () -> GameFunctions.killPlayer(target, true, holder, SparkDlcDeathReasons.ORA_FIST));
    }

    private static void tick(MinecraftServer server) {
        serverTicks++;
        if (BY_HOLDER.isEmpty()) {
            return;
        }
        for (Session session : List.copyOf(BY_HOLDER.values())) {
            ServerPlayerEntity holder = server.getPlayerManager().getPlayer(session.holder);
            ServerPlayerEntity target = server.getPlayerManager().getPlayer(session.target);
            if (holder == null || target == null || holder.getWorld() != target.getWorld()
                    || GameWorldComponent.KEY.get(holder.getWorld()).getGameStatus()
                    != GameWorldComponent.GameStatus.ACTIVE
                    || !RopeTargeting.isParticipant(holder) || !RopeTargeting.staysVictim(target)) {
                end(server, session);
                continue;
            }
            if (--session.ticksLeft <= 0) {
                end(server, session);
                holder.getItemCooldownManager().set(SparkDlcItems.oraFist(), OraFistRules.TIMEOUT_COOLDOWN_TICKS);
                holder.sendMessage(Text.translatable(OraFistRules.TIMEOUT_KEY).formatted(Formatting.GRAY), true);
                target.sendMessage(Text.translatable(OraFistRules.RELEASED_KEY).formatted(Formatting.GRAY), true);
                continue;
            }
            hold(holder, target);
            if (session.ticksLeft % OraFistRules.STATUS_INTERVAL_TICKS == 0) {
                tellRush(holder, session);
            }
        }
    }

    /**
     * Puts the bound player on his spot: 1.6 blocks in front of the holder along the holder's horizontal look, at the
     * holder's feet height. The way there is sampled from the holder outwards and stops before the first place the
     * bound player's box does not fit, so he is never pushed through a wall, and before the first place with no ground
     * under it ({@link #holdSpot}), so he is never hung over a drop (an open train door, a roof edge) to fall out of
     * the train unpunched. Sent as a teleport only when he is not already there (vanilla then ignores his movement
     * packets until his client confirms), with his own rotation, so his camera stays free.
     * 把被绑定的玩家放到他的位置：持有者水平视线前方 1.6 格、与持有者脚部同高。从持有者向外采样路径，在被绑定玩家的碰撞箱第一次
     * 放不下之前停住，因此绝不会把他推过墙；也在第一个脚下没有地面的位置之前停住（{@link #holdSpot}），因此绝不会把他悬在落差之上
     * （打开的车门、车顶边缘）、一拳未中就坠出列车。只有他不在该位置时才作为传送发送（原版随后会忽略他的移动包直到客户端确认），
     * 并带上他自己的朝向，所以他的视角保持自由。
     */
    private static void hold(ServerPlayerEntity holder, ServerPlayerEntity target) {
        Vec3d spot = holdSpot(holder, target);
        target.setVelocity(Vec3d.ZERO);
        target.fallDistance = 0.0F;
        if (target.squaredDistanceTo(spot) > OraFistRules.HOLD_TOLERANCE_SQUARED) {
            if (target.hasVehicle()) {
                target.stopRiding();
            }
            target.networkHandler.requestTeleport(spot.x, spot.y, spot.z, target.getYaw(), target.getPitch(),
                    PositionFlag.ROT);
        }
    }

    /**
     * The hold spot: the farthest sampled step in front of the holder, up to {@code HOLD_DISTANCE}, that the bound
     * player's box fits in and that has ground support, i.e. some block collision within
     * {@code HOLD_SUPPORT_DEPTH} blocks under the box. The walk stops at the first step that fails either test. With
     * no step passing (a wall at once, a drop at once, or a holder who is himself in the air with nothing under the
     * steps) it is the holder's own position: the bound player then hangs where the holder is, never beyond him.
     * 固定位置：持有者前方（至多 {@code HOLD_DISTANCE}）最远的那个采样步，被绑定玩家的碰撞箱放得下，并且脚下有支撑，即碰撞箱下方
     * {@code HOLD_SUPPORT_DEPTH} 格之内存在方块碰撞。遇到第一个不满足任一条件的采样步即停止。没有任何一步满足时（紧贴墙、紧邻落差，
     * 或持有者自己身在空中、各步之下空无一物）取持有者自己的位置：被绑定的玩家就悬在持有者所在之处，绝不会越过他。
     */
    static Vec3d holdSpot(ServerPlayerEntity holder, ServerPlayerEntity target) {
        double yaw = Math.toRadians(holder.getYaw());
        Vec3d forward = new Vec3d(-Math.sin(yaw), 0.0D, Math.cos(yaw));
        Vec3d origin = holder.getPos();
        Box box = target.getBoundingBox().offset(origin.subtract(target.getPos()));
        Vec3d spot = origin;
        for (int step = 1; step <= OraFistRules.HOLD_STEPS; step++) {
            Vec3d offset = forward.multiply(OraFistRules.HOLD_DISTANCE * step / OraFistRules.HOLD_STEPS);
            Box there = box.offset(offset).contract(1.0E-4D);
            // Blocks only: players are solid to each other here, and the holder's own body must not count as a wall.
            // 只看方块：这里玩家之间互为实体碰撞，持有者自己的身体不能算作墙。
            if (holder.getWorld().getBlockCollisions(target, there).iterator().hasNext()) {
                break;
            }
            // No ground under this step: the last supported step is the spot. / 这一步脚下没有地面：最后一个有支撑的采样步即为位置。
            Box under = new Box(there.minX, there.minY - OraFistRules.HOLD_SUPPORT_DEPTH, there.minZ,
                    there.maxX, there.minY, there.maxZ);
            if (!holder.getWorld().getBlockCollisions(target, under).iterator().hasNext()) {
                break;
            }
            spot = origin.add(offset);
        }
        return spot;
    }

    private static void end(MinecraftServer server, Session session) {
        BY_HOLDER.remove(session.holder, session);
        BY_TARGET.remove(session.target, session);
        clearSide(server.getPlayerManager().getPlayer(session.holder));
        clearSide(server.getPlayerManager().getPlayer(session.target));
    }

    private static void clearSide(@Nullable ServerPlayerEntity player) {
        if (player != null) {
            OraFistComponent.KEY.get(player).set(serverSide(player));
        }
    }

    /** Ends whatever rush {@code player} is in, on either side, without a cooldown. / 结束 {@code player} 所在的连打（任一方），不进入冷却。 */
    private static void release(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        MinecraftServer server = player.getServer();
        Session asHolder = BY_HOLDER.get(player.getUuid());
        if (asHolder != null) {
            end(server, asHolder);
        }
        Session asTarget = BY_TARGET.get(player.getUuid());
        if (asTarget != null) {
            end(server, asTarget);
        }
        // The player object itself may no longer be the one the player manager knows (a disconnect).
        // 玩家对象本身可能已不是玩家管理器所知的那个（断线）。
        OraFistComponent.KEY.get(player).set(OraFistComponent.Side.NONE);
    }

    private static void releaseAll(MinecraftServer server) {
        for (Session session : List.copyOf(BY_HOLDER.values())) {
            end(server, session);
        }
    }

    private static ItemStack heldFist(ServerPlayerEntity holder) {
        if (holder.getMainHandStack().isOf(SparkDlcItems.oraFist())) {
            return holder.getMainHandStack();
        }
        return holder.getOffHandStack().isOf(SparkDlcItems.oraFist()) ? holder.getOffHandStack() : ItemStack.EMPTY;
    }

    private static void tellRush(ServerPlayerEntity holder, Session session) {
        holder.sendMessage(Text.translatable(OraFistRules.RUSH_KEY, session.punches, OraFistRules.PUNCHES_TO_KILL,
                OraFistRules.secondsLeft(session.ticksLeft)).formatted(Formatting.GOLD), true);
    }

    /**
     * What one punch shows (StarRailExpress's numbers): the hurt flash without damage, the swing of alternating hands,
     * crit, enchanted-hit and gold dust particles and one flash at 55 % of the bound player's height, two hit sounds.
     * 一拳的表现（残月的数值）：无伤害的受击闪红、左右手交替挥动、在被绑定玩家 55% 身高处的暴击、附魔命中与金色粉尘粒子和一次闪光，
     * 两个命中音效。
     */
    private static void showPunch(ServerPlayerEntity holder, ServerPlayerEntity target, int punch) {
        ServerWorld world = holder.getServerWorld();
        BodyHurt.showSwing(target, holder);
        holder.swingHand(punch % 2 == 1 ? Hand.MAIN_HAND : Hand.OFF_HAND, true);
        double x = target.getX();
        double y = target.getY() + target.getHeight() * 0.55D;
        double z = target.getZ();
        world.spawnParticles(ParticleTypes.CRIT, x, y, z, 8, 0.25D, 0.3D, 0.25D, 0.35D);
        world.spawnParticles(ParticleTypes.ENCHANTED_HIT, x, y, z, 6, 0.25D, 0.3D, 0.25D, 0.25D);
        world.spawnParticles(new DustParticleEffect(GOLD, 1.15F), x, y, z, 10, 0.3D, 0.35D, 0.3D, 0.0D);
        world.spawnParticles(ParticleTypes.FLASH, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        world.playSound(null, x, y, z, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.PLAYERS, 0.9F,
                0.85F + world.getRandom().nextFloat() * 0.5F);
        world.playSound(null, x, y, z, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 0.55F,
                1.1F + world.getRandom().nextFloat() * 0.3F);
    }
}
