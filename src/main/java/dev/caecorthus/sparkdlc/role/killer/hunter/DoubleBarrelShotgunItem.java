package dev.caecorthus.sparkdlc.role.killer.hunter;

import dev.caecorthus.sparkdlc.SparkDlcBlocks;
import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.sabotage.JunctionBoxService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.RangedSmokeCarve;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.util.hitscan.HitscanLagRules;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheParticles;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.util.ShootMuzzleS2CPayload;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.StackReference;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ClickType;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/** Hunter's two-shot weapon. Reload mutations share one server-authoritative path. */
public final class DoubleBarrelShotgunItem extends Item {
    public static final Identifier ID = SparkDLC.id("double_barrel_shotgun");
    private static final String SHELL_STACK_KEY = "ShellStack";
    private static final String LOADED_SHELLS_KEY = "LoadedShells";
    private static final String RELOAD_WINDOW_UNTIL_KEY = "ReloadWindowUntil";
    private static final double TARGET_BOX_EXPANSION = 0.1D;
    private static final ClientShot NO_CLIENT_SHOT = (player, stack) -> {
    };
    private static volatile ClientShot clientShot = NO_CLIENT_SHOT;

    public DoubleBarrelShotgunItem(Settings settings) {
        super(settings);
    }

    public static Settings createSettings() {
        return new Settings().maxCount(1);
    }

    /**
     * Client-only seam for the predicted first-person muzzle flash, called on the client branch of {@link #use} after
     * every client-side refusal; a dedicated server keeps the no-op. The server never calls it.
     * 预测的第一人称枪口火焰的仅客户端接缝，在 {@link #use} 客户端分支通过所有客户端拒绝检查后调用；专用服务器保持空操作。
     * 服务端从不调用。
     */
    @FunctionalInterface
    public interface ClientShot {
        void onShot(PlayerEntity player, ItemStack stack);
    }

    public static void installClientShot(ClientShot hook) {
        clientShot = Objects.requireNonNull(hook, "hook");
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack shotgun = user.getStackInHand(hand);
        if (SparkTraitsApi.blocksWeaponAction(user, shotgun)) {
            return TypedActionResult.fail(shotgun);
        }
        if (user.getItemCooldownManager().isCoolingDown(this)) {
            return TypedActionResult.pass(shotgun);
        }

        // The shot pops the stack's top shell (last loaded fires first); see fire() for what each shell does.
        // 射击弹出栈顶弹药（后装先打）；每种弹药的效果见 fire()。
        int firedShell = peekShell(shotgun);
        if (firedShell == HunterRules.SHELL_NONE) {
            if (!world.isClient) {
                world.playSound(
                        null,
                        user.getBlockPos(),
                        SoundEvents.BLOCK_DISPENSER_FAIL,
                        SoundCategory.PLAYERS,
                        0.8F,
                        1.0F
                );
            }
            return TypedActionResult.fail(shotgun);
        }

        if (world.isClient) {
            user.setPitch(user.getPitch() - 4.0F);
            clientShot.onShot(user, shotgun);
            return TypedActionResult.consume(shotgun);
        }

        popShell(shotgun);
        clearReloadWindow(shotgun);
        int remainingShells = getLoadedShells(shotgun);
        if (user instanceof ServerPlayerEntity shooter) {
            fire(shooter, shotgun, firedShell == HunterRules.SHELL_SLUG, remainingShells);
        }
        // From the muzzle (eye), not the block centre: the client spatializes this stereo sound
        // (DoubleBarrelShotAudio), so the shooter hears it centred and listeners get the true direction.
        // 从枪口（眼睛）而非方块中心播放：客户端会对这段立体声做空间化（DoubleBarrelShotAudio），射手因此听到居中的枪声，
        // 其他人听到真实方向。
        world.playSound(
                null,
                user.getX(),
                user.getEyeY(),
                user.getZ(),
                SparkDlcSounds.DOUBLE_BARREL_SHOT,
                SoundCategory.PLAYERS,
                1.0F,
                1.0F
        );
        if (user instanceof ServerPlayerEntity shooter) {
            sendMuzzleFlash(shooter);
        }
        user.getItemCooldownManager().set(this, HunterRules.cooldownAfterShot(remainingShells));
        return TypedActionResult.consume(shotgun);
    }

    /**
     * The revolver's yellow muzzle flash for one fired shot. A real shooter sends Wathe's muzzle packet to every
     * tracking player and to itself: the shotgun is in {@code wathe:guns}, so Wathe's held-item hook already records
     * its barrel position on each client, and the shooter's client confirms its predicted first-person flash with its
     * own copy ({@code DoubleBarrelMuzzleClient}). A Magician puppet proxy is never spawned, so nobody tracks it and
     * its packet would name the owner's UUID; like the puppet revolver replay it spawns a server GUNSHOT particle, so a
     * puppet shot flashes like a real one.
     * 一次开火的左轮同款黄色枪口火焰。真实射手把 Wathe 枪口数据包发给所有追踪者和自己：猎枪在 {@code wathe:guns} 中，Wathe
     * 的手持物品钩子已在各客户端记录其枪管位置，射手客户端则用发给自己的那份确认预测的第一人称火焰
     * （{@code DoubleBarrelMuzzleClient}）。魔术师皮套代理从不生成，没人追踪它，且其数据包会带上主人的 UUID；因此与皮套
     * 左轮回放一样改为生成服务端 GUNSHOT 粒子，让皮套开枪与真人一样有火光。
     */
    private static void sendMuzzleFlash(ServerPlayerEntity shooter) {
        if (shooter instanceof FakePlayer) {
            shooter.getServerWorld().spawnParticles(WatheParticles.GUNSHOT, shooter.getX(), shooter.getEyeY() - 0.15D,
                    shooter.getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
            return;
        }
        ShootMuzzleS2CPayload muzzle = new ShootMuzzleS2CPayload(shooter.getUuidAsString());
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(shooter)) {
            ServerPlayNetworking.send(viewer, muzzle);
        }
        ServerPlayNetworking.send(shooter, muzzle);
    }

