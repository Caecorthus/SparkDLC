/*
 * Derived from StarRailExpress HamoonItem and HamoonClientFx at commit
 * 0b90bbfdc5e942873045db1d8da532369792826f (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.ripple;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.List;

/**
 * Server half of one Ripple use (owner 2026-12-09). The item works for whoever holds it: the gates are the round
 * (ACTIVE), the user (a living participant) and the item's own cooldown, never a role (iron rule). Every OTHER living
 * participant within 5 blocks, teammates included and walls ignored, is pulled towards the user, slowed (Slowness I,
 * 5 s) and gains 30 points of sanity. It is no attack: nobody is hurt and no protection is asked. The item is used up
 * and cools down 60 s (the same item cooldown the shop's 90 s uses).
 * 波纹之力一次使用的服务端部分（所有者 2026-12-09）。物品谁拿着谁就能用：门槛是对局（ACTIVE）、使用者（存活的参与者）与物品自身的
 * 冷却，绝不是职业（铁令）。5 格内“其他”每名存活参与者（包括队友，无视墙壁）被拉向使用者、获得缓慢 I 5 秒并提高 30% 理智。它不是
 * 攻击：没有人受伤，也不询问任何防护。物品被消耗并冷却 60 秒（与商店的 90 秒是同一个物品冷却）。
 */
public final class RippleService {
    private static final DustParticleEffect GOLD = new DustParticleEffect(new Vector3f(1.0F, 0.84F, 0.25F), 1.4F);
    private static final DustParticleEffect PALE = new DustParticleEffect(new Vector3f(1.0F, 0.97F, 0.75F), 1.1F);
    private static final int RINGS = 3;
    private static final int RING_POINTS = 28;

    private RippleService() {
    }

    /** Returns whether the Ripple was used (and used up). / 返回波纹之力是否已被使用（并消耗）。 */
    public static boolean use(ServerPlayerEntity user, ItemStack stack) {
        ServerWorld world = user.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        if (game.getGameStatus() != GameWorldComponent.GameStatus.ACTIVE
                || !RoundParticipants.ROLE_HOLDER.test(user, game)
                || user.getItemCooldownManager().isCoolingDown(SparkDlcItems.ripple())) {
            return false;
        }
        for (ServerPlayerEntity target : List.copyOf(world.getPlayers())) {
            if (target == user || !RoundParticipants.ROLE_HOLDER.test(target, game)
                    || !RippleRules.inReach(target.squaredDistanceTo(user))) {
                continue;
            }
            double[] pull = RippleRules.pullVelocity(user.getX() - target.getX(), user.getZ() - target.getZ(),
                    user.getYaw(), target.isOnGround(), target.getVelocity().y);
            target.setVelocity(pull[0], pull[1], pull[2]);
            target.velocityModified = true;
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, RippleRules.SLOWNESS_TICKS,
                    RippleRules.SLOWNESS_AMPLIFIER, false, true, true), user);
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(target);
            mood.setMood(RippleRules.moodAfter(mood.getMood()));
        }
        show(world, user.getPos());
        user.getItemCooldownManager().set(SparkDlcItems.ripple(), RippleRules.USE_COOLDOWN_TICKS);
        stack.decrement(1);
        user.getInventory().markDirty();
        user.currentScreenHandler.sendContentUpdates();
        return true;
    }

    /**
     * StarRailExpress's look, sent from the server as vanilla particles: three gold rings out to the radius (the outer
     * one gold, the inner two pale, an end-rod spark on every 4th point), one flash, a 24-spark burst and the beacon's
     * activation sound, pitched up.
     * 残月的外观，由服务端以原版粒子发送：三圈金环直到半径处（最外圈金色，里面两圈浅色，每第 4 个点一颗末地烛火花），一次闪光，
     * 24 颗火花的迸发，以及调高音调的信标激活音。
     */
    private static void show(ServerWorld world, Vec3d feet) {
        Vec3d origin = feet.add(0.0D, 1.0D, 0.0D);
        for (int ring = 1; ring <= RINGS; ring++) {
            double radius = RippleRules.RADIUS * ring / RINGS;
            double y = origin.y + 0.05D * ring;
            for (int point = 0; point < RING_POINTS; point++) {
                double angle = Math.PI * 2.0D * point / RING_POINTS + ring * 0.35D;
                double x = origin.x + Math.cos(angle) * radius;
                double z = origin.z + Math.sin(angle) * radius;
                world.spawnParticles(ring == RINGS ? GOLD : PALE, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                if (point % 4 == 0) {
                    world.spawnParticles(ParticleTypes.END_ROD, x, y + 0.35D, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                }
            }
        }
        world.spawnParticles(ParticleTypes.FLASH, origin.x, origin.y + 0.6D, origin.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        world.spawnParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z, 24, 0.6D, 0.4D, 0.6D, 0.08D);
        world.playSound(null, feet.x, feet.y, feet.z, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.8F,
                1.4F);
    }
}
