package dev.caecorthus.sparkdlc.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesShieldLayersCompat;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.mixin.role.neutral.pathogen.InfectedPlayerComponentAccessor;
import dev.caecorthus.sparkdlc.role.killer.blackraven.BlackRavenSettlement;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.pathogen.InfectedPlayerComponent;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Pathogen Moment (病原时刻, owner 2026-12-13), once per round and world-wide. Every
 * {@link PathogenRules#MOMENT_CHECK_INTERVAL_TICKS} ticks of an ACTIVE round with a living Pathogen it counts, over the
 * round's living non-Pathogens (a player swallowed by the Taotie counts as alive, as in NoellesRoles' Pathogen win; the
 * Black Raven never counts, as in that win), how many are infected and how many carry the shop Virus, and starts the
 * moment when {@link PathogenRules#momentStarts} says so: a title, subtitle and chat line to everyone and a replay line.
 * For the rest of the round every living Pathogen, original or converted, and one that becomes a Pathogen later, keeps
 * an infinite Speed II (given again whenever it is gone) and gets one round-long whiskey shield layer once. During the
 * moment the ability key ({@link #useMomentAbility}, called by {@code NoellesPathogenAbilityMixin} right before
 * NoellesRoles' own infect branch) first gives the shop Virus to the nearest player within 3 blocks in sight who does
 * not carry it, and only with no such player in range detonates the nearest carrier (owner 2026-12-14); with nobody
 * for either, NoellesRoles' infect runs as before. Every use costs a fixed 6 s. Whatever the ability gives is silent,
 * in and out of the moment ({@link #infectWithoutDelayedNotice}). The progress is synced to Pathogens for their corner
 * HUD. The win itself is every other living player carrying the Virus ({@link #countsTowardWin}).
 * 病原时刻（所有者 2026-12-13），每局一次，作用于整个世界。在有存活病原体的 ACTIVE 对局中，每
 * {@link PathogenRules#MOMENT_CHECK_INTERVAL_TICKS} 刻统计本局存活的非病原体（被饕餮吞下的玩家算存活，与 NoellesRoles 的病原体
 * 胜利相同；黑羽鸦从不计入，也与该胜利相同）中被感染的人数与携带商店病毒的人数，{@link PathogenRules#momentStarts} 成立时开始
 * 时刻：向所有人发送标题、副标题与聊天提示，并写入回放。本局剩余时间里每名存活病原体（原生或转化，包括之后才成为病原体的）
 * 保持无限时长的速度 II（消失时重新给予），并获得一次一层整局有效的威士忌护盾。时刻中技能键（{@link #useMomentAbility}，由
 * {@code NoellesPathogenAbilityMixin} 在 NoellesRoles 自身的感染分支之前调用）先让 3 格内视线中最近的一名未携带病毒的玩家带上商店
 * 病毒，范围内没有这样的玩家时才引爆最近的带毒者（所有者 2026-12-14）；两者都没有时照常执行 NoellesRoles 的感染。每次使用都固定
 * 冷却 6 秒。技能给出的一切无论是否处于时刻都是无声的（{@link #infectWithoutDelayedNotice}）。进度同步给病原体，供其右下角 HUD
 * 显示。胜利本身是其他存活玩家全部携带病毒（{@link #countsTowardWin}）。
 */
public final class PathogenMomentService {
    public static final Identifier MOMENT_START_EVENT = SparkDLC.id("pathogen_moment_start");
    public static final Identifier DETONATED_EVENT = SparkDLC.id("pathogen_detonated");
    /** A full progress resync this often, so a Pathogen made mid-round learns it. / 完整进度重同步间隔，使局中新出现的病原体获知进度。 */
    private static final int RESYNC_INTERVAL_TICKS = 40;
    private static boolean registered;

    private PathogenMomentService() {
    }

    static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_WORLD_TICK.register(PathogenMomentService::tick);
    }

    /** Server tick: the check, the progress sync and the buffs. / 服务端刻：判定、进度同步与增益。 */
    static void tick(ServerWorld world) {
        long time = world.getTime();
        if (time % PathogenRules.MOMENT_CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        PathogenMomentWorldComponent moment = PathogenMomentWorldComponent.KEY.get(world);
        List<ServerPlayerEntity> pathogens = livingPathogens(world, game);
        if (moment.isActive()) {
            applyBuffs(world, moment, pathogens);
            if (time % RESYNC_INTERVAL_TICKS == 0) {
                moment.sync();
            }
            return;
        }
        if (pathogens.isEmpty()) {
            return;
        }
        int quota = PathogenRules.momentQuota(game.getAllPlayers().size());
        int alive = 0;
        int infected = 0;
        int carriers = 0;
        for (UUID id : game.getAllPlayers()) {
            PlayerEntity player = world.getPlayerByUuid(id);
            if (player == null || PathogenVisibility.isPathogen(player)
                    || !BlackRavenSettlement.countsAsAlive(GameFunctions.isPlayerPlayingAndAlive(player), player)) {
                continue;
            }
            alive++;
            if (InfectedPlayerComponent.KEY.get(player).isInfected()) {
                infected++;
            }
            if (VirusCarrierComponent.isCarrier(player)) {
                carriers++;
            }
        }
        boolean changed = moment.setProgress(infected, PathogenRules.momentInfectionGoal(alive, quota), carriers, quota);
        if (PathogenRules.momentStarts(alive, infected, carriers, quota)) {
            start(world, moment, pathogens, alive, infected, carriers, quota);
        } else if (changed || time % RESYNC_INTERVAL_TICKS == 0) {
            moment.sync();
        }
    }

    private static List<ServerPlayerEntity> livingPathogens(ServerWorld world, GameWorldComponent game) {
        List<ServerPlayerEntity> pathogens = new ArrayList<>();
        for (UUID id : game.getAllWithRole(Noellesroles.PATHOGEN)) {
            if (world.getPlayerByUuid(id) instanceof ServerPlayerEntity pathogen
                    && GameFunctions.isPlayerPlayingAndAlive(pathogen)) {
                pathogens.add(pathogen);
            }
        }
        return pathogens;
    }

    private static void start(ServerWorld world, PathogenMomentWorldComponent moment,
                              List<ServerPlayerEntity> pathogens, int alive, int infected, int carriers, int quota) {
        moment.start();
        NbtCompound extra = new NbtCompound();
        extra.putInt("alive", alive);
        extra.putInt("infected", infected);
        extra.putInt("carriers", carriers);
        extra.putInt("quota", quota);
        GameRecordManager.recordGlobalEvent(world, MOMENT_START_EVENT, pathogens.get(0), extra);
        // Announced like NoellesRoles' Taotie Moment: title, subtitle and a chat line for everyone in the world.
        // 与 NoellesRoles 的饕餮时刻一样宣告：向世界中所有人发送标题、副标题与一条聊天提示。
        for (ServerPlayerEntity player : world.getPlayers()) {
            player.networkHandler.sendPacket(new TitleFadeS2CPacket(10, 100, 10));
            player.networkHandler.sendPacket(new SubtitleS2CPacket(
                    Text.translatable("subtitle.sparkdlc.pathogen_moment").formatted(Formatting.GREEN)));
            player.networkHandler.sendPacket(new TitleS2CPacket(
                    Text.translatable("title.sparkdlc.pathogen_moment").formatted(Formatting.DARK_GREEN,
                            Formatting.BOLD)));
            player.sendMessage(Text.translatable("message.sparkdlc.pathogen.moment_started")
                    .formatted(Formatting.DARK_GREEN), false);
        }
        applyBuffs(world, moment, pathogens);
    }

    /**
     * Speed II for as long as the moment lasts, given again when it is gone, and the shield layer once per player; a
     * player who stopped being a living Pathogen loses the moment's Speed.
     * 时刻期间的速度 II（消失时重新给予）以及每人一次的护盾层；不再是存活病原体的玩家失去时刻给予的速度。
     */
    private static void applyBuffs(ServerWorld world, PathogenMomentWorldComponent moment,
                                   List<ServerPlayerEntity> pathogens) {
        for (ServerPlayerEntity pathogen : pathogens) {
            StatusEffectInstance speed = pathogen.getStatusEffect(StatusEffects.SPEED);
            if (speed == null || speed.getAmplifier() < PathogenRules.MOMENT_SPEED_AMPLIFIER
                    || speed.getAmplifier() == PathogenRules.MOMENT_SPEED_AMPLIFIER && !speed.isInfinite()) {
                pathogen.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, StatusEffectInstance.INFINITE,
                        PathogenRules.MOMENT_SPEED_AMPLIFIER, false, false, true));
            }
            moment.markSped(pathogen.getUuid());
            if (moment.markShielded(pathogen.getUuid())) {
                NoellesShieldLayersCompat.addRoundLongWhiskeyLayers(pathogen, PathogenRules.MOMENT_SHIELD_LAYERS);
            }
        }
        for (UUID id : moment.sped()) {
            PlayerEntity player = world.getPlayerByUuid(id);
            if (player != null && !pathogens.contains(player)) {
                removeMomentSpeed(player);
            }
        }
    }

    private static void removeMomentSpeed(PlayerEntity player) {
        StatusEffectInstance speed = player.getStatusEffect(StatusEffects.SPEED);
        if (speed != null && speed.isInfinite() && speed.getAmplifier() == PathogenRules.MOMENT_SPEED_AMPLIFIER) {
            player.removeStatusEffect(StatusEffects.SPEED);
        }
    }

    /** Round start and end: the moment's Speed is taken back and the moment cleared. / 开局与局末：收回时刻速度并清除时刻。 */
    static void clearWorld(ServerWorld world) {
        PathogenMomentWorldComponent moment = PathogenMomentWorldComponent.KEY.get(world);
        for (UUID id : moment.sped()) {
            PlayerEntity player = world.getPlayerByUuid(id);
            if (player != null) {
                removeMomentSpeed(player);
            }
        }
        moment.clear();
    }

    /**
     * Called by the ability receiver right before NoellesRoles' Pathogen branch, with NoellesRoles' own gates (the
     * Pathogen role through {@code isRole}, no cooldown, playing and alive, not swallowed). In the moment it acts on the
     * player {@link PathogenRules#pickMomentTarget} names (within 3 blocks, in sight): one without the Virus gets it,
     * silently, as the Virus item would give it (a carrier, counted as infected, recorded as a Virus use); else a carrier
     * is detonated. Either way the fixed 6 s cooldown starts first, so NoellesRoles' branch then sees a cooldown and does
     * nothing; with nobody to act on it does nothing, and NoellesRoles infects as before.
     * 由技能接收器在 NoellesRoles 的病原体分支之前调用，沿用 NoellesRoles 自身的门槛（经 {@code isRole} 判定为病原体、无冷却、参与
     * 对局且存活、未被吞下）。时刻中它作用于 {@link PathogenRules#pickMomentTarget} 指定的玩家（3 格内、视线中）：未携带病毒者无声地
     * 带上病毒，效果与病毒物品相同（成为带毒者、视为已感染、记为一次病毒使用）；否则引爆一名带毒者。两种情况都先开始固定 6 秒冷却，
     * 于是 NoellesRoles 的分支看到冷却后不做任何事；没有可作用的人时它什么也不做，由 NoellesRoles 照常感染。
     */
    public static void useMomentAbility(ServerPlayerEntity pathogen) {
        ServerWorld world = pathogen.getServerWorld();
        if (!PathogenMomentWorldComponent.isActive(world)) {
            return;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        AbilityPlayerComponent ability = AbilityPlayerComponent.KEY.get(pathogen);
        if (!game.isRole(pathogen, Noellesroles.PATHOGEN) || ability.cooldown > 0
                || !GameFunctions.isPlayerPlayingAndAlive(pathogen)
                || SwallowedPlayerComponent.isPlayerSwallowed(pathogen)) {
            return;
        }
        PathogenRules.MomentTarget pick = momentTarget(world, game, pathogen);
        if (pick == null || !(world.getPlayerByUuid(pick.id()) instanceof ServerPlayerEntity target)) {
            return;
        }
        ability.setCooldown(PathogenRules.MOMENT_COOLDOWN_TICKS);
        switch (pick.action()) {
            case GIVE_VIRUS -> VirusService.giveSilently(pathogen, target);
            case DETONATE -> detonate(world, pathogen, target);
        }
    }

    /**
     * Everyone the key can reach, each marked as a carrier or not; the same eligibility for both: living, not a
     * Pathogen, not swallowed, not vetoed for direct skills.
     * 技能键够得到的每个人，各自标明是否带毒；两类的合格条件相同：存活、不是病原体、未被吞下、未被直接技能选择否决。
     */
    private static @Nullable PathogenRules.MomentTarget momentTarget(ServerWorld world, GameWorldComponent game,
                                                                    ServerPlayerEntity pathogen) {
        double rangeSquared = PathogenRules.ABILITY_RANGE * PathogenRules.ABILITY_RANGE;
        List<PathogenRules.MomentCandidate> candidates = new ArrayList<>();
        for (UUID id : game.getAllPlayers()) {
            if (!(world.getPlayerByUuid(id) instanceof ServerPlayerEntity other) || other == pathogen) {
                continue;
            }
            double distanceSquared = pathogen.squaredDistanceTo(other);
            if (distanceSquared >= rangeSquared) {
                continue;
            }
            boolean eligible = GameFunctions.isPlayerPlayingAndAlive(other)
                    && !PathogenVisibility.isPathogen(other)
                    && !SwallowedPlayerComponent.isPlayerSwallowed(other)
                    && DirectSkillTargeting.allows(pathogen, other);
            candidates.add(new PathogenRules.MomentCandidate(other.getUuid(), distanceSquared, eligible,
                    eligible && pathogen.canSee(other), VirusCarrierComponent.isCarrier(other)));
        }
        return PathogenRules.pickMomentTarget(candidates);
    }

    /**
     * Whether the owner of {@code infected} counts toward the Pathogen's win (owner 2026-12-14): it carries the shop
     * Virus, or is a Pathogen itself. Asked by {@code NoellesPathogenCarrierWinMixin} for each other living player of
     * NoellesRoles' win check, in place of "is infected".
     * {@code infected} 所属的玩家是否计入病原体的胜利（所有者 2026-12-14）：携带商店病毒，或本身就是病原体。由
     * {@code NoellesPathogenCarrierWinMixin} 在 NoellesRoles 胜利判定中对其他每名存活玩家询问，取代“是否已感染”。
     */
    public static boolean countsTowardWin(InfectedPlayerComponent infected) {
        PlayerEntity player = ((InfectedPlayerComponentAccessor) infected).sparkdlc$getPlayer();
        return PathogenRules.countsTowardWin(PathogenVisibility.isPathogen(player),
                VirusCarrierComponent.isCarrier(player));
    }

    /**
     * Client side, for a Pathogen's own compass (NoellesRoles' nearest-target search): whether the search passes over
     * the owner of {@code infected}. Outside the moment NoellesRoles' answer {@code infectedAnswer} stands; in the
     * moment the compass seeks whoever does not carry the Virus yet (owner 2026-12-14), read from the carrier flags
     * and the moment state the server syncs to Pathogens.
     * 客户端，用于病原体自己的指针（NoellesRoles 的最近目标搜索）：搜索是否跳过 {@code infected} 所属的玩家。时刻之外沿用
     * NoellesRoles 的回答 {@code infectedAnswer}；时刻中指针寻找尚未携带病毒的人（所有者 2026-12-14），依据服务端同步给病原体的
     * 带毒标记与时刻状态。
     */
    public static boolean compassSkips(InfectedPlayerComponent infected, boolean infectedAnswer) {
        PlayerEntity player = ((InfectedPlayerComponentAccessor) infected).sparkdlc$getPlayer();
        boolean moment = PathogenMomentWorldComponent.isActive(player.getWorld());
        return PathogenRules.compassSkips(moment, infectedAnswer, moment && PathogenVisibility.isPathogen(player),
                moment && VirusCarrierComponent.isCarrier(player));
    }

    /**
     * 引爆病毒: a cue at the carrier (a burst of sneeze and slime particles, a sneeze and a squelch), a replay line, then
     * one attack of the Pathogen through the attack core, death reason {@code sparkdlc:pathogen_detonation}; protections
     * and shields answer it as any attack. It carries no pool damage, so it lands as a kill in both modes.
     * 引爆病毒：在带毒者处播放提示（喷嚏与史莱姆粒子、一声喷嚏与一声黏液声），写入回放，然后经攻击核心发出病原体的一次攻击，
     * 死因 {@code sparkdlc:pathogen_detonation}；各项保护与护盾照常作答。它不带血量池伤害，因此两种模式下都按击杀落下。
     */
    private static void detonate(ServerWorld world, ServerPlayerEntity pathogen, ServerPlayerEntity carrier) {
        double x = carrier.getX();
        double y = carrier.getBodyY(0.5);
        double z = carrier.getZ();
        world.spawnParticles(ParticleTypes.SNEEZE, x, y, z, 40, 0.4, 0.6, 0.4, 0.05);
        world.spawnParticles(ParticleTypes.ITEM_SLIME, x, y, z, 24, 0.4, 0.6, 0.4, 0.1);
        world.playSound(null, x, y, z, SoundEvents.ENTITY_PANDA_SNEEZE, SoundCategory.PLAYERS,
                PathogenRules.SNEEZE_VOLUME, 0.5F);
        world.playSound(null, x, y, z, SoundEvents.ENTITY_SLIME_SQUISH, SoundCategory.PLAYERS, 1.5F, 0.6F);
        VirusService.recordPair(pathogen, DETONATED_EVENT, carrier);
        Identifier reason = SparkDlcDeathReasons.PATHOGEN_DETONATION;
        Attacks.strike(BodyHit
                        .of(carrier, world.getDamageSources().playerAttack(pathogen), pathogen, reason)
                        .onEachPart(new float[BodyPart.values().length])
                        .from(pathogen.getEyePos())
                        .outright()
                        .build(),
                () -> GameFunctions.killPlayer(carrier, true, pathogen, reason));
    }

    /**
     * Ability cooldown NoellesRoles writes after an infect: a fixed 6 s in the moment, else its player-count base.
     * NoellesRoles 在感染后写入的技能冷却：时刻中固定 6 秒，否则为其按人数给出的基础冷却。
     */
    public static int abilityCooldown(ServerPlayerEntity pathogen, int baseTicks) {
        return PathogenRules.abilityCooldownTicks(PathogenMomentWorldComponent.isActive(pathogen.getWorld()),
                baseTicks);
    }

    /**
     * Calls NoellesRoles' {@code setInfected} and cancels only the delayed sneeze and "you feel unwell" line that this
     * call scheduled (the countdown goes back to what it was before), for an infection that must stay silent (the
     * Pathogen's ability) or that tells at once by itself (the Virus used on a player).
     * 调用 NoellesRoles 的 {@code setInfected}，并只取消这次调用安排的延迟喷嚏与“身体不太舒服”提示（倒计时恢复为调用前的值），
     * 用于必须无声的感染（病原体技能）或自己立即告知的感染（对玩家使用病毒）。
     */
    public static void infectWithoutDelayedNotice(PlayerEntity target, @Nullable UUID source) {
        InfectedPlayerComponent infected = InfectedPlayerComponent.KEY.get(target);
        setInfectedWithoutDelayedNotice(infected, () -> infected.setInfected(true, source));
    }

    /**
     * The same around any {@code setInfected} call ({@code call}), as the ability receiver's wrap needs.
     * 对任意一次 {@code setInfected} 调用（{@code call}）做同样处理，供技能接收器的包装使用。
     */
    public static void setInfectedWithoutDelayedNotice(InfectedPlayerComponent infected, Runnable call) {
        int pending = ((InfectedPlayerComponentAccessor) infected).sparkdlc$getSneezeSoundDelay();
        call.run();
        infected.scheduleSneezeSound(pending);
    }
}