    /**
     * Resolves one shot on the server (2026-10-29). A slug fires the single centre ray at
     * {@link HunterRules#SLUG_RANGE} and kills its first victim, the old shotgun shot. Buckshot fires
     * {@link HunterShotgunAim#RAY_COUNT} pellet rays at {@link HunterRules#SHOTGUN_RANGE} that pierce players and kill
     * {@link HunterRules#buckshotKillCount} of the nearest victims. Three phases:
     * <ol>
     * <li>Read-only, every ray: the pierced players (the client claim confirmed by the server), then the nearest-wins
     * interceptors against that ray's nearest player in the old single-shot order (Raven Form crow, Magician puppet,
     * Seeker device). Nothing is ended or broken yet, so a puppet or device that one pellet takes still absorbs every
     * other pellet that reached it first.</li>
     * <li>World-target seam: the {@link SeekerDeviceHits#onShotgunFired(PlayerEntity, PlayerEntity, double)}
     * hook, once, for the centre ray, skipped when a crow or puppet took that ray (as before). Its Bomber drone and
     * Partygoer steps measure only the shooter's look and promise "the caller hits nobody", so a drone or Partygoer
     * that takes the centre ray absorbs the whole shot.</li>
     * <li>Writes: each absorbing puppet ends once, each absorbing device breaks once, then the kills, the junction box
     * (centre ray only) and the record.</li>
     * </ol>
     * 服务端结算一枪（2026-10-29）。独头弹沿单条中心射线射出，射程 {@link HunterRules#SLUG_RANGE}，击杀其第一名受害者，即旧猎枪
     * 单发。霰弹射出 {@link HunterShotgunAim#RAY_COUNT} 条弹丸射线，射程 {@link HunterRules#SHOTGUN_RANGE}，穿透玩家，并击杀
     * {@link HunterRules#buckshotKillCount} 名最近的受害者。分三阶段：
     * <ol>
     * <li>只读，逐条射线：穿过的玩家（客户端声明由服务端确认），随后按旧单发顺序（化鸦乌鸦、魔术师皮套、搜寻者设备）与该射线最近的
     * 玩家做最近者比较。此时不结束、不打坏任何东西，因此被某颗弹丸命中的皮套或设备仍会吸收其他所有先到达它的弹丸。</li>
     * <li>世界目标接缝：{@link SeekerDeviceHits#onShotgunFired(PlayerEntity, PlayerEntity, double)} 钩子，只为中心
     * 射线调用一次；乌鸦或皮套取走中心射线时跳过（与之前一致）。其轰炸者无人机与派对客步骤只沿射手视线测量，并承诺“调用方不再命中
     * 任何人”，因此取走中心射线的无人机或派对客吸收整枪。</li>
     * <li>写入：每个吸收弹丸的皮套只结束一次、每个设备只打坏一次，然后击杀、接线箱（仅中心射线）与记录。</li>
     * </ol>
     * <p>Every victim is struck by one attack ({@link #settle}, 2026-12-03). Health mode (owner 2026-11-30): a victim
     * the body-health pool covers is not killed by the kill count but takes its pellets (or the slug) as one hit; with
     * no covered victim the kills are the old loop, call for call.</p>
     * <p>每名受害者都承受一次攻击（{@link #settle}，2026-12-03）。血量模式（所有者 2026-11-30）：部位血量池覆盖的受害者不再按击杀人数
     * 被击杀，而是把命中它的弹丸（或独头弹）作为一击承受；没有被覆盖的受害者时，击杀仍是旧循环，调用逐一相同。</p>
     */
    private static void fire(ServerPlayerEntity shooter, ItemStack shotgun, boolean slug, int remainingShells) {
        double range = slug ? HunterRules.SLUG_RANGE : HunterRules.SHOTGUN_RANGE;
        List<RayOutcome> rays = readShot(shooter, slug);
        applyRayEffects(shooter, slug, rays);

        RayOutcome centre = rays.getFirst();
        boolean absorbed = resolveCentreInterception(shooter, centre, range);
        ShotHits hits = collectHits(absorbed ? List.of() : rays);
        resolveInterceptors(shooter, shotgun, hits);
        ServerPlayerEntity firstKilled = settle(shooter, slug, hits);

        // Only the centre ray reaches a wall (junction box), and only when nothing took it, as on the old single ray: a
        // player it hit, an interceptor or an unconfirmed claimed player keeps it off the box even though pellets
        // pierce players.
        // 只有中心射线能打到墙（接线箱），且仅当没有任何东西取走它时，与旧单发一致：它命中的玩家、拦截者或未能确认的声明玩家
        // 都会使其打不到箱子，即使弹丸会穿透玩家。
        if (!absorbed && centre.reachesWall()) {
            hitJunctionBox(shooter, range);
        }
        recordShot(shooter, remainingShells, hits, firstKilled);
    }

    private static List<RayOutcome> readShot(ServerPlayerEntity shooter, boolean slug) {
        List<Aim> aims = slug ? List.of(slugAim(shooter)) : spreadAims(shooter);
        // A Magician puppet proxy is a FakePlayer sharing its owner's UUID: it must never read (and use up) the
        // owner's claim, so it always takes the server's own pick.
        // 魔术师皮套代理是与主人共用 UUID 的 FakePlayer：绝不能读取（并用掉）主人的声明，因此始终使用服务端自行选取。
        List<List<Integer>> claim = shooter instanceof FakePlayer ? null : HunterShotgunAimClaims.take(shooter);
        List<RayOutcome> rays = new ArrayList<>(aims.size());
        for (int index = 0; index < aims.size(); index++) {
            rays.add(readRay(shooter, aims.get(index), HunterShotgunAim.claimForRay(claim, aims.size(), index)));
        }
        return rays;
    }

