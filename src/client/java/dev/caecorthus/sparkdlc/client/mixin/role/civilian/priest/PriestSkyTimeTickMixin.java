package dev.caecorthus.sparkdlc.client.mixin.role.civilian.priest;

import dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestSkyTime;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * {@code ClientWorld#tickTime} advances the day time by writing "what the properties report + 1". While
 * {@code PriestSkyTimeMixin} adds the Priest's fast-forward to that report, the write would bake the offset into the
 * stored value every tick; for the length of this method the properties report the stored value instead
 * ({@link PriestSkyTime#readStored}). Vanilla target, remap = true.
 * {@code ClientWorld#tickTime} 以“属性报告的值 + 1”推进昼夜时间。{@code PriestSkyTimeMixin} 在该报告上叠加神父的快进时，这次写入会
 * 每 tick 把偏移固化进保存的值；因此在本方法执行期间，属性改为报告保存的原值（{@link PriestSkyTime#readStored}）。原版目标，
 * remap = true。
 */
@Mixin(ClientWorld.class)
public abstract class PriestSkyTimeTickMixin {
    @Inject(method = "tickTime", at = @At("HEAD"))
    private void sparkdlc$readStoredDayTime(CallbackInfo ci) {
        PriestSkyTime.readStored(true);
    }

    @Inject(method = "tickTime", at = @At("RETURN"))
    private void sparkdlc$readDrawnDayTime(CallbackInfo ci) {
        PriestSkyTime.readStored(false);
    }
}
