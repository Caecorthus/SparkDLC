package dev.caecorthus.sparkdlc.mixin.item.crowbar;

import dev.caecorthus.sparkdlc.item.crowbar.CrowbarRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The server's last step of a finished break ({@code tryBreakBlock}, reached after vanilla accepted the breaking
 * progress): a window mined with the crowbar is broken without drops (map glass never turns into items; the sound and
 * particles still play), and the crowbar that mined it takes its cooldown, its base (30 s, the Destruction Crowbar's
 * 10 s) or Conscience's two minutes (none in creative, like Wathe's door pry). Every other break goes on to vanilla.
 * 服务端完成破坏的最后一步（{@code tryBreakBlock}，在原版认可破坏进度之后到达）：用撬棍挖掉的窗户无掉落地破坏（地图玻璃不会
 * 变成物品；声音与粒子照常播放），挖窗户的那根撬棍进入冷却，其基础值（30 秒，破坏撬棍为 10 秒）或善良杀手的两分钟（创造模式下
 * 没有，与 Wathe 撬门一致）。其他破坏交给原版。
 */
@Mixin(ServerPlayerInteractionManager.class)
public abstract class ServerPlayerInteractionManagerCrowbarWindowMixin {
    @Shadow
    protected ServerWorld world;

    @Shadow
    @Final
    protected ServerPlayerEntity player;

    @Inject(method = "tryBreakBlock", at = @At("HEAD"), cancellable = true)
    private void sparkdlc$breakWindowWithCrowbar(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!CrowbarRules.mayMineWindow(player, world.getBlockState(pos))) {
            return;
        }
        // Read before the break: the rule above just found a crowbar in the main hand.
        // 在破坏之前读取：上面的规则刚刚确认主手里是撬棍。
        Item crowbar = CrowbarRules.mainHandCrowbar(player);
        boolean broken = world.breakBlock(pos, false, player);
        if (broken && !player.isCreative()) {
            player.getItemCooldownManager().set(crowbar,
                    SparkTraitsApi.crowbarCooldownTicks(player, CrowbarRules.cooldownTicks(crowbar)));
        }
        cir.setReturnValue(broken);
    }
}