    private static void applyRayEffects(ServerPlayerEntity shooter, boolean slug, List<RayOutcome> rays) {
        // BEAR: pellet tunnels / 弹丸通道
        for (RayOutcome ray : rays) {
            RangedSmokeCarve.ray(shooter.getWorld(), ray.aim().eye(), ray.aim().end());
        }
        // A placed reality anchor on a pellet's line breaks (owner 2026-11-27), in front of the first block. Buckshot
        // pierces players, so only a slug also stops at its first victim. Read-only for everything resolved above.
        // 弹丸弹道上已放置的现实稳定锚会被打掉（所有者 2026-11-27），须位于第一个方块之前。霰弹会穿透玩家，因此只有独头弹还会在
        // 第一名受害者处停下。对上方已得出的结算结果只读。
        for (RayOutcome ray : rays) {
            Aim aim = ray.aim();
            List<RayTarget> pierced = ray.pierced();
            RealityAnchorHits.destroyAlongRay(shooter.getServerWorld(), shooter, aim.eye(),
                    slug && !pierced.isEmpty() ? pointOnAim(aim, pierced.getFirst().entryDistanceSquared()) : aim.end());
        }
    }

    /** True only when the centre hook absorbs the whole shot. / 仅在中心射线钩子吸收整枪时返回 true。 */
    private static boolean resolveCentreInterception(ServerPlayerEntity shooter, RayOutcome centre, double range) {
        if (centre.crow() != null || centre.puppet() != null) {
            return false;
        }
        PlayerEntity aimed = centre.nearest();
        if (SeekerDeviceHits.onShotgunFired(shooter, aimed, range) != null) {
            return false;
        }
        // Null means something nearer than the aimed player took the centre ray: the Seeker device this ray
        // already found (the hook has now broken it), else a Bomber drone or Partygoer. With no aimed
        // player only a device that survived the call tells those two apart; a drone or Partygoer on an
        // empty centre ray absorbs just that ray, as on the old miss.
        // 返回 null 表示有比被瞄准玩家更近的东西取走了中心射线：本射线已找到的搜寻者设备（钩子已将其打坏），否则是
        // 轰炸者无人机或派对客。没有被瞄准玩家时，只有调用后仍存在的设备能区分出后两者；空中心射线上的
        // 无人机或派对客只吸收该射线，与旧的未命中一致。
        return centre.device() != null ? !centre.device().isRemoved() : aimed != null;
    }

    // A Raven Form crow keeps its owner off the pool even if another ray hit the owner directly. If selected
    // for a kill, the owner takes an outright attack, as with the knife.
    // 即使另一条射线直接击中主人，化鸦乌鸦也会让主人不走血量池。若被选中击杀，则与小刀一样承受直接击杀攻击。
    private static final class ShotVictim {
        private RayTarget nearest;
        private final List<Aim> pellets = new ArrayList<>();
        private boolean viaCrow;

        private ShotVictim(RayTarget first) {
            nearest = first;
        }

        private void add(RayTarget target, RayOutcome ray) {
            nearest = nearest.entryDistanceSquared() <= target.entryDistanceSquared() ? nearest : target;
            if (ray.crow() != null) {
                viaCrow = true;
            } else {
                pellets.add(ray.aim());
            }
        }
    }

    private record ShotHits(int hitRays, Map<UUID, ShotVictim> victims, Set<MagicianPlaybackEntity> puppets,
                            Set<SeekerDeviceEntity> devices) {
        // Equal entries keep the UUID's first encounter, not the order of its nearest pellet.
        // 入射距离相同时按 UUID 首次出现的顺序，而非最近弹丸的顺序。
        List<ShotVictim> orderedVictims() {
            return victims.values().stream()
                    .sorted(Comparator.comparingDouble(hit -> hit.nearest.entryDistanceSquared())).toList();
        }
    }

    private static ShotHits collectHits(List<RayOutcome> rays) {
        // Distinct victims ordered by ray entry; a player on several rays counts every ray for the kill count, and one
        // ray through a line of players adds each of them.
        // 按射线入射排序的去重受害者；同一玩家出现在多条射线上时每条射线都计入击杀人数，一条射线贯穿一排玩家时每人都加入。
        Set<MagicianPlaybackEntity> puppets = new LinkedHashSet<>();
        Set<SeekerDeviceEntity> devices = new LinkedHashSet<>();
        Map<UUID, ShotVictim> victims = new LinkedHashMap<>();
        int hitRays = 0;
        for (RayOutcome ray : rays) {
            if (ray.puppet() != null) {
                puppets.add(ray.puppet());
            } else if (ray.device() != null) {
                devices.add(ray.device());
            }
            List<RayTarget> rayVictims = ray.victims();
            if (!rayVictims.isEmpty()) {
                hitRays++;
            }
            for (RayTarget target : rayVictims) {
                victims.computeIfAbsent(target.player().getUuid(), uuid -> new ShotVictim(target)).add(target, ray);
            }
        }
        return new ShotHits(hitRays, victims, puppets, devices);
    }

    private static void resolveInterceptors(ServerPlayerEntity shooter, ItemStack shotgun, ShotHits hits) {
        for (MagicianPlaybackEntity puppet : hits.puppets()) {
            MagicianPuppetHits.endShotgunPuppet(shooter, shotgun, puppet);
        }
        for (SeekerDeviceEntity device : hits.devices()) {
            SeekerDeviceHits.breakByShotgun(shooter, device);
        }
    }

    private static void recordShot(ServerPlayerEntity shooter, int remainingShells, ShotHits hits,
                                   @Nullable ServerPlayerEntity firstKilled) {
        NbtCompound extra = new NbtCompound();
        extra.putString("action", "fire");
        extra.putInt("remaining_shells", remainingShells);
        extra.putInt("hit_rays", hits.hitRays());
        extra.putInt("victims", hits.victims().size());
        extra.putBoolean("hit", hits.hitRays() > 0);
        GameRecordManager.recordItemUse(shooter, ID, firstKilled, extra);
    }

