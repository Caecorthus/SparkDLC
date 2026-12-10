package dev.caecorthus.sparkdlc.client.mixin.role.civilian.priest;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestHeavenClient;
import dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestSkyTime;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The day-time fast-forward of the Priest's acceleration, as this client's drawing only. StarRailExpress's server
 * writes the world's day time every tick; SparkDLC's never does, so nothing has to be put back after the round.
 * Instead the client world's properties report their time of day plus {@code PriestHeavenClient#skyOffset}: the sky
 * angle, the sun and moon, the moon phase, the sky brightness and the light map all read it through
 * {@code getLunarTime} / {@code getTimeOfDay}. The stored value is untouched, so the server's 20-tick time update
 * just replaces it as always and the offset rides on top without a jump; the offset is 0 again with the IDLE packet or
 * a disconnect. The one reader that writes back, {@code ClientWorld#tickTime} (stored + 1 under the daylight cycle),
 * is given the stored value by {@code PriestSkyTimeTickMixin}. Wathe skips the sky dome while the train moves (except
 * at sundown), so there the fast-forward shows as the light and the fog changing. Vanilla target, remap = true.
 * 神父加速期间的昼夜快进，仅作为本客户端的绘制。StarRailExpress 的服务端每 tick 改写世界昼夜时间；SparkDLC 的服务端从不改写，因此对局
 * 结束后无需恢复任何东西。取而代之的是客户端世界的属性在报告昼夜时间时加上 {@code PriestHeavenClient#skyOffset}：天空角度、日月、月相、
 * 天空亮度与光照图都经由 {@code getLunarTime} / {@code getTimeOfDay} 读取它。保存的值不变，因此服务端每 20 tick 的时间更新照常直接
 * 替换它，偏移叠加其上而不会跳变；收到 IDLE 数据包或断开连接后偏移回到 0。唯一会回写的读取者 {@code ClientWorld#tickTime}（昼夜循环
 * 开启时写入保存值 + 1）由 {@code PriestSkyTimeTickMixin} 提供保存的原值。Wathe 在列车行驶时（日落除外）跳过天空穹顶，此时快进表现为
 * 光照与雾的变化。原版目标，remap = true。
 */
@Mixin(ClientWorld.Properties.class)
public abstract class PriestSkyTimeMixin {
    @ModifyReturnValue(method = "getTimeOfDay", at = @At("RETURN"))
    private long sparkdlc$fastForwardPriestSky(long original) {
        if (PriestSkyTime.readsStored()) {
            return original;
        }
        long offset = PriestHeavenClient.skyOffset();
        return offset == 0L ? original : original + offset;
    }
}
