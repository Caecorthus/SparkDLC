package dev.caecorthus.sparkdlc.item.gun;

import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Rules;
import dev.caecorthus.sparkdlc.role.WeaponRay;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertTaserTargeting;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoRules;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.gun.SphinxHaoGunRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.util.hitscan.HitscanLagRules;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * What the rifle round or Sphinx Hao fist met and where it stopped. Damage uses the whole block-clipped ray
 * {@code start → end}; the trail and fist visual stop at {@code stop}. {@code victim} is the player to kill
 * (a crow's owner included), null for a miss or an absorbed shot; {@code struck} picks the fist's arrival thump
 * (a player, a crow or a puppet); {@code outright} is true when the victim was reached through a Raven Form crow,
 * whose owner the shot kills outright, as the knife does (a stand-in keeps its outcome on the pool).
 * 步枪子弹或狮身豪拳头碰到了什么、停在哪里。伤害使用方块截断后的整条射线 {@code start → end}，弹道和拳头表现停在
 * {@code stop}。{@code victim} 为要击杀的玩家（含乌鸦的主人），未命中或被吸收时为 null；{@code struck} 决定拳头到达时的
 * 击打声（玩家、乌鸦或皮套）；受害者是经由化鸦乌鸦命中时 {@code outright} 为 true，这一发直接击杀其主人，与小刀一致
 * （替身在血量池上保持其结果）。
 */
public record GunEyeRay(Vec3d start, Vec3d end, @Nullable ServerPlayerEntity victim, Vec3d stop,
                        boolean struck, boolean outright) {
    /** The condemned-only M16A4 meets only eligible condemned players and devices. / 死囚专用 M16A4 只碰合格死囚和设备。 */
    public static GunEyeRay rifle(ServerPlayerEntity shooter, ItemStack gun, double range,
                                  Predicate<ServerPlayerEntity> eligible,
                                  @Nullable Predicate<ServerPlayerEntity> onlyTargets) {
        return resolve(shooter, gun, range, false, eligible, onlyTargets);
    }

    public static GunEyeRay sphinxHaoFist(ServerPlayerEntity shooter, ItemStack gun,
                                         Predicate<ServerPlayerEntity> eligible) {
        return resolve(shooter, gun, SphinxHaoRules.GUN_RANGE, true, eligible, null);
    }

    /**
     * Nearest wins along the one rewound eye ray, in the Hunter shotgun's centre-ray order: a Raven Form crow nearer
     * than the picked player, every puppet and every breakable device is hit and its owner becomes the victim (USEC /
     * Hunter substitution, so the outcome is that owner's real kill); else a Magician puppet nearer than the player
     * and every device ends (the shot is a NO_KILL, the Magician is paid); else the Seeker seam, which asks Partygoers
     * and Bomber drones too: a nearer breakable Seeker device breaks, a Partygoer dies or a Bomber drone breaks, and
     * null comes back (NO_KILL). Read-only queries first, then exactly one write.
     * 沿唯一一条回溯眼睛射线的最近者命中，顺序与猎人猎枪中心射线一致：比所选玩家、所有皮套与所有可打坏设备都更近的化鸦乌鸦
     * 被命中，其主人成为受害者（USEC / 猎枪的替身机制，因此结果就是对该主人的真实击杀）；否则比玩家与所有设备都更近的魔术师
     * 皮套被结束（这一枪算未击杀，魔术师获得报酬）；否则进入搜寻者接缝，它同时询问派对客与轰炸者无人机：更近且可打坏的搜寻者
     * 设备被打坏、派对客死亡或轰炸者无人机被击毁，并返回 null（未击杀）。先做只读查询，然后恰好一次写入。
     */
    private static GunEyeRay resolve(ServerPlayerEntity shooter, ItemStack gun, double range, boolean fist,
                                     Predicate<ServerPlayerEntity> eligible,
                                     @Nullable Predicate<ServerPlayerEntity> onlyTargets) {
        WeaponRay ray = WeaponRay.onLook(shooter, null, range);
        Vec3d start = ray.start();
        Vec3d end = ray.end();
        double margin = fist ? SphinxHaoGunRules.HIT_MARGIN : M1903A4Rules.HIT_MARGIN;
        // Players the shooter may not affect are filtered before the nearest pick, so they are transparent; the shooter
        // aimed at its delayed client view, so the server tests rewound volumes.
        // 射手无法影响的玩家在选取最近者之前就被过滤，因此对射线透明；射手瞄准的是客户端的延迟画面，因此服务端检测回溯后的体积。
        ServerPlayerEntity picked = ControlExpertTaserTargeting.nearest(start, end, shooter.getServerWorld().getPlayers(),
                candidate -> candidate != shooter && eligible.test(candidate)
                        && (onlyTargets == null || onlyTargets.test(candidate)),
                candidate -> PlayerHitboxHistory.hitVolumes(shooter, candidate, margin));
        if (onlyTargets != null) {
            return resolveOnlyTargets(shooter, picked, start, end);
        }

        BlackRavenCrowHits.ShotgunHit crow = fist
                ? BlackRavenCrowHits.onSphinxHaoFistFired(shooter, picked, start, end, margin)
                : BlackRavenCrowHits.onM1903A4Fired(shooter, picked, start, end, margin);
        if (crow != null) {
            Vec3d stop = along(start, end, Math.sqrt(crow.entryDistanceSquared()));
            return new GunEyeRay(start, end, crow.owner(), stop, true, true);
        }
        MagicianPlaybackEntity puppet = fist
                ? MagicianPuppetHits.sphinxHaoFistPuppetOnRay(shooter, picked, start, end)
                : MagicianPuppetHits.m1903a4PuppetOnRay(shooter, picked, start, end);
        if (puppet != null) {
            Vec3d stop = entryPoint(start, end, List.of(puppet.getBoundingBox()), puppet.getBoundingBox().getCenter());
            if (fist) {
                MagicianPuppetHits.endSphinxHaoFistPuppet(shooter, gun, puppet);
            } else {
                MagicianPuppetHits.endM1903A4Puppet(shooter, gun, puppet);
            }
            return new GunEyeRay(start, end, null, stop, true, false);
        }
        SeekerDeviceEntity device = fist
                ? SeekerDeviceHits.sphinxHaoFistAbsorber(shooter, picked, range)
                : SeekerDeviceHits.m1903a4Absorber(shooter, picked, range);
        Vec3d deviceStop = device == null ? null
                : entryPoint(start, end, List.of(device.getBoundingBox()), device.getBoundingBox().getCenter());
        // Once per shot, full range: the seam also asks Partygoers and Bomber drones (cut at the first block); null
        // means a device, a Partygoer or a drone took the round or fist.
        // 每发一次、满射程：该接缝同时询问派对客与轰炸者无人机（在第一个方块处截断）；返回 null 表示设备、派对客或无人机
        // 吃下了子弹或拳头。
        ServerPlayerEntity target = fist
                ? SeekerDeviceHits.onSphinxHaoFistFired(shooter, picked, range)
                : SeekerDeviceHits.onM1903A4Fired(shooter, picked, range);
        if (target != null) {
            return new GunEyeRay(start, end, target, impactPoint(shooter, target, start, end, margin), true, false);
        }
        // A broken device stops the shot at its box; a Partygoer or drone has no position here, so the ray's end.
        // 被打坏的设备让子弹或拳头停在其箱体处；派对客或无人机在此没有位置信息，因此停在射线终点。
        boolean deviceTook = device != null && device.isRemoved();
        return new GunEyeRay(start, end, null, deviceTook ? deviceStop : end, false, false);
    }

    private static GunEyeRay resolveOnlyTargets(ServerPlayerEntity shooter, @Nullable ServerPlayerEntity picked,
                                                 Vec3d start, Vec3d end) {
        Vec3d stop = picked == null ? end : impactPoint(shooter, picked, start, end, M1903A4Rules.HIT_MARGIN);
        Vec3d device = SeekerDeviceHits.breakOnLine(shooter, start, end,
                picked == null ? Double.POSITIVE_INFINITY : start.squaredDistanceTo(stop), SeekerBreakSource.M1903A4);
        return device != null ? new GunEyeRay(start, end, null, device, false, false)
                : new GunEyeRay(start, end, picked, stop, picked != null, false);
    }

    private static Vec3d along(Vec3d start, Vec3d end, double distance) {
        Vec3d ray = end.subtract(start);
        double length = ray.length();
        return length > 0.0 ? start.add(ray.multiply(Math.min(distance, length) / length)) : start;
    }

    /** Where {@code start -> end} enters {@code volumes}, else {@code fallback}. / 射线进入体积之处，否则为备用点。 */
    private static Vec3d entryPoint(Vec3d start, Vec3d end, List<Box> volumes, Vec3d fallback) {
        double squared = HitscanLagRules.entryDistanceSquared(start, end, volumes);
        return squared >= 0.0 ? along(start, end, Math.sqrt(squared)) : fallback;
    }

    /**
     * Where the ray entered the victim's rewound volumes (what the shooter saw), else the victim's chest.
     * 射线进入受害者回溯体积之处（射手所见），否则为受害者胸口。
     */
    private static Vec3d impactPoint(ServerPlayerEntity shooter, ServerPlayerEntity victim, Vec3d start, Vec3d end,
                                     double margin) {
        return entryPoint(start, end, PlayerHitboxHistory.hitVolumes(shooter, victim, margin),
                victim.getBoundingBox().getCenter());
    }
}