    /**
     * Health mode: the victims of a shot the body-health pool covers ({@code Attacks.landsOnPool}, the one gate of an
     * attack), in entry order; a player a Raven Form crow stood in for is never one of them. They are chosen by the
     * pellets that struck them, every other victim by the old rays / 3 count (owner 2026-11-30): which players a shot
     * reaches is the one thing that depends on the mode here, how each is struck is the attack's. Empty with health
     * mode off, and for a Saint's shot, which keeps the old kill calls so that her mixin roots and makes every victim
     * glow. / 血量模式：一枪的受害者中部位血量池覆盖的那些（{@code Attacks.landsOnPool}，攻击唯一的关口），按入射顺序；由化鸦乌鸦
     * 替身的玩家绝不在其中。他们由击中他们的弹丸选出，其余受害者按旧的“射线数 ÷ 3”人数选出（所有者 2026-11-30）：这里只有“一枪
     * 触及哪些玩家”取决于模式，每人如何被击中则由攻击决定。血量模式关闭时为空；圣徒的一枪也为空，它保持原有的击杀调用，由她的 mixin
     * 禁锢每名受害者并使其发光。
     */
    private static Set<ServerPlayerEntity> coveredVictims(ServerPlayerEntity shooter, List<ShotVictim> victims) {
        Set<ServerPlayerEntity> covered = new LinkedHashSet<>();
        for (ShotVictim hit : victims) {
            if (hit.nearest.player() instanceof ServerPlayerEntity victim && !hit.viaCrow
                    && Attacks.landsOnPool(victim, shooter, GameConstants.DeathReasons.GUN)) {
                covered.add(victim);
            }
        }
        return covered;
    }

    /**
     * Settles a shot, in entry order, each victim one attack through {@code Attacks.strike} (2026-12-03, mode parity).
     * A covered victim takes one hit ({@link #pellets}): every pellet ray that struck it,
     * {@link HunterRules#BUCKSHOT_PELLET_DAMAGE} each, or the slug's {@link HunterRules#SLUG_SHOT_DAMAGE} when it is the
     * slug's first victim (a slug strikes only that one, as before); the rays / 3 kill count is not asked for it. Every
     * other victim (outside the pool, health mode off, or a crow's owner) is struck by an attack that carries no pool
     * damage and lands as the old kill, exactly when the old selection, {@code killCount} of the nearest, picks it.
     * Returns the first victim whose kill call ran, the record's target.
     * 按入射顺序结算一枪，每名受害者经 {@code Attacks.strike} 承受一次攻击（2026-12-03，模式互通）。被覆盖的受害者承受一击
     * （{@link #pellets}）：击中它的每条弹丸射线各 {@link HunterRules#BUCKSHOT_PELLET_DAMAGE}，或在它是独头弹第一名受害者时承受独头弹的
     * {@link HunterRules#SLUG_SHOT_DAMAGE}（独头弹与以往一样只打这一人）；不再对它套用“射线数 ÷ 3”的击杀人数。其余受害者（不在血量池上、
     * 血量模式关闭，或乌鸦的主人）恰在旧的选取（最近的 {@code killCount} 人）选中它时，承受一次不带血量池伤害、按旧击杀落下的攻击。
     * 返回击杀调用已执行的第一名受害者，即记录的目标。
     */
    private static @Nullable ServerPlayerEntity settle(ServerPlayerEntity shooter, boolean slug, ShotHits hits) {
        List<ShotVictim> victims = hits.orderedVictims();
        int killCount = slug ? Math.min(1, victims.size()) : HunterRules.buckshotKillCount(hits.hitRays(), victims.size());
        Set<ServerPlayerEntity> covered = coveredVictims(shooter, victims);
        ServerPlayerEntity firstKilled = null;
        for (int index = 0; index < victims.size(); index++) {
            ShotVictim hit = victims.get(index);
            if (!(hit.nearest.player() instanceof ServerPlayerEntity victim)) {
                continue;
            }
            Runnable kill = () -> GameFunctions.killPlayer(victim, true, shooter, GameConstants.DeathReasons.GUN);
            if (covered.contains(victim)) {
                if (slug && index > 0) {
                    continue;
                }
                // A victim the pool no longer covers (an earlier kill of this shot ended the round) is left alone.
                // 血量池已不再覆盖的受害者（这一枪更早的击杀结束了对局）不受影响。
                if (!GameFunctions.isPlayerPlayingAndAlive(victim)) {
                    continue;
                }
                AttackOutcome outcome = Attacks.strike(pellets(shooter, victim, slug, hit.pellets), kill);
                if (outcome.killRan() && firstKilled == null) {
                    firstKilled = victim;
                }
            } else if (index < killCount) {
                if (firstKilled == null) {
                    firstKilled = victim;
                }
                Attacks.strike(GunBodyShot.shot(shooter, victim, GameConstants.DeathReasons.GUN)
                        .onEachPart(new float[BodyPart.values().length])
                        .from(shooter.getEyePos())
                        .outright()
                        .build(), kill);
            }
        }
        return firstKilled;
    }

    /**
     * All the pellets of one shot on one covered victim as ONE attack (owner 2026-11-30), like a blast's rays: each ray in
     * {@code aims} adds its damage to the part it strikes ({@code BodyHitboxes.resolve}, rewound for the
     * shooter, for a Magician puppet proxy only the view delay; a pellet that the grown claim box confirmed but that
     * enters no part box counts on the nearest part), and the sum lands through the armour, from the shooter's eyes,
     * so a shield takes the whole shot.
     * 一枪落在同一名被覆盖受害者身上的所有弹丸算作一次攻击（所有者 2026-11-30），与爆炸的射线相同：{@code aims} 中的每条射线
     * 把伤害加到它击中的部位上（{@code BodyHitboxes.resolve}，按射手回溯，魔术师皮套代理只回溯视图滞后；经扩大的声明箱确认、却没有
     * 进入任何部位箱的弹丸计在最近的部位上），总和经过护甲、以射手眼睛为来源落下，因此护盾会接下整枪。
     */
    private static BodyHit pellets(ServerPlayerEntity shooter, ServerPlayerEntity victim, boolean slug,
                                   List<Aim> aims) {
        float perRay = slug ? HunterRules.SLUG_SHOT_DAMAGE : HunterRules.BUCKSHOT_PELLET_DAMAGE;
        ServerPlayerEntity rewind = shooter instanceof FakePlayer ? null : shooter;
        float[] amounts = new float[BodyPart.values().length];
        for (Aim aim : aims) {
            amounts[BodyHitboxes.resolve(rewind, victim, aim.eye(), aim.end()).part().ordinal()] += perRay;
        }
        return GunBodyShot.shot(shooter, victim, GameConstants.DeathReasons.GUN)
                .onEachPart(amounts)
                .from(shooter.getEyePos())
                .build();
    }

