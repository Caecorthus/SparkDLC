package dev.caecorthus.sparkdlc.client.role.civilian.vendetta;

import dev.caecorthus.sparkdlc.client.item.blade.BladeClientStabs;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceRaycast;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.UseVendettaKnifeC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaKnifeRules;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaKnifeService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Resolves the release target client-side; the payload remains untrusted server input.
 *
 * <p>Body-health mode ({@code VendettaKnifeService.PROFILE}): where the Vendetta may raise a blade stance with the
 * main-hand knife ({@code BladeStance.maySharpen}), the release only sharpens it and sends nothing; the same packet
 * is sent from the raised stance by the attack key instead ({@link #register}, {@code BladeClientStabs}), at the same
 * target. An off-hand knife, which raises no stance, keeps its release.</p>
 *
 * 在客户端解析松手目标；数据包仍是不可信的服务端输入。
 *
 * <p>部位血量模式（{@code VendettaKnifeService.PROFILE}）：仇杀客能用主手的刀举起刀刃架势时（{@code BladeStance.maySharpen}），
 * 松手只是磨刀，不发送任何东西；同一个数据包改由举起的架势中的攻击键发送（{@link #register}、{@code BladeClientStabs}），
 * 目标相同。副手的刀不会举起架势，仍保留其松手。</p>
 */
public final class VendettaKnifeClientUse {
    private static boolean registered;

    private VendettaKnifeClientUse() {
    }

    /**
     * Registered once from {@code SparkDLCClient}: the stab of the raised knife, as a {@code BladeClientStabs.Stab}.
     * 由 {@code SparkDLCClient} 注册一次：举起的刀的刺击，作为 {@code BladeClientStabs.Stab}。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BladeClientStabs.register(VendettaKnifeService.PROFILE, VendettaKnifeClientUse::stab);
    }

    public static void onStoppedUsing(
            ItemStack stack,
            World world,
            LivingEntity user,
            int remainingUseTicks,
            int maxUseTicks
    ) {
        if (!world.isClient || user.isSpectator() || !(user instanceof PlayerEntity attacker)
                || SparkTraitsApi.blocksWeaponAction(attacker, stack)
                || maxUseTicks - remainingUseTicks < VendettaKnifeRules.MINIMUM_HOLD_TICKS) {
            return;
        }
        // Body-health mode: where the holder may raise a stance the release only sharpens the knife, in either hand
        // (owner 2026-12-01; the server accepts the knife's stab only from the stance, VendettaKnifeService.use).
        // 部位血量模式：持有者能举起架势时，松手只是磨刀，任一只手皆然（所有者 2026-12-01；服务端只接受从架势中刺出的一刀，
        // VendettaKnifeService.use）。
        if (BladeStance.maySharpen(attacker, VendettaKnifeService.PROFILE)) {
            return;
        }
        Entity target = aimedTarget(attacker);
        if (target != null) {
            ClientPlayNetworking.send(new UseVendettaKnifeC2SPacket(target.getId()));
        }
    }

    private static boolean stab(ClientPlayerEntity holder, ItemStack knife) {
        if (SparkTraitsApi.blocksWeaponAction(holder, knife)) {
            return false;
        }
        Entity target = aimedTarget(holder);
        if (target == null) {
            return false;
        }
        ClientPlayNetworking.send(new UseVendettaKnifeC2SPacket(target.getId()));
        return true;
    }

    /**
     * What the knife would hit, or null: for an active Vendetta her bound killer (or its Raven Form crow); for any
     * other holder (owner 2026-12-01, {@code VendettaKnifeRules.wields}) the nearest living player or crow in reach,
     * as a knife picks (a Seeker device too). / 刀会命中的目标，没有则为 null：激活的仇杀客为其绑定的杀手（或其化鸦乌鸦）；其他持有者（所有者
     * 2026-12-01，{@code VendettaKnifeRules.wields}）为距离内最近的存活玩家或乌鸦，与小刀的选靶相同。
     */
    private static @Nullable Entity aimedTarget(PlayerEntity attacker) {
        VendettaPlayerComponent component = VendettaPlayerComponent.KEY.get(attacker);
        if (!component.isActive()) {
            HitResult collision = ProjectileUtil.getCollision(
                    attacker,
                    entity -> entity instanceof PlayerEntity target && target != attacker
                            && GameFunctions.isPlayerAliveAndSurvival(target)
                            || entity instanceof BlackRavenCrowEntity
                            || entity instanceof SeekerDeviceEntity device && device.canHit()
                            && !SeekerDeviceRaycast.isOwnDevice(attacker, device),
                    VendettaKnifeRules.MAX_RANGE
            );
            return collision instanceof EntityHitResult entityHit ? entityHit.getEntity() : null;
        }
        UUID killerUuid = component.getBoundKillerUuid();
        if (killerUuid == null || !component.isKnifeAvailable()) {
            return null;
        }

        // Client targeting is feedback only; the server repeats role, UUID, distance, and sight validation.
        // 客户端瞄准仅用于反馈；服务端会重新校验身份、UUID、距离与视线。
        // The bound killer's Raven Form crow stands in for it (the server validates and resolves the owner).
        // 被绑定杀手的化鸦乌鸦可代替其本人（由服务端校验并解析为主人）。
        HitResult collision = ProjectileUtil.getCollision(
                attacker,
                entity -> entity instanceof PlayerEntity target
                        && !target.isSpectator()
                        && killerUuid.equals(target.getUuid())
                        || entity instanceof BlackRavenCrowEntity crow && crow.isOwnedBy(killerUuid),
                VendettaKnifeRules.MAX_RANGE
        );
        return collision instanceof EntityHitResult entityHit ? entityHit.getEntity() : null;
    }
}
