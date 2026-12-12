package dev.caecorthus.sparkdlc.client.mixin.role.civilian.veteran;

import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.veteran.VeteranRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.item.KnifeItem;
import dev.doctor4t.wathe.item.RevolverItem;
import dev.doctor4t.wathe.util.KnifeStabPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/**
 * 老兵匕首客户端无蓄力。
 *
 * <p>原版 KnifeItem#use 会设置当前使用手并播放“举刀准备”音效，松开后才发刺杀包。
 * 老兵加强要求和清道夫一样无蓄力、无举刀声，所以客户端在 use 开头直接找目标并发包，
 * 然后取消原逻辑。服务端还会收到一次右键物品包；那部分由 common 侧
 * {@code VeteranServerKnifeUseMixin} 继续拦截，避免附近其他玩家听到服务端广播的举刀声。</p>
 *
 * <p>Body-health mode (owner, 2026-11-30): where the use key is an instant sharpening
 * ({@code mixin.item.knife.KnifeItemInstantSharpenMixin}, HEAD at priority 900) that mixin answers first and this
 * handler is not reached, so no stab packet leaves from the use key; the Veteran then stabs with the attack key from
 * the stance. With health mode off, and for a holder outside the round, this handler runs as it always did.
 * 部位血量模式（所有者，2026-11-30）：当使用键属于“立刻磨好”时（{@code mixin.item.knife.KnifeItemInstantSharpenMixin}，HEAD，
 * 优先级 900），由该 mixin 先行作答，本处理器不会被执行，因此使用键不再发出刺击包；老兵随后在架势中用攻击键刺出。血量模式关闭
 * 时，以及持有者不在对局中时，本处理器一切照旧。</p>
 *
 * <p>Only on a server that confirmed the SparkDLC handshake ({@link SparkDlcServerConnection}). Wathe's own stab
 * receiver kills on the packet without checking a charge or the knife's cooldown, so on a server without the mod this
 * handler would turn the Veteran's knife into an instant kill with no cooldown.
 * 仅在通过 SparkDLC 握手确认的服务端上生效（{@link SparkDlcServerConnection}）。Wathe 原版的刺杀接收器收到包就击杀，
 * 既不检查蓄力也不检查刀的冷却，因此在未装本模组的服务端上，本处理器会让老兵的刀变成无冷却的秒杀。</p>
 */
@Mixin(KnifeItem.class)
public abstract class VeteranInstantKnifeMixin {
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$veteranInstantKnifeUse(
            World world,
            PlayerEntity user,
            Hand hand,
            CallbackInfoReturnable<TypedActionResult<ItemStack>> cir
    ) {
        if (!world.isClient) {
            return;
        }
        // The Veteran is Wathe's own role, so it exists on any Wathe server; only a confirmed SparkDLC server judges
        // this instant stab (VeteranKnifeService). Elsewhere Wathe's own charged stab runs.
        // 老兵是 Wathe 自带职业，任何 Wathe 服务端上都有；只有确认过的 SparkDLC 服务端会裁定这次即时刺杀（VeteranKnifeService）。
        // 在其他服务端上走 Wathe 原版的蓄力刺杀。
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            return;
        }

        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        if (!VeteranRules.isVeteran(game.getRole(user)) && !CoronerService.hasInstantSilentKnifeDisguise(user)) {
            return;
        }

        ItemStack itemStack = user.getStackInHand(hand);
        if (SparkTraitsApi.blocksWeaponAction(user, itemStack)) {
            cir.setReturnValue(TypedActionResult.fail(itemStack));
            return;
        }
        HitResult collision = KnifeItem.getKnifeTarget(user);
        if (collision instanceof EntityHitResult entityHitResult) {
            ClientPlayNetworking.send(new KnifeStabPayload(entityHitResult.getEntity().getId()));
        } else if (collision instanceof BlockHitResult blockHitResult) {
            Optional<PlayerEntity> sleepingPlayer = RevolverItem.findSleepingPlayerOnBed(world, blockHitResult);
            sleepingPlayer.ifPresent(target -> ClientPlayNetworking.send(new KnifeStabPayload(target.getId())));
        }

        cir.setReturnValue(TypedActionResult.success(itemStack));
    }
}