    @Override
    public boolean onClicked(
            ItemStack shotgun,
            ItemStack shells,
            Slot slot,
            ClickType clickType,
            PlayerEntity player,
            StackReference cursorStackReference
    ) {
        if (clickType != ClickType.RIGHT || !tryReload(player, shotgun, shells)) {
            return false;
        }
        if (!player.getWorld().isClient) {
            cursorStackReference.set(shells);
        }
        return true;
    }

    /**
     * The inventory-click and shell-use routes both delegate here so cooldown, timing, and creative rules cannot drift.
     * 背包右键与弹药直接使用统一走这里，避免冷却、装填窗口与创造模式规则分叉。
     */
    public static boolean tryReload(PlayerEntity player, ItemStack shotgun, ItemStack shells) {
        if (SparkTraitsApi.isKillerInteractionBlocked(player)) {
            return false;
        }
        if (!(shotgun.getItem() instanceof DoubleBarrelShotgunItem shotgunItem)
                || !(shells.getItem() instanceof DoubleBarrelAmmoItem ammo)) {
            return false;
        }

        int loadedShells = getLoadedShells(shotgun);
        boolean coolingDown = player.getItemCooldownManager().isCoolingDown(shotgunItem);
        long currentTick = player.getWorld().getTime();
        long reloadWindowUntil = getReloadWindowUntil(shotgun);
        if (!HunterRules.canReload(loadedShells, coolingDown, currentTick, reloadWindowUntil)) {
            return false;
        }
        if (player.getWorld().isClient) {
            return true;
        }

        pushShell(shotgun, ammo.shellType());
        setReloadWindowUntil(
                shotgun,
                HunterRules.reloadWindowAfterLoading(loadedShells, currentTick, reloadWindowUntil)
        );
        if (!player.isCreative()) {
            shells.decrement(1);
        }
        if (player instanceof ServerPlayerEntity serverPlayer) {
            NbtCompound extra = new NbtCompound();
            extra.putString("action", "reload");
            extra.putInt("loaded_shells", loadedShells + 1);
            GameRecordManager.recordItemUse(serverPlayer, ID, null, extra);
        }
        player.getWorld().playSound(
                null,
                player.getBlockPos(),
                SparkDlcSounds.DOUBLE_BARREL_LOAD,
                SoundCategory.PLAYERS,
                0.6F,
                1.0F
        );
        return true;
    }

    /**
     * Side-neutral crosshair pick over the next shot's rays — the slug's single centre ray or the whole spread: the
     * nearest eligible player any ray enters (current volumes on the client — already the delayed view —, rewound
     * volumes on the server; a player's volumes are its body-part boxes with health mode on, {@link PlayerHitVolumes}).
     * Eligibility is checked before geometry, so ineligible players stay transparent.
     * 端无关的下一发射线选取——独头弹的单中心射线或整片散射：任意射线进入的最近合格玩家（客户端传入当前体积，
     * 本就是延迟画面；服务端传入回溯体积；健康模式开启时玩家的体积为其身体部位箱体，{@link PlayerHitVolumes}）。先判定资格再算
     * 几何，不合格的玩家保持“透明”。
     */
    public static PlayerEntity findTarget(PlayerEntity user, ItemStack shotgun) {
        return findTarget(user, shotgun, candidate -> PlayerHitVolumes.current(candidate).stream()
                .map(volume -> volume.expand(TARGET_BOX_EXPANSION))
                .toList());
    }

    /** {@link #findTarget} with explicit hit volumes. / 显式指定命中体积的 {@link #findTarget}。 */
    static PlayerEntity findTarget(PlayerEntity user, ItemStack shotgun, Function<PlayerEntity, List<Box>> hitVolumes) {
        PlayerEntity nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (Aim aim : shotAims(user, shotgun)) {
            RayTarget rayTarget = findTargetOnRay(user, aim, hitVolumes);
            if (rayTarget.player() != null && rayTarget.entryDistanceSquared() < nearestDistance) {
                nearest = rayTarget.player();
                nearestDistance = rayTarget.entryDistanceSquared();
            }
        }
        return nearest;
    }

    /**
     * Aims of the next shot by the stack's top shell: a slug fires the single centre ray at its range, a buckshot
     * the 9-ray spread (an empty gun still reports the spread; the shot itself is refused upstream).
     * 按栈顶弹药返回下一发射线：独头弹为其射程的单中心射线，霰弹为 9 条散射射线（空枪仍返回散射；射击本身在上游被拒绝）。
     */
    public static List<Aim> shotAims(PlayerEntity user, ItemStack shotgun) {
        return peekShell(shotgun) == HunterRules.SHELL_SLUG ? List.of(slugAim(user)) : spreadAims(user);
    }

    /** A player one ray picks, and the squared ray-entry distance. / 一条射线选取的玩家及其射线入射平方距离。 */
    private record RayTarget(@Nullable PlayerEntity player, double entryDistanceSquared) {
    }

    /** Nearest eligible pick on one ray. / 一条射线上的最近合格选取。 */
    private static RayTarget findTargetOnRay(PlayerEntity user, Aim aim,
                                             Function<PlayerEntity, List<Box>> hitVolumes) {
        PlayerEntity nearest = null;
        double nearestDistance = Double.POSITIVE_INFINITY;
        for (PlayerEntity candidate : user.getWorld().getPlayers()) {
            if (!isShotgunTarget(user, candidate)) {
                continue;
            }
            double distance = HitscanLagRules.entryDistanceSquared(aim.eye(), aim.end(), hitVolumes.apply(candidate));
            if (distance >= 0.0D && distance < nearestDistance) {
                nearest = candidate;
                nearestDistance = distance;
            }
        }
        return new RayTarget(nearest, nearestDistance);
    }

