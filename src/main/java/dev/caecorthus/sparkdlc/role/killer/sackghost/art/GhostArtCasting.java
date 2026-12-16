/*
 * Derived from StarRailExpress MaChenXuRoleData (useArt and the cast methods) at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost.art;

import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageRoundComponent;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerFallAttributionService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCarry;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArtItem;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffect;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffects;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffigyEntity;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEscape;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostMood;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostTargets;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The one server cast path of the eight ghost arts (spec 3.5 and 4.1–4.8). An art is an item of no role (iron rule):
 * nothing here reads the holder's role, faction or stage. What decides a cast is the round, the holder's own state
 * ({@link #CASTER}, not in a Rain-Prayer Village's surface world, no shade, no daze, no time-stop freeze, not swallowed or carried, the trait weapon lock, the
 * item's vanilla cooldown) and, per target, {@link SackGhostTargets#artTarget}. A cast that fails costs nothing.
 * 八种诡物在服务端的唯一施放路径（规格 3.5 与 4.1–4.8）。诡物不属于任何职业（铁令）：这里不读取持有者的职业、阵营或阶段。决定施放的是
 * 对局、持有者自身的状态（{@link #CASTER}、不在祈雨村的表世界、非鬼影、未眩晕、未被时停冻结、未被吞下或扛起、词条武器锁、物品的原版冷却），以及对每个目标的
 * {@link SackGhostTargets#artTarget}。施放失败不消耗任何东西。
 *
 * <p>Order of a cast: the gates; a Shroud used while shrouded ends it; an Echo used while the holder's echo is
 * pending returns; the cooldown; the art; then its sound, the consumption roll ({@link SackGhostRules#consumesOnCast}:
 * never Shroud, never while the holder's realm is open, the Echo's roll settles when the echo finishes), the vanilla
 * item cooldown and the replay line. Every SAN loss goes through {@link #drain}.
 * 施放顺序：各项门槛；隐身中再用隐身即解除；回响待返回时再用回响即返回；冷却；诡物本身；然后是音效、消耗判定
 * （{@link SackGhostRules#consumesOnCast}：隐身从不、持有者里世界开启时从不、回响的判定在回响结束时结算）、原版物品冷却与回放记录。
 * 所有 SAN 损失都经过 {@link #drain}。</p>
 */
public final class GhostArtCasting {
    /**
     * Who may cast: alive, connected, playing, survival or adventure, in an ACTIVE round, not an active Wraith. No
     * role gate. / 谁能施放：存活、在线、在局、生存或冒险模式、ACTIVE 对局、非激活冤魂。不检查职业。
     */
    public static final RoundParticipants.Profile CASTER = RoundParticipants.LIVING_SURVIVOR.then(
            RoundParticipants.Gate.STATUS_ACTIVE, RoundParticipants.Gate.NOT_ACTIVE_WRAITH);

    public static final String NO_LANDING_KEY = "message.sparkdlc.ghost_art.no_landing";
    public static final String NO_TARGET_KEY = "message.sparkdlc.ghost_art.no_target";
    public static final String PARASITE_KEY = "message.sparkdlc.ghost_art.parasite";
    public static final String PARASITE_VIRTUAL_KEY = "message.sparkdlc.ghost_art.parasite_virtual";
    public static final String PARASITE_ENDED_KEY = "message.sparkdlc.ghost_art.parasite_ended";
    public static final String SHROUD_STARTED_KEY = "message.sparkdlc.ghost_art.shroud_started";
    public static final String SHROUD_ENDED_KEY = "message.sparkdlc.ghost_art.shroud_ended";

    private GhostArtCasting() {
    }

    /**
     * Whether {@code holder} may cast {@code stack} at all right now (everything but the cooldown and the art's own
     * conditions). / {@code holder} 此刻能否施放 {@code stack}（冷却与诡物自身条件之外的一切）。
     */
    public static boolean mayCast(ServerPlayerEntity holder, ItemStack stack) {
        return stack != null && stack.getItem() instanceof GhostArtItem && CASTER.test(holder)
                && !SackGhostEscape.inShade(holder)
                && !RainVillageRoundComponent.KEY.get(holder.getWorld()).onSurface()
                && !TaotieHeadDaze.isDazed(holder)
                && !TimeStops.isFrozen(holder)
                && !NoellesTaotieSeekerBridge.isSwallowed(holder)
                && !PartygoerCarry.isCarried(holder)
                && !SparkTraitsApi.blocksWeaponAction(holder, stack);
    }

