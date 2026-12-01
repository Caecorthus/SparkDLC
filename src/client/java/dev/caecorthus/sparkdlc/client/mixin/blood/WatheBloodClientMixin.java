package dev.caecorthus.sparkdlc.client.mixin.blood;

import dev.caecorthus.sparkdlc.client.blood.ScavengerBlood;
import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips the spray when the corpse is a hidden one. Wathe Blood 1.1.4 decides to bleed from the mere presence of a
 * {@code PlayerBodyEntity}, and a scavenger's victim keeps its body entity — it is only hidden from rendering — so
 * without this the floor would be painted next to an invisible corpse.
 * 尸体被隐藏时跳过喷血。Wathe Blood 1.1.4 仅凭 {@code PlayerBodyEntity} 是否存在来决定喷血，而清道夫的受害者尸体实体仍在
 * ——只是不渲染——所以没有这段就会在一具看不见的尸体旁画出一滩血。
 *
 * <p>The descriptor is the one Wathe Blood 1.1.4 and 1.1.5 share: the private instance method
 * {@code howDoISpawnBlood(ClientWorld, PlayerBodyEntity, PlayerEntity, Item)}, called from the client tick when a body is
 * one tick old. 1.1.6 rewrote spawning around a Wathe event that Spark-era Wathe does not have, so it cannot load here.
 * {@code require = 0} keeps a future version with a different signature from failing the whole client.
 * 描述符是 Wathe Blood 1.1.4 与 1.1.5 共有的：私有实例方法
 * {@code howDoISpawnBlood(ClientWorld, PlayerBodyEntity, PlayerEntity, Item)}，在尸体存在满一 tick 时由客户端 tick 调用。
 * 1.1.6 把生成逻辑改写为依赖 Spark 版 Wathe 没有的事件，因此无法在此加载。{@code require = 0} 让签名不同的未来版本不会
 * 拖垮整个客户端。</p>
 */
@Pseudo
@Mixin(targets = "wathe_blood.WatheBloodClient")
public abstract class WatheBloodClientMixin {
    // An instance handler, because the target is an instance method. Mixin finds the CallbackInfo slot from the
    // target's frame (this + 4 arguments = slot 5); a static handler keeps it in slot 4, so Mixin decided the handler
    // never read it, passed null and dropped the cancellation check: blood was never skipped, and ci.cancel() threw.
    // 写成实例回调，因为目标是实例方法。Mixin 按目标的栈帧（this + 4 个参数 = 第 5 槽）定位 CallbackInfo；静态回调把它放在
    // 第 4 槽，Mixin 便认定回调从不读取它，传入 null 并省掉取消检查：血迹从未被跳过，ci.cancel() 还会抛出空指针。
    @Inject(method = "howDoISpawnBlood", at = @At("HEAD"), cancellable = true, require = 0)
    private void sparkdlc$skipHiddenBodyBlood(ClientWorld world, PlayerBodyEntity body, PlayerEntity killer, Item weapon,
                                              CallbackInfo ci) {
        if (!SparkDlcClientSettings.suppressScavengerBlood() || body == null) {
            return;
        }
        if (ScavengerBlood.isBodyHidden(world, body.getPlayerUuid())) {
            ci.cancel();
        }
    }
}