    /**
     * One pellet ray, read before anything is written: the players it pierced (nearest first, each with its squared
     * ray entry), whether an unconfirmed claimed player stopped it, and the interceptor that took it, if any (at most
     * one of crow, puppet, device).
     * 一条弹丸射线在任何写入之前的读取结果：它穿过的玩家（由近到远，各含射线入射平方距离）、是否被未能确认的声明玩家截停，以及
     * 取走它的拦截者（乌鸦、皮套、设备至多其一）。
     */
    private record RayOutcome(Aim aim, List<RayTarget> pierced, boolean stopped, @Nullable RayTarget crow,
                              @Nullable MagicianPlaybackEntity puppet, @Nullable SeekerDeviceEntity device) {
        @Nullable
        PlayerEntity nearest() {
            return pierced.isEmpty() ? null : pierced.get(0).player();
        }

        /** The crow's owner, nobody behind a puppet or device, else every pierced player. / 本射线的受害者。 */
        List<RayTarget> victims() {
            if (crow != null) {
                return List.of(crow);
            }
            return puppet != null || device != null ? List.of() : pierced;
        }

        boolean reachesWall() {
            return crow == null && puppet == null && device == null && pierced.isEmpty() && !stopped;
        }
    }

    /** A ray's pierced players and whether an unconfirmed claim stopped it. / 一条射线穿过的玩家与声明是否被未确认玩家截停。 */
    private record ClaimPick(List<RayTarget> victims, boolean stopped) {
    }

    /**
     * Reads one pellet ray: the pierced players (the client claim confirmed by the server), then the Raven Form crow,
     * the Magician puppet and the Seeker device, each against the ray's nearest player in the old single-shot order.
     * All three queries are read-only; {@link #fire} writes afterwards.
     * 读取一条弹丸射线：穿过的玩家（客户端声明由服务端确认），随后按旧单发顺序依次以该射线最近的玩家比较化鸦乌鸦、魔术师皮套与
     * 搜寻者设备。三项查询均为只读；由 {@link #fire} 随后写入。
     */
    private static RayOutcome readRay(ServerPlayerEntity user, Aim aim, @Nullable List<Integer> claimedIds) {
        ClaimPick pick = pickOnRay(user, aim, claimedIds);
        PlayerEntity nearest = pick.victims().isEmpty() ? null : pick.victims().get(0).player();
        BlackRavenCrowHits.ShotgunHit crow = BlackRavenCrowHits.onShotgunFired(user, nearest, aim.eye(), aim.end(),
                HunterShotgunAim.CONFIRM_BOX_EXPANSION);
        if (crow != null) {
            return new RayOutcome(aim, pick.victims(), pick.stopped(),
                    new RayTarget(crow.owner(), crow.entryDistanceSquared()), null, null);
        }
        MagicianPlaybackEntity puppet = MagicianPuppetHits.shotgunPuppetOnRay(user, nearest, aim.eye(), aim.end());
        if (puppet != null) {
            return new RayOutcome(aim, pick.victims(), pick.stopped(), null, puppet, null);
        }
        return new RayOutcome(aim, pick.victims(), pick.stopped(), null, null,
                SeekerDeviceHits.shotgunDeviceOnRay(user, nearest, aim.eye(), aim.end()));
    }

    /**
     * Server pick on one pellet ray. The client's per-ray aim claim names who its screen showed on that ray, nearest
     * first; {@link HunterShotgunAim#confirmAll} keeps every eligible claimed player whose rewound volumes, grown by
     * {@link HunterShotgunAim#CONFIRM_BOX_EXPANSION}, meet the ray, and the first one that fails stops the ray (no
     * pass-through of an unconfirmed player). Without a claim the server's own pick over the rewind window collects
     * every eligible player the ray enters; a Magician puppet proxy never reads one (see {@link #fire}).
     * 一条弹丸射线上的服务端选取。客户端对该射线的瞄准声明按由近到远列出其画面中该射线上的玩家；
     * {@link HunterShotgunAim#confirmAll} 保留回溯体积（按 {@link HunterShotgunAim#CONFIRM_BOX_EXPANSION} 扩大）与该射线相交的
     * 每个合格声明玩家，首个确认失败者截停该射线（不穿过未能确认的玩家）。无声明时服务端自身的回溯选取收集射线进入的所有合格玩家；
     * 魔术师皮套代理从不读取声明（见 {@link #fire}）。
     */
    private static ClaimPick pickOnRay(ServerPlayerEntity user, Aim aim, @Nullable List<Integer> claimedIds) {
        if (claimedIds == null) {
            List<RayTarget> victims = new ArrayList<>();
            for (PlayerEntity candidate : user.getWorld().getPlayers()) {
                if (!isShotgunTarget(user, candidate)) {
                    continue;
                }
                double entry = HitscanLagRules.entryDistanceSquared(aim.eye(), aim.end(),
                        PlayerHitboxHistory.hitVolumes(user, candidate, TARGET_BOX_EXPANSION));
                if (entry >= 0.0D) {
                    victims.add(new RayTarget(candidate, entry));
                }
            }
            victims.sort(Comparator.comparingDouble(RayTarget::entryDistanceSquared));
            return new ClaimPick(List.copyOf(victims), false);
        }
        List<PlayerEntity> claimed = new ArrayList<>(claimedIds.size());
        for (int id : claimedIds) {
            if (user.getWorld().getEntityById(id) instanceof PlayerEntity player) {
                claimed.add(player);
            }
        }
        HunterShotgunAim.Confirmation<PlayerEntity> confirmation = HunterShotgunAim.confirmAll(claimed,
                candidate -> isShotgunTarget(user, candidate),
                candidate -> HitscanLagRules.entryDistanceSquared(aim.eye(), aim.end(),
                        PlayerHitboxHistory.hitVolumes(user, candidate, HunterShotgunAim.CONFIRM_BOX_EXPANSION)));
        return new ClaimPick(confirmation.hits().stream()
                .map(hit -> new RayTarget(hit.target(), hit.entrySquared()))
                .toList(), confirmation.stopped());
    }