    /**
     * Casts {@code art} from {@code stack} for {@code holder}; true when something happened (a cast, a Shroud ended,
     * an Echo returned). Server thread. / 为 {@code holder} 用 {@code stack} 施放 {@code art}；有事发生（施放、解除隐身、回响返回）
     * 时为 true。服务端线程。
     */
    public static boolean cast(ServerPlayerEntity holder, ItemStack stack, GhostArt art) {
        if (!mayCast(holder, stack)) {
            return false;
        }
        ServerWorld world = holder.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        SackGhostComponent state = SackGhostComponent.KEY.get(holder);
        // Ending a Shroud and returning along an Echo close an earlier cast: no cooldown is asked or started.
        // 解除隐身与回响折返是前一次施放的收尾：不检查也不开始冷却。
        if (art == GhostArt.SHROUD && SackGhostForms.has(holder, SackGhostFormComponent.SHROUD)) {
            SackGhostForms.breakShroud(holder);
            sound(world, holder.getPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.4F, 1.6F);
            return true;
        }
        // Decree Mage 禁止传送: the Echo is a blink out and back, so neither leg is cast by a bound holder (nothing is
        // spent; a pending Echo just runs out where the holder stands). The item reads where its holder stands, never
        // a role. / 律令法师“禁止传送”：回响是一去一回的瞬移，受约束的持有者两段都不能施放（不消耗任何东西；待返回的回响只会在
        // 原地到期）。物品只读取持有者所处的位置，从不读取职业。
        if (art == GhostArt.ECHO && DecreeEntryGates.refuseTeleport(holder)) {
            return false;
        }
        if (art == GhostArt.ECHO && GhostArtUpkeep.echoPending(holder)) {
            return returnEcho(holder, world, game, state);
        }
        if (holder.getItemCooldownManager().isCoolingDown(stack.getItem())) {
            return false;
        }
        boolean realm = SackGhostRealmService.isOpen(holder);
        Cast cast = switch (art) {
            case VEIL -> castVeil(holder, world, game);
            case PUSH -> castPush(holder, world, game, stack);
            case SHROUD -> castShroud(holder);
            case EFFIGY -> castEffigy(holder, world);
            case ECHO -> castEcho(holder, world, state, stack, realm);
            case WAIL -> castWail(holder, world, state);
            case PARASITE -> castParasite(holder, world, game);
            case SEIZE -> castSeize(holder, world, game);
        };
        if (cast == null) {
            return false;
        }
        playArtSound(world, holder.getPos(), art);
        GameRecordManager.recordItemUse(holder, art.itemId(), cast.target, null);
        // The Echo's roll was made in castEcho and settles when the echo finishes; so does its cooldown, because
        // vanilla refuses to use an item on cooldown and the return is a use (see GhostArtUpkeep.finishEcho).
        // 回响的消耗判定在 castEcho 中掷出、在回响结束时结算；其冷却同理，因为原版拒绝使用冷却中的物品，而返回也是一次使用。
        if (art != GhostArt.ECHO) {
            if (art != GhostArt.SHROUD) {
                holder.getItemCooldownManager().set(stack.getItem(), SackGhostRules.artCooldownTicks(art));
            }
            if (SackGhostRules.consumesOnCast(art, realm, holder.getRandom().nextBoolean())) {
                stack.decrement(1);
            }
        }
        return true;
    }

    /**
     * The one SAN loss of an art: {@link SackGhostMood#drain} with the holder's own realm as the multiplier, the SAN
     * really removed added to the holder's fear (nothing for a holder whose component was never started). Returns the
     * SAN removed. / 诡物唯一的 SAN 损失途径：以持有者自己的里世界决定倍率调用 {@link SackGhostMood#drain}，实际削掉的 SAN 计入
     * 持有者的恐惧（组件从未启动的持有者不受影响）。返回削掉的 SAN。
     */
    public static float drain(ServerPlayerEntity holder, ServerPlayerEntity target, float baseSan) {
        float removed = SackGhostMood.drain(holder, target, baseSan, SackGhostRealmService.isOpen(holder));
        SackGhostComponent.KEY.get(holder).addFear(removed);
        return removed;
    }

    /** What a successful cast reports: its one target, if it had one. / 成功施放的结果：其单体目标（如有）。 */
    private record Cast(@Nullable ServerPlayerEntity target) {
        static final Cast AREA = new Cast(null);
    }

    // ---- Veil / 鬼遮眼 ----

