package dev.caecorthus.sparkdlc.client.mixin.item.gun;

import dev.caecorthus.sparkdlc.item.gun.DestructionDerringer;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.item.DerringerItem;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The marked derringer ({@code item.gun.DestructionDerringer}, sold by the Devil's Sister's shop) picks its target
 * within 20 blocks where Wathe's selector has 7; the id this pick resolves to is the one sent to the server. Reads the
 * held stack, never the holder's role. Priority 900 so it answers before {@code trait.MarksmanDerringerMixin}
 * (default 1000, also a cancelling HEAD inject, built on the plain derringer's 7 blocks): the police gun traits are
 * applied here on the 20-block base instead ({@code DestructionDerringer.aimRange}). The aim wrappers of other
 * features (Seeker, Magician, Black Raven, drone, Wraith) call this selector and keep whatever it returns.
 * 带标记的德林加（{@code item.gun.DestructionDerringer}，由恶魔之妹的商店出售）在 20 格内选取目标（Wathe 的判定为 7 格）；该选取
 * 解析出的 id 就是发给服务端的目标。只读取手持物品堆，从不读取持有者的职业。优先级 900，使其先于
 * {@code trait.MarksmanDerringerMixin}（默认 1000，同为可取消的 HEAD 注入，按普通德林加的 7 格计算）作答：警用枪械词条改在这里
 * 以 20 格为基数生效（{@code DestructionDerringer.aimRange}）。其他功能的瞄准包装（搜寻者、魔术师、黑鸦、无人机、幽魂）调用该
 * 判定并保留其返回值。
 */
@Mixin(value = DerringerItem.class, remap = false, priority = 900)
public abstract class DestructionDerringerAimMixin {
    @Inject(method = "getGunTarget", at = @At("HEAD"), cancellable = true)
    private static void sparkdlc$useDestructionRange(PlayerEntity user, CallbackInfoReturnable<HitResult> cir) {
        if (!SparkDlcServerConnection.isConfirmedServer() || !DestructionDerringer.is(user.getMainHandStack())) {
            return;
        }
        cir.setReturnValue(ProjectileUtil.getCollision(user,
                entity -> entity instanceof PlayerEntity player && GameFunctions.isPlayerAliveAndSurvival(player),
                DestructionDerringer.aimRange(user)));
    }
}