    /**
     * The buckshot's pellet rays (2026-10-29): {@link HunterShotgunAim#RAY_COUNT} block-clipped rays — the centre
     * first, then up/down, left/right and the four diagonals, each {@link HunterRules#SHOTGUN_SPREAD_DEGREES} off the
     * centre in yaw/pitch. The centre is the vanilla look vector, the same ray the world-target hook and the junction
     * box measure.
     * 霰弹的弹丸射线（2026-10-29）：{@link HunterShotgunAim#RAY_COUNT} 条按方块截断的射线——中心在前，然后是上下、左右与四角，
     * 各在偏航/俯仰上偏离中心 {@link HunterRules#SHOTGUN_SPREAD_DEGREES}。中心即原版视线向量，与世界目标钩子和接线箱
     * 测量的是同一条射线。
     */
    public static List<Aim> spreadAims(PlayerEntity user) {
        double spread = HunterRules.SHOTGUN_SPREAD_DEGREES;
        float yaw = user.getYaw();
        float pitch = user.getPitch();
        List<Aim> aims = new ArrayList<>(HunterShotgunAim.RAY_COUNT);
        aims.add(aimAlong(user, user.getRotationVec(1.0F), HunterRules.SHOTGUN_RANGE));
        for (double[] offset : SPREAD_OFFSETS) {
            aims.add(aimAlong(user, direction(yaw + offset[0] * spread, pitch + offset[1] * spread),
                    HunterRules.SHOTGUN_RANGE));
        }
        return aims;
    }

    /** Off-centre pellet offsets in (yaw, pitch) spread units. / 偏离中心的弹丸偏移，以（偏航、俯仰）散射单位表示。 */
    private static final double[][] SPREAD_OFFSETS = {
            {0.0D, 1.0D}, {0.0D, -1.0D}, {-1.0D, 0.0D}, {1.0D, 0.0D},
            {-1.0D, 1.0D}, {-1.0D, -1.0D}, {1.0D, 1.0D}, {1.0D, -1.0D}
    };

    /** Vanilla look direction for explicit yaw and pitch, in degrees. / 以度数表示偏航与俯仰时的原版视线方向。 */
    private static Vec3d direction(double yawDegrees, double pitchDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        double pitch = Math.toRadians(pitchDegrees);
        double cosPitch = Math.cos(pitch);
        return new Vec3d(-Math.sin(yaw) * cosPitch, -Math.sin(pitch), Math.cos(yaw) * cosPitch);
    }

    /** Eye and block-clipped end of one ray along {@code dir}. / 沿 {@code dir} 的一条射线的眼睛位置与按方块截断的终点。 */
    private static Aim aimAlong(PlayerEntity user, Vec3d dir, double range) {
        Vec3d eye = user.getEyePos();
        HitResult blockHit = wallHit(user, dir, range);
        return new Aim(eye, blockHit.getType() == HitResult.Type.MISS
                ? eye.add(dir.multiply(range))
                : blockHit.getPos());
    }

    /** The slug's centre ray at {@link HunterRules#SLUG_RANGE}. / 射程为 {@link HunterRules#SLUG_RANGE} 的独头弹中心射线。 */
    public static Aim slugAim(PlayerEntity user) {
        return aimAlong(user, user.getRotationVec(1.0F), HunterRules.SLUG_RANGE);
    }

    /** Shared by the server pick, the claim check and the client claim. / 服务端选取、声明确认与客户端声明共用。 */
    public record Aim(Vec3d eye, Vec3d end) {
    }

    /** The point of {@code aim} at the given squared distance from its eye, never beyond its end. / 弹道上距眼睛给定平方距离的点。 */
    private static Vec3d pointOnAim(Aim aim, double distanceSquared) {
        Vec3d line = aim.end().subtract(aim.eye());
        double length = line.length();
        double distance = Math.sqrt(Math.max(0.0D, distanceSquared));
        return length <= 1.0E-6D || distance >= length ? aim.end() : aim.eye().add(line.multiply(distance / length));
    }

    private static boolean isShotgunTarget(PlayerEntity user, PlayerEntity candidate) {
        return candidate != user
                && VendettaInteractionService.isOrdinaryAliveOrBoundKillerTarget(user, candidate)
                && GameFunctions.isPlayerAliveAndSurvival(candidate);
    }

    /**
     * One shot ray's block hit (COLLIDER shapes, eye to {@code range} along {@code dir}): {@link #aimAlong} clips the
     * player pick and the client claim there, and the junction-box step hits the block the centre ray lands on.
     * 一条射线的方块命中（COLLIDER 形状，沿 {@code dir} 从眼睛到 {@code range}）：{@link #aimAlong} 在此截断玩家选取与客户端
     * 声明，接线箱一步命中中心射线的落点方块。
     */
    private static HitResult wallHit(PlayerEntity user, Vec3d dir, double range) {
        Vec3d eye = user.getEyePos();
        return user.getWorld().raycast(new RaycastContext(
                eye,
                eye.add(dir.multiply(range)),
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                user
        ));
    }