    private static Cast castVeil(ServerPlayerEntity holder, ServerWorld world, GameWorldComponent game) {
        BlockHitResult hit = GhostArtGeometry.aim(holder, SackGhostRules.VEIL_RANGE);
        Vec3d centre = hit.getType() == HitResult.Type.MISS
                ? holder.getEyePos().add(holder.getRotationVec(1.0F).multiply(SackGhostRules.VEIL_RANGE))
                : hit.getPos();
        double radiusSquared = SackGhostRules.VEIL_RADIUS * SackGhostRules.VEIL_RADIUS;
        for (ServerPlayerEntity target : List.copyOf(world.getPlayers())) {
            if (!SackGhostTargets.artTarget(holder, target, game, GhostArt.VEIL)
                    || target.getPos().squaredDistanceTo(centre) > radiusSquared || !holder.canSee(target)) {
                continue;
            }
            drain(holder, target, GhostArt.VEIL.baseSan());
            veil(target, SackGhostRules.VEIL_DURATION_TICKS);
        }
        SackGhostEffects.send(world, SackGhostEffect.VEIL, centre, SackGhostRules.VEIL_DURATION_TICKS,
                (float) SackGhostRules.VEIL_RADIUS);
        return Cast.AREA;
    }

    /**
     * Veils {@code target}: blind, unable to attack or use anything (the Taotie head daze), and the two black hands
     * on its own screen, for {@code ticks}. / 遮住 {@code target} 的眼：失明、不能攻击与使用任何东西（饕餮头槌眩晕），其屏幕上出现
     * 两只黑手，持续 {@code ticks} 刻。
     */
    public static void veil(ServerPlayerEntity target, int ticks) {
        target.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, ticks, 0, false, false, true));
        TaotieHeadDaze.apply(target, ticks);
        SackGhostVictimComponent victim = SackGhostVictimComponent.KEY.get(target);
        victim.setVeilTicks(Math.max(victim.veilTicks(), ticks));
    }

    // ---- Push / 推走 ----

    private static Cast castPush(ServerPlayerEntity holder, ServerWorld world, GameWorldComponent game,
                                 ItemStack stack) {
        double radiusSquared = SackGhostRules.PUSH_RADIUS * SackGhostRules.PUSH_RADIUS;
        for (ServerPlayerEntity target : List.copyOf(world.getPlayers())) {
            if (!SackGhostTargets.artTarget(holder, target, game, GhostArt.PUSH)
                    || holder.squaredDistanceTo(target) > radiusSquared) {
                continue;
            }
            Vec3d away = new Vec3d(target.getX() - holder.getX(), 0.0D, target.getZ() - holder.getZ());
            away = away.lengthSquared() < 1.0E-4D ? new Vec3d(0.0D, 0.0D, 1.0D) : away.normalize();
            Vec3d destination = GhostArtGeometry.walk(world, target, away, SackGhostRules.MOTION_STEP,
                    SackGhostRules.PUSH_DISTANCE);
            drain(holder, target, GhostArt.PUSH.baseSan());
            // Decree Mage 禁止传送: the Push carries its targets by server teleports, so a bound target (or anyone, when
            // the holder is bound) loses the SAN but is not moved. / 律令法师“禁止传送”：推走靠服务端传送带动目标，因此受约束的
            // 目标（持有者受约束时则是所有人）照常损失 SAN，但不会被移动。
            if (destination.squaredDistanceTo(target.getPos()) > 0.01D
                    && !DecreeEntryGates.blocksTeleportOf(holder, target)) {
                GhostArtMotions.start(holder, target, destination, SackGhostRules.PUSH_MOTION_TICKS,
                        GhostArt.PUSH);
                // A push off the train is the pusher's kill. / 把人推下车算推人者的击杀。
                FirePokerFallAttributionService.recordPush(holder, target, stack.getItem());
            }
        }
        SackGhostEffects.send(world, SackGhostEffect.PUSH, holder.getPos(), 25, (float) SackGhostRules.PUSH_RADIUS,
                holder.getId());
        return Cast.AREA;
    }

    // ---- Shroud / 隐身 ----

    private static Cast castShroud(ServerPlayerEntity holder) {
        GhostArtShroud.start(holder);
        return Cast.AREA;
    }

    // ---- Effigy / 替身草人 ----

    private static @Nullable Cast castEffigy(ServerPlayerEntity holder, ServerWorld world) {
        BlockHitResult hit = GhostArtGeometry.aim(holder, SackGhostRules.EFFIGY_SPAWN_RANGE);
        Vec3d position;
        if (hit.getType() == HitResult.Type.MISS) {
            position = holder.getEyePos().add(holder.getRotationVec(1.0F).multiply(SackGhostRules.EFFIGY_SPAWN_RANGE))
                    .add(0.0D, -holder.getStandingEyeHeight(), 0.0D);
        } else {
            position = hit.getPos().add(Vec3d.of(hit.getSide().getVector()).multiply(0.35D));
        }
        if (!GhostArtGeometry.safeLanding(world, holder, position)) {
            return fail(holder, NO_LANDING_KEY);
        }
        SackGhostEffigyEntity effigy = GhostArtEffigy.spawn(world, holder, position);
        if (effigy == null) {
            return fail(holder, NO_LANDING_KEY);
        }
        SackGhostEffects.send(world, SackGhostEffect.EFFIGY, position, 20, holder.getId(), -1.0F);
        return Cast.AREA;
    }

    // ---- Echo / 回响 ----

    private static @Nullable Cast castEcho(ServerPlayerEntity holder, ServerWorld world, SackGhostComponent state,
                                           ItemStack stack, boolean realm) {
        Vec3d direction = GhostArtGeometry.horizontalLook(holder);
        if (direction == null) {
            return fail(holder, NO_LANDING_KEY);
        }
        Vec3d origin = holder.getPos();
        Vec3d destination = null;
        for (double distance = SackGhostRules.MOTION_STEP; distance <= SackGhostRules.ECHO_DISTANCE + 1.0E-6D;
             distance += SackGhostRules.MOTION_STEP) {
            Vec3d candidate = origin.add(direction.multiply(distance));
            if (!GhostArtGeometry.collisionFree(world, holder, candidate)) {
                break;
            }
            if (distance >= SackGhostRules.ECHO_MIN_DISTANCE && GhostArtGeometry.safeLanding(world, holder, candidate)) {
                destination = candidate;
            }
        }
        if (destination == null) {
            return fail(holder, NO_LANDING_KEY);
        }
        boolean consumes = SackGhostRules.consumesOnCast(GhostArt.ECHO, realm, holder.getRandom().nextBoolean());
        GhostArtUpkeep.beginEcho(holder, state, origin, stack, consumes);
        SackGhostEffects.send(world, SackGhostEffect.ECHO_DEPART, origin, SackGhostRules.ECHO_WINDOW_TICKS,
                holder.getId());
        GhostArtMotions.place(holder, destination);
        return Cast.AREA;
    }

    private static boolean returnEcho(ServerPlayerEntity holder, ServerWorld world, GameWorldComponent game,
                                      SackGhostComponent state) {
        Vec3d origin = state.echoOrigin();
        if (origin == null || state.echoWorld() != world.getRegistryKey()
                || !GhostArtGeometry.safeLanding(world, holder, origin)) {
            fail(holder, NO_LANDING_KEY);
            return false;
        }
        GhostArtUpkeep.finishEcho(holder);
        GhostArtMotions.place(holder, origin);
        sound(world, origin, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.6F, 1.2F);
        double radiusSquared = SackGhostRules.ECHO_RADIUS * SackGhostRules.ECHO_RADIUS;
        for (ServerPlayerEntity target : List.copyOf(world.getPlayers())) {
            if (SackGhostTargets.artTarget(holder, target, game, GhostArt.ECHO)
                    && target.getPos().squaredDistanceTo(origin) <= radiusSquared && holder.canSee(target)) {
                drain(holder, target, GhostArt.ECHO.baseSan());
            }
        }
        SackGhostEffects.send(world, SackGhostEffect.ECHO_RETURN, origin, 25, holder.getId(),
                (float) SackGhostRules.ECHO_RADIUS);
        return true;
    }

    // ---- Wail / 怨声 ----

    private static Cast castWail(ServerPlayerEntity holder, ServerWorld world, SackGhostComponent state) {
        state.wailExposure().clear();
        state.setWailRemaining(SackGhostRules.WAIL_DURATION_TICKS);
        SackGhostEffects.send(world, SackGhostEffect.WAIL, holder.getPos(), SackGhostRules.WAIL_DURATION_TICKS,
                holder.getId(), (float) SackGhostRules.WAIL_RADIUS);
        return Cast.AREA;
    }

    // ---- Parasite / 寄生 ----

    private static @Nullable Cast castParasite(ServerPlayerEntity holder, ServerWorld world, GameWorldComponent game) {
        ServerPlayerEntity target = GhostArtGeometry.rayTarget(holder, SackGhostRules.PARASITE_RANGE, game,
                GhostArt.PARASITE);
        if (target == null || GhostArtUpkeep.isParasitized(target)) {
            return fail(holder, NO_TARGET_KEY);
        }
        target.sendMessage(Text.translatable(
                GhostArtUpkeep.feedsVirtually(target) ? PARASITE_VIRTUAL_KEY : PARASITE_KEY), false);
        SackGhostEffects.send(world, SackGhostEffect.PARASITE, target.getPos(), SackGhostRules.PARASITE_DURATION_TICKS,
                target.getId(), holder.getId());
        // Last: a target whose mood is already empty is executed at once, which ends the effect just sent.
        // 放在最后：心情值已空的目标会被立即处决，并结束刚发出的特效。
        GhostArtUpkeep.startParasite(holder, target);
        return new Cast(target);
    }

    // ---- Seize / 夺魄 ----

    private static @Nullable Cast castSeize(ServerPlayerEntity holder, ServerWorld world, GameWorldComponent game) {
        ServerPlayerEntity target = GhostArtGeometry.rayTarget(holder, SackGhostRules.SEIZE_RANGE, game,
                GhostArt.SEIZE);
        if (target == null) {
            return fail(holder, NO_TARGET_KEY);
        }
        // Decree Mage 禁止传送: the Seize only moves its target (by server teleports), so it is not cast at all when
        // the holder or the target is bound; nothing is spent. / 律令法师“禁止传送”：夺魄只做一件事，即（靠服务端传送）移动目标，
        // 因此持有者或目标受约束时根本不施放；不消耗任何东西。
        if (DecreeEntryGates.refuseTeleport(holder, target)) {
            return null;
        }
        Vec3d direction = GhostArtGeometry.horizontalLook(holder);
        if (direction == null) {
            return fail(holder, NO_LANDING_KEY);
        }
        Vec3d destination = holder.getPos().add(direction.multiply(SackGhostRules.SEIZE_PULL_DISTANCE));
        if (!GhostArtGeometry.safeLanding(world, target, destination)
                || !GhostArtGeometry.clearPath(world, target, destination)) {
            return fail(holder, NO_LANDING_KEY);
        }
        GhostArtMotions.start(holder, target, destination, SackGhostRules.SEIZE_MOTION_TICKS, GhostArt.SEIZE);
        SackGhostEffects.send(world, SackGhostEffect.SEIZE, holder.getPos(), 10, target.getId(), holder.getId());
        return new Cast(target);
    }

    // ---- Feedback / 反馈 ----

    private static @Nullable Cast fail(ServerPlayerEntity holder, String key) {
        holder.sendMessage(Text.translatable(key).formatted(Formatting.RED), true);
        return null;
    }

    static void sound(ServerWorld world, Vec3d at, SoundEvent event, SoundCategory category, float volume,
                      float pitch) {
        world.playSound(null, at.x, at.y, at.z, event, category, volume, pitch);
    }

    /** Each art's own cast sound, only after a successful cast. / 每种诡物各自的施放音效，只在施放成功后播放。 */
    private static void playArtSound(ServerWorld world, Vec3d at, GhostArt art) {
        switch (art) {
            case VEIL -> sound(world, at, SoundEvents.ENTITY_ILLUSIONER_PREPARE_BLINDNESS, SoundCategory.HOSTILE,
                    0.55F, 0.85F);
            case PUSH -> sound(world, at, SoundEvents.ENTITY_WIND_CHARGE_WIND_BURST.value(), SoundCategory.PLAYERS,
                    0.8F, 0.7F);
            case SHROUD -> sound(world, at, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.45F, 1.45F);
            case EFFIGY -> sound(world, at, SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, SoundCategory.HOSTILE, 0.55F,
                    0.7F);
            case ECHO -> sound(world, at, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.7F, 0.75F);
            case WAIL -> sound(world, at, SoundEvents.ENTITY_WARDEN_ROAR, SoundCategory.HOSTILE, 0.8F, 0.7F);
            case PARASITE -> sound(world, at, SoundEvents.BLOCK_SCULK_SHRIEKER_SHRIEK, SoundCategory.HOSTILE, 0.5F,
                    1.25F);
            case SEIZE -> sound(world, at, SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, SoundCategory.HOSTILE, 0.6F, 1.1F);
        }
    }
}
