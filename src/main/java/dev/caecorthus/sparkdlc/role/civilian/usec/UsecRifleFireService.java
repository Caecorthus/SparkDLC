package dev.caecorthus.sparkdlc.role.civilian.usec;

import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.RangedSmokeCarve;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.civilian.usec.net.FireUsecRifleC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.usec.net.UsecBulletImpactsS2CPacket;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperControlComponent;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.Scheduler;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * Server-authoritative USEC rifle fire (WP3). The client sends only {@code sparkdlc:fire_usec_rifle} with its
 * click-time aim, trusted for direction only (Death Ray rule); this service re-checks everything in the fixed order of
 * {@link UsecFireRules#decide}, cycles the bolt, plays the shot, traces the bullet ({@link UsecTracer}) and resolves
 * nearest-wins along the whole path: a Magician puppet, then a Seeker device, then the lag-compensated player. Use never
 * checks the role (owner rule 2026-10-04, {@link OffMatchUse}): a living participant of an ACTIVE round fires a match
 * shot, a dead one nothing, anyone else a presentation shot (sound, particles and cracks; no kill, device break or
 * replay line). Fabric runs play-payload receivers on the server thread, behind the stun, Seeker-session and Rift-session
 * payload guards, so no extra hand-off is needed.
 * 服务端权威的 USEC 步枪开火（WP3）。客户端只发送带点击瞬间朝向的 {@code sparkdlc:fire_usec_rifle}，朝向只被信任于方向
 * （死亡射线规则）；本服务按 {@link UsecFireRules#decide} 的固定顺序复核一切、拉栓、播放枪声、追踪子弹（{@link UsecTracer}），
 * 并沿整条路径结算最近者命中：依次为魔术师皮套、搜寻者设备、延迟补偿后的玩家。使用从不检查职业（所有者规则 2026-10-04，
 * {@link OffMatchUse}）：ACTIVE 对局中存活的参与者打出对局射击，已死亡的参与者无法开火，其他人打出表现射击（声音、粒子与裂痕；
 * 不击杀、不打坏设备、不记录回放）。Fabric 在服务端线程上执行游戏数据包接收器，位于眩晕、搜寻者会话与裂隙门会话拦截之后，
 * 因此无需额外切换线程。
 */
public final class UsecRifleFireService {
    /** Shared straight shot with a fixed block budget and the same collision rules as AP.
     * Returns the player it hits, if any. / 共用穿甲弹方块碰撞判定的直线射击，使用固定可穿透方块数；返回被命中的玩家（若有）。 */
    public static @org.jetbrains.annotations.Nullable ServerPlayerEntity fireStraightShot(ServerPlayerEntity shooter,
                                                                          double range, int blockBudget,
                                                                          SeekerBreakSource deviceSource) {
        Vec3d aim = UsecFireRules.aimDirection(false, 0, 0, shooter.getYaw(), shooter.getPitch());
        UsecTracer.Trace trace = UsecTracer.traceStraight(shooter.getEyePos(), aim,
                range, blockBudget, new UsecTracerWorldProbe(shooter.getServerWorld(), shooter));
        var hit = UsecShotTargets.withSleeperOnBed(shooter, trace, UsecShotTargets.nearestPlayer(shooter, trace.path()));
        // A Seeker device met first takes the shot, behind a pierced block too.
        // 先碰到的搜寻者设备吃下这一枪，位于被穿透方块之后时亦然。
        List<Vec3d> points = trace.path().points();
        if (points.size() > 1 && SeekerDeviceHits.breakOnLine(shooter, points.getFirst(), points.getLast(),
                hit == null ? Double.POSITIVE_INFINITY : hit.distance() * hit.distance(), deviceSource) != null) {
            return null;
        }
        return hit == null ? null : hit.player();
    }

    static final String CHAMBER_EMPTY_KEY = "message.sparkdlc.usec.chamber_empty";
    /** Muzzle point ahead of the eye. / 枪口点在眼前的距离。 */
    private static final double MUZZLE_OFFSET = 1.0;
    private static boolean registered;

    private UsecRifleFireService() {
    }

    /** Called once from {@link UsecFeatureService#register()}. / 由 {@link UsecFeatureService#register()} 调用一次。 */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerPlayNetworking.registerGlobalReceiver(FireUsecRifleC2SPacket.ID,
                (payload, context) -> fire(context.player(), payload));
        UsecReplay.register();
    }

    public static void fire(ServerPlayerEntity player, FireUsecRifleC2SPacket payload) {
        if (player == null || payload == null) {
            return;
        }
        OffMatchUse.Mode mode = OffMatchUse.mode(player);
        ItemStack rifle = player.getMainHandStack();
        boolean holding = rifle.getItem() instanceof UsecRifleItem;
        UsecRifleState state = holding ? UsecRifleState.read(rifle) : UsecRifleState.EMPTY;
        UsecFireRules.Decision decision = UsecFireRules.decide(new UsecFireRules.Facts(
                mode,
                holding,
                player.isSpectator(),
                // Owner 2026-11-20 ("都行", after "检查一下吧"): the Engineer capture stun (with the Jester Moment freeze, which
                // shares its component) and the Taotie head daze hold the shooter like the Control Expert stun.
                // 所有者 2026-11-20（「检查一下吧」之后的「都行」）：工程师捕捉定身（连同共用其组件的小丑时刻定身）与饕餮头颅眩晕
                // 与控场专家眩晕一样让射手无法开火。
                ControlExpertStun.isStunned(player)
                        || EngineerStunnedPlayerComponent.KEY.get(player).isStunned()
                        || TaotieHeadDaze.isDazed(player),
                SeekerRemoteSessionService.isLocked(player),
                isKidnapped(player),
                WraithStateService.isActive(player),
                holding && SparkTraitsApi.blocksWeaponAction(player, rifle),
                holding && player.getItemCooldownManager().isCoolingDown(rifle.getItem()),
                state.chamber() != null));
        switch (decision) {
            case FIRE -> shoot(player, rifle, state, payload, mode);
            case EMPTY_CHAMBER -> dryClick(player);
            default -> {
            }
        }
    }

    /**
     * One shot. The bolt cycles first (round consumed, the magazine's top round chambered, bolt cooldown, stack
     * written), so nothing later (a kill, a punishment) can undo or repeat it.
     * 一次射击。先完成拉栓循环（消耗子弹、弹匣顶部子弹上膛、拉栓冷却、写回物品），之后的任何事（击杀、惩罚）都无法撤销或重复它。
     */
    private static void shoot(ServerPlayerEntity player, ItemStack rifle, UsecRifleState state,
                              FireUsecRifleC2SPacket payload, OffMatchUse.Mode mode) {
        UsecFireRules.Cycle cycle = UsecFireRules.cycle(state);
        if (cycle == null) {
            return;
        }
        UsecRifleState.write(rifle, cycle.next());
        UsecCooldowns.bolt(player);

        ServerWorld world = player.getServerWorld();
        Vec3d eye = player.getEyePos();
        Vec3d direction = UsecFireRules.aimDirection(payload.hasAim(), payload.yaw(), payload.pitch(),
                player.getYaw(), player.getPitch());
        playShot(world, player, state.suppressor());
        spawnMuzzle(world, eye, direction, state.suppressor());
        if (cycle.chambered()) {
            scheduleBoltSound(player, world, rifle, cycle.next(), mode);
        }

        UsecTracer.Trace trace = UsecTracer.trace(eye, direction, cycle.fired(),
                SparkTraitsApi.getMarksmanRangeMultiplier(player), new UsecTracerWorldProbe(world, player));
        double stop = trace.path().length();
        if (mode == OffMatchUse.Mode.MATCH) {
            stop = resolveMatchHit(player, rifle, cycle.fired(), trace);
            // A placed reality anchor on the path up to where the bullet stopped breaks; it never stops the bullet
            // (owner 2026-12-04). / 子弹停下之前路径上已放置的现实稳定锚被打掉；它从不挡住子弹（所有者 2026-12-04）。
            RealityAnchorHits.destroyAlongPath(world, trace.path().pointsUpTo(stop));
        }
        RangedSmokeCarve.path(world, trace.path().pointsUpTo(stop)); // BEAR: bullet tunnel / 弹道通道
        List<UsecImpactRules.Impact> impacts = UsecImpactRules.impacts(eye, trace, stop);
        spawnDebris(world, impacts);
        sendImpacts(world, impacts);
    }

    /**
     * Nearest wins along the path, one measure for all: a puppet strictly nearer than the player and every breakable
     * device ends; else a device strictly nearer than the player breaks; else the player is hit. The player is the box
     * pick or, when nearer, a sleeper hit through the first block the round met being its bed ({@link UsecShotBeds}).
     * Records the fire line (before the kill, like Wathe's gun) and returns the path distance where the bullet stopped.
     * 沿路径最近者命中，所有对象同一量法：严格近于玩家及所有可打坏设备的皮套被结束；否则严格近于玩家的设备被打坏；否则命中玩家。
     * 玩家为箱体选取，或在更近时为经由子弹遇到的第一个方块（其床）命中的睡觉玩家（{@link UsecShotBeds}）。记录开火行（与 Wathe
     * 枪械一样在击杀之前），并返回子弹停下处的路径距离。
     */
    private static double resolveMatchHit(ServerPlayerEntity player, ItemStack rifle, UsecAmmoType ammo,
                                          UsecTracer.Trace trace) {
        UsecShotPath path = trace.path();
        // Revolver parity: a sleeper whose bed the round met first competes with the box pick (UsecShotBeds).
        // 与左轮一致：子弹最先遇到其床的睡觉玩家与箱体选取一同比较（UsecShotBeds）。
        UsecShotTargets.PlayerHit hit = UsecShotTargets.withSleeperOnBed(player, trace,
                UsecShotTargets.nearestPlayer(player, path));
        double reach = hit == null ? path.length() : Math.min(hit.distance(), path.length());
        // Raven Form seam: a crow the path enters strictly before the player becomes the nearest target; the puppet and
        // device steps then compete with its distance, and the USEC kill and punishment below run on its owner.
        // 化鸦接缝：路径严格早于玩家进入的乌鸦成为最近目标；皮套与设备步骤随后与其距离比较，下方 USEC 的击杀与惩罚作用于其主人。
        BlackRavenCrowHits.PathHit crow = BlackRavenCrowHits.onUsecRifleFired(player, path.points(), reach,
                UsecRules.HIT_MARGIN);
        if (crow != null) {
            reach = crow.distance();
        }
        double stop = reach;
        ServerPlayerEntity victim = null;
        Double victimDistance = null;
        // A crow's owner is killed outright, also in health mode (the knife's precedent for a stand-in).
        // 乌鸦的主人被直接击杀，血量模式下亦然（小刀对替身的先例）。
        boolean outright = false;
        double puppetEnd = MagicianPuppetHits.onUsecRifleFired(player, rifle, path.points(), reach);
        if (puppetEnd < reach) {
            stop = puppetEnd;
        } else {
            double deviceEnd = SeekerDeviceHits.onUsecRifleFired(player, path.points(), reach);
            if (deviceEnd < reach) {
                stop = deviceEnd;
            } else if (crow != null) {
                victim = BlackRavenCrowTargets.substitute(crow.target());
                victimDistance = crow.distance();
                outright = true;
            } else if (hit != null) {
                victim = hit.player();
                victimDistance = hit.distance();
            }
        }
        GameRecordManager.recordItemUse(player, UsecReplay.RECORD_ID, victim,
                UsecReplay.fireData(ammo, penetratedBefore(trace, stop), victimDistance, isScoped(player)));
        if (victim != null) {
            UsecFirePunishment.killAndPunish(player, victim, ammo, path, victimDistance, outright);
        }
        return stop;
    }

    /** The server-owned scope flag ({@link UsecScopeService}) at fire time. / 开火时服务端持有的开镜标记。 */
    private static boolean isScoped(ServerPlayerEntity player) {
        return UsecPlayerComponent.KEY.get(player).isScoped();
    }

    private static int penetratedBefore(UsecTracer.Trace trace, double stop) {
        int count = 0;
        for (UsecTracer.Penetration penetration : trace.penetrations()) {
            if (penetration.distance() < stop) {
                count++;
            }
        }
        return count;
    }

    /**
     * The public shot: loud, or the suppressed sound at its own volume and pitch. Public so every nearby player,
     * the Blind included, perceives it (the Blind range factors key on the sound id).
     * 公开枪声：响亮枪声，或以消音器自身音量与音调播放的消音枪声。公开播放，附近所有玩家（包括盲人）都能感知（盲人距离系数按声音 id 区分）。
     */
    private static void playShot(ServerWorld world, ServerPlayerEntity player, boolean suppressed) {
        SoundEvent sound = suppressed ? SparkDlcSounds.USEC_RIFLE_SHOOT_SUPPRESSED : SparkDlcSounds.USEC_RIFLE_SHOOT;
        float volume = suppressed ? UsecRules.SUPPRESSED_SHOT_VOLUME : UsecRules.SHOT_VOLUME;
        float pitch = suppressed ? UsecRules.SUPPRESSED_PITCH
                : 1.0F + (player.getRandom().nextFloat() * 2.0F - 1.0F) * UsecFireRules.SHOT_PITCH_SPREAD;
        world.playSound(null, player.getX(), player.getEyeY(), player.getZ(), sound, SoundCategory.PLAYERS, volume,
                pitch);
    }

    /** Smoke always; the flame flash only without a suppressor. / 总有烟雾；只有未装消音器时才有火光。 */
    private static void spawnMuzzle(ServerWorld world, Vec3d eye, Vec3d direction, boolean suppressed) {
        Vec3d muzzle = eye.add(direction.multiply(MUZZLE_OFFSET));
        world.spawnParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, suppressed ? 2 : 5,
                0.04, 0.04, 0.04, 0.01);
        if (!suppressed) {
            world.spawnParticles(ParticleTypes.SMALL_FLAME, muzzle.x, muzzle.y, muzzle.z, 3, 0.03, 0.03, 0.03, 0.02);
        }
    }

    /**
     * The bolt cycles audibly about half a second later when a round was chambered, only if nothing changed since the
     * shot ({@link UsecFireRules#boltSoundDue}): the shooter is still online in that world and not a spectator, still
     * holds that very rifle stack in the main hand with the post-shot state (so an UNLOAD_CHAMBER or any other
     * attachment action in between, which plays its own bolt, never adds a second one), and the round context is the
     * same (the use mode and Wathe's game status).
     * 有子弹上膛时约半秒后播放拉栓声，但仅当射击后一切未变（{@link UsecFireRules#boltSoundDue}）：射手仍在线、仍在该世界且
     * 不是旁观者；主手仍是同一把步枪物品堆且保持射击后的状态（因此期间的退膛或其他配件操作会自行播放拉栓声，绝不会多出第二次）；
     * 对局情境相同（使用模式与 Wathe 游戏状态）。
     */
    private static void scheduleBoltSound(ServerPlayerEntity player, ServerWorld world, ItemStack rifle,
                                          UsecRifleState expected, OffMatchUse.Mode mode) {
        GameWorldComponent.GameStatus status = GameWorldComponent.KEY.get(world).getGameStatus();
        Scheduler.schedule(() -> {
            boolean online = !player.isRemoved() && !player.isDisconnected() && player.getServerWorld() == world
                    && !player.isSpectator();
            ItemStack held = online ? player.getMainHandStack() : ItemStack.EMPTY;
            if (!UsecFireRules.boltSoundDue(online, held == rifle,
                    held == rifle && UsecRifleState.read(held).equals(expected),
                    mode, online ? OffMatchUse.mode(player) : null,
                    status, GameWorldComponent.KEY.get(world).getGameStatus())) {
                return;
            }
            world.playSound(null, player.getX(), player.getEyeY(), player.getZ(), SparkDlcSounds.USEC_RIFLE_BOLT,
                    SoundCategory.PLAYERS, 1.0F, 1.0F);
        }, UsecFireRules.BOLT_SOUND_DELAY_TICKS);
    }

    /** Block debris at every entry (and exit) point, in presentation shots too. / 每个入口（与出口）处的方块碎屑，表现射击同样生成。 */
    private static void spawnDebris(ServerWorld world, List<UsecImpactRules.Impact> impacts) {
        for (UsecImpactRules.Impact impact : impacts) {
            BlockState state = world.getBlockState(impact.pos());
            if (state.isAir()) {
                continue;
            }
            BlockStateParticleEffect debris = new BlockStateParticleEffect(ParticleTypes.BLOCK, state);
            Vec3d point = impact.point();
            world.spawnParticles(debris, point.x, point.y, point.z, 10, 0.08, 0.08, 0.08, 0.15);
            Vec3d exit = impact.exit();
            if (exit != null) {
                world.spawnParticles(debris, exit.x, exit.y, exit.z, 6, 0.08, 0.08, 0.08, 0.15);
            }
        }
    }

    /**
     * One {@code usec_bullet_impacts} packet to every player within {@link UsecImpactRules#RECIPIENT_RADIUS} of any
     * impact; the client draws the cracks and never changes a block.
     * 向距任一命中点 {@link UsecImpactRules#RECIPIENT_RADIUS} 以内的每名玩家发送一个 {@code usec_bullet_impacts} 包；客户端绘制裂痕，
     * 从不改动方块。
     */
    private static void sendImpacts(ServerWorld world, List<UsecImpactRules.Impact> impacts) {
        if (impacts.isEmpty()) {
            return;
        }
        UsecBulletImpactsS2CPacket packet = new UsecBulletImpactsS2CPacket(
                impacts.stream().map(UsecImpactRules.Impact::toPacket).toList());
        for (ServerPlayerEntity recipient : world.getPlayers()) {
            if (UsecImpactRules.isRecipient(recipient.getPos(), impacts)
                    && ServerPlayNetworking.canSend(recipient, UsecBulletImpactsS2CPacket.ID)) {
                ServerPlayNetworking.send(recipient, packet);
            }
        }
    }

    /** Empty chamber: a dry click only the shooter hears, plus an action-bar hint. / 空膛：仅射手可闻的空响与动作栏提示。 */
    private static void dryClick(ServerPlayerEntity player) {
        player.playSoundToPlayer(SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.PLAYERS, 0.8F, 1.4F);
        player.sendMessage(Text.translatable(CHAMBER_EMPTY_KEY).withColor(UsecRules.COLOR), true);
    }

    private static boolean isKidnapped(ServerPlayerEntity player) {
        return KidnapperControlComponent.KEY.get(player).isControlled();
    }
}