    /**
     * A shot that reached the wall damages the saboteur junction box ({@code sparkdlc:junction_box}) it landed on
     * (owner decision 2026-10-21). The id filter keeps the sabotage gates off every other block; the sabotage feature
     * owns every rule (who may pry, closed and wired box, sabotage still locked, map ready) and checks them silently,
     * so a refused gate means the hit does nothing to the box. The damage is in its durability unit (hundredths of a
     * percent, 10_000 = 100%); reaching 0 opens the box like a finished pry, credited to the shooter.
     * 打到墙上的一枪会伤害其落点处的破坏者接线箱（{@code sparkdlc:junction_box}，所有者 2026-10-21 决定）。先按 id 过滤，
     * 其他方块不会进入破坏门槛；所有破坏规则（谁可撬箱、箱子关闭且已接线、破坏仍处于锁定、地图就绪）由破坏功能自行静默校验，
     * 任一门槛不通过时这次命中对箱子毫无作用。伤害使用其耐久单位（万分之一，10_000 = 100%）；耐久降至 0 时如同撬箱完成般
     * 打开箱子，并记在射手名下。
     */
    private static void hitJunctionBox(ServerPlayerEntity shooter, double range) {
        if (wallHit(shooter, shooter.getRotationVec(1.0F), range) instanceof BlockHitResult wall
                && wall.getType() == HitResult.Type.BLOCK
                && SparkDlcBlocks.JUNCTION_BOX_ID.equals(
                        Registries.BLOCK.getId(shooter.getWorld().getBlockState(wall.getBlockPos()).getBlock()))) {
            JunctionBoxService.damageByWeapon(shooter, wall.getBlockPos(), HunterRules.SHOTGUN_JUNCTION_BOX_DAMAGE);
        }
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.translatable(
                "item.sparkdlc.double_barrel_shotgun.tooltip.line1",
                getLoadedShells(stack)
        ).formatted(Formatting.GRAY));
        for (int line = 2; line <= 6; line++) {
            tooltip.add(Text.translatable(
                    "item.sparkdlc.double_barrel_shotgun.tooltip.line" + line
            ).formatted(Formatting.GRAY));
        }
        // The last two lines show the shell stack: the top (fires next) then the shell below it, like a real stack.
        // 最后两行展示弹药栈：栈顶（下一发）在上、其下的一发在后，与真实栈一致。
        String shells = getShellStack(stack);
        tooltip.add(shellTypeText(HunterRules.topShell(shells)));
        tooltip.add(shellTypeText(HunterRules.topShell(shells.substring(0, Math.max(0, shells.length() - 1)))));
        super.appendTooltip(stack, context, tooltip, type);
    }

    /** Tooltip text of one shell type. / 一种弹药的提示文本。 */
    private static Text shellTypeText(int shell) {
        return Text.translatable(shell == HunterRules.SHELL_SLUG
                        ? "item.sparkdlc.double_barrel_shotgun.tooltip.slug"
                        : shell == HunterRules.SHELL_BUCKSHOT
                        ? "item.sparkdlc.double_barrel_shotgun.tooltip.buckshot"
                        : "item.sparkdlc.double_barrel_shotgun.tooltip.empty")
                .formatted(Formatting.GRAY);
    }

    public static int getLoadedShells(ItemStack stack) {
        return getShellStack(stack).length();
    }

    /**
     * The loaded shells bottom-to-top as digit chars of {@link HunterRules#SHELL_BUCKSHOT} /
     * {@link HunterRules#SHELL_SLUG} (custom data {@code ShellStack}, 2026-10-29), cleaned by
     * {@link HunterRules#sanitizeShellStack}. {@code LoadedShells} keeps mirroring the count; an item from before the
     * stack recorded only that count, and every shell then was a buckshot.
     * 自下而上的已装填弹药，以 {@link HunterRules#SHELL_BUCKSHOT} / {@link HunterRules#SHELL_SLUG} 的数字字符表示（自定义数据
     * {@code ShellStack}，2026-10-29），经 {@link HunterRules#sanitizeShellStack} 清理。{@code LoadedShells} 仍同步记录数量；
     * 弹药栈之前的旧物品只记录该数量，当时每发都是霰弹。
     */
    public static String getShellStack(ItemStack stack) {
        NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);
        if (customData == null) {
            return "";
        }
        NbtCompound nbt = customData.copyNbt();
        if (nbt.contains(SHELL_STACK_KEY)) {
            return HunterRules.sanitizeShellStack(nbt.getString(SHELL_STACK_KEY));
        }
        return String.valueOf(HunterRules.SHELL_BUCKSHOT)
                .repeat(Math.max(0, Math.min(nbt.getInt(LOADED_SHELLS_KEY), HunterRules.MAX_SHELLS)));
    }

    /** The stack's top shell (fires next), or {@link HunterRules#SHELL_NONE}. / 栈顶弹药（下一发），空时为 NONE。 */
    public static int peekShell(ItemStack stack) {
        return HunterRules.topShell(getShellStack(stack));
    }

    /** Push one shell: the last loaded fires first. / 压入一发弹药：后装先打。 */
    static void pushShell(ItemStack stack, int shell) {
        if (shell != HunterRules.SHELL_BUCKSHOT && shell != HunterRules.SHELL_SLUG) {
            return;
        }
        setShellStack(stack, HunterRules.sanitizeShellStack(getShellStack(stack) + (char) ('0' + shell)));
    }

    /** Pop the top shell. / 弹出栈顶弹药。 */
    private static void popShell(ItemStack stack) {
        String shells = getShellStack(stack);
        if (!shells.isEmpty()) {
            setShellStack(stack, shells.substring(0, shells.length() - 1));
        }
    }

    private static void setShellStack(ItemStack stack, String shells) {
        NbtCompound nbt = getOrCreateCustomData(stack);
        nbt.putString(SHELL_STACK_KEY, shells);
        nbt.putInt(LOADED_SHELLS_KEY, shells.length());
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    private static long getReloadWindowUntil(ItemStack stack) {
        NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);
        return customData == null ? 0L : customData.copyNbt().getLong(RELOAD_WINDOW_UNTIL_KEY);
    }

    private static void setReloadWindowUntil(ItemStack stack, long worldTime) {
        NbtCompound nbt = getOrCreateCustomData(stack);
        nbt.putLong(RELOAD_WINDOW_UNTIL_KEY, worldTime);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    private static void clearReloadWindow(ItemStack stack) {
        NbtCompound nbt = getOrCreateCustomData(stack);
        nbt.remove(RELOAD_WINDOW_UNTIL_KEY);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
    }

    private static NbtCompound getOrCreateCustomData(ItemStack stack) {
        NbtComponent customData = stack.get(DataComponentTypes.CUSTOM_DATA);
        return customData == null ? new NbtCompound() : customData.copyNbt();
    }
}
