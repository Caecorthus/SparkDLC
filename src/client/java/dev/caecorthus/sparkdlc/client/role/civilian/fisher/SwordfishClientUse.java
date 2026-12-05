package dev.caecorthus.sparkdlc.client.role.civilian.fisher;

import dev.caecorthus.sparkdlc.client.item.blade.BladeClientStabs;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.fisher.swordfish.SwordfishRules;
import dev.caecorthus.sparkdlc.role.civilian.fisher.swordfish.SwordfishStabC2SPayload;
import dev.caecorthus.sparkdlc.role.civilian.fisher.swordfish.SwordfishStabService;
import dev.doctor4t.wathe.item.KnifeItem;
import dev.doctor4t.wathe.item.RevolverItem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

import java.util.Optional;

/**
 * Client selection only; the server owns charge validation, acceptance and consumption.
 * 客户端仅选靶；蓄力校验、命中接纳与消耗均由服务端负责。
 *
 * <p>Body-health mode ({@code SwordfishStabService.PROFILE}): where the holder may raise a blade stance
 * ({@code BladeStance.maySharpen}) the release only sharpens the fish and sends nothing; the raised fish stabs with
 * the attack key instead ({@link #register}, {@code BladeClientStabs}), at the same target and with the same
 * packet.</p>
 *
 * <p>部位血量模式（{@code SwordfishStabService.PROFILE}）：持有者能举起刀刃架势时（{@code BladeStance.maySharpen}），松手只是
 * 磨剑鱼，不发送任何东西；改由举起的剑鱼用攻击键刺出（{@link #register}、{@code BladeClientStabs}），目标与数据包都相同。</p>
 */
public final class SwordfishClientUse {
    private static boolean registered;

    private SwordfishClientUse() {
    }

    /**
     * Registered once from {@code SparkDLCClient}: the stab of the raised fish, as a {@code BladeClientStabs.Stab}.
     * 由 {@code SparkDLCClient} 注册一次：举起的剑鱼的刺击，作为 {@code BladeClientStabs.Stab}。
     */
    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BladeClientStabs.register(SwordfishStabService.PROFILE, (holder, stack) -> send(holder));
    }

    public static void onStoppedUsing(ItemStack stack, World world, LivingEntity user,
                                       int remainingUseTicks, int maxUseTicks) {
        if (!world.isClient || !(user instanceof PlayerEntity attacker) || attacker.isSpectator()
                || attacker.getActiveHand() != Hand.MAIN_HAND || attacker.getMainHandStack() != stack
                || !SwordfishRules.qualifiedHold(maxUseTicks - remainingUseTicks)
                || SparkTraitsApi.blocksWeaponAction(attacker, stack)) {
            return;
        }
        // The release of a holder who may raise a stance only sharpens the fish (body-health mode).
        // 能举起架势的持有者松手时只是磨剑鱼（部位血量模式）。
        if (BladeStance.maySharpen(attacker, SwordfishStabService.PROFILE)) {
            return;
        }
        send(attacker);
    }

    /** Sends the stab at the fish's target; false, with nothing sent, when there is none. / 向剑鱼的目标发送刺击；没有目标时返回 false 且不发送。 */
    private static boolean send(PlayerEntity attacker) {
        // Both static producers already carry the Wraith filter; the knife producer also selects nearer devices.
        // 两个静态选靶方法已有冤魂过滤；刀选靶还会优先选择更近的搜寻者设备。
        HitResult hit = KnifeItem.getKnifeTarget(attacker);
        if (hit instanceof EntityHitResult entityHit) {
            ClientPlayNetworking.send(new SwordfishStabC2SPayload(entityHit.getEntity().getId()));
            return true;
        } else if (hit instanceof BlockHitResult blockHit) {
            Optional<PlayerEntity> sleeper = RevolverItem.findSleepingPlayerOnBed(attacker.getWorld(), blockHit);
            if (sleeper.isPresent()) {
                ClientPlayNetworking.send(new SwordfishStabC2SPayload(sleeper.get().getId()));
                return true;
            }
        }
        return false;
    }
}
