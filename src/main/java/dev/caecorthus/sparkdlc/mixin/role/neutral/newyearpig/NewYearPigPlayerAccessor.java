package dev.caecorthus.sparkdlc.mixin.role.neutral.newyearpig;

import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** FakePlayer skips the vanilla tick that ends spawn protection. / 假玩家跳过了结束入服保护的原版 tick。 */
@Mixin(ServerPlayerEntity.class)
public interface NewYearPigPlayerAccessor {
    @Accessor("joinInvulnerabilityTicks")
    void sparkdlc$setJoinInvulnerabilityTicks(int ticks);
}
