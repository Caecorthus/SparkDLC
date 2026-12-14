package dev.caecorthus.sparkdlc.mixin.role.killer.bomber;

import dev.caecorthus.sparkdlc.role.killer.bomber.TimedBombService;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.bomber.BomberPlayerComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * External seam (pinned NoellesRoles {@code 1.7.6-h1.5.6-spark}), owner 2026-12-14 (炸弹客平调): once a beeping bomb has
 * been passed on ({@code BomberPlayerComponent#transferBomb} reaching its end, the only way it succeeds), the passer's
 * timed bomb shows the rest of their 20 s plant deadline again, which NoellesRoles' 3 s pass cooldown had written
 * over when they received the bomb ({@link TimedBombService#showPlantCooldown}). The deadline itself was never
 * shortened; this only keeps the display honest. Server only (the pass runs on the server).
 * 外部接缝（固定 NoellesRoles {@code 1.7.6-h1.5.6-spark}），所有者 2026-12-14（炸弹客平调）：滴滴响的炸弹传出去之后
 * （{@code BomberPlayerComponent#transferBomb} 执行到末尾，这是它成功的唯一方式），传出者的定时炸弹重新显示其 20 秒放置截止
 * 时间的剩余部分；收到炸弹时 NoellesRoles 的 3 秒传递冷却覆盖了它（{@link TimedBombService#showPlantCooldown}）。截止时刻本身
 * 从未被缩短，这里只让显示如实。仅服务端（传递在服务端执行）。
 */
@Mixin(value = BomberPlayerComponent.class, remap = false)
public abstract class TimedBombPassCooldownMixin {
    @Shadow
    @Final
    private PlayerEntity player;

    @Inject(method = "transferBomb", at = @At("TAIL"))
    private void sparkdlc$showPlantDeadlineAfterPass(PlayerEntity target, CallbackInfo ci) {
        TimedBombService.showPlantCooldown(player);
    }
}
