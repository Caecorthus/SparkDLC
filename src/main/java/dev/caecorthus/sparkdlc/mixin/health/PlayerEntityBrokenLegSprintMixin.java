package dev.caecorthus.sparkdlc.mixin.health;

import dev.caecorthus.sparkdlc.health.condition.BodyConditions;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No sprinting with an impaired leg unless sedated (owner 2026-12-01): a {@code tickMovement} HEAD clear, common
 * (vanilla target, remapped), the pattern of the Seeker's lock. It runs on both sides: the owner's client has its own
 * fractures, body pool and effects synced, so it never starts the sprint the server would refuse; the server clears
 * whatever a modified client claims. With health mode off {@link BodyConditions} reports no impaired leg, so nothing
 * changes. Wathe's own sprint limit (stamina, low mood) only ever clears the sprint too, so the two never fight.
 * 腿部受损且未镇静时不能疾跑（所有者 2026-12-01）：在 {@code tickMovement} HEAD 清除疾跑，通用配置（原版目标，需重映射），
 * 沿用搜寻者锁定的写法。两端都会运行：拥有者客户端已同步自己的骨折、部位血量与效果，因此不会开始服务端会拒绝的疾跑；服务端清除
 * 修改过的客户端所声称的疾跑。血量模式关闭时 {@link BodyConditions} 报告没有受损的腿，因此一切不变。Wathe 自己的疾跑限制（体力、
 * 低心情）同样只会清除疾跑，两者互不冲突。
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityBrokenLegSprintMixin {
    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void sparkdlc$noSprintOnBrokenLeg(CallbackInfo ci) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (self.isSprinting() && BodyConditions.impairedLegCount(self) > 0 && !BodyConditions.isSedated(self)) {
            self.setSprinting(false);
        }
    }
}
