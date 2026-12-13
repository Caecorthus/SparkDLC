package dev.caecorthus.sparkdlc.client.mixin.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenRules;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenVisibility;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusPlatterAccess;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Green dust rising from a platter the Pathogen's Virus was put on (owner 2026-12-12: 「可以被毒理看到，其他人都不行」):
 * drawn for the Toxicologist alone (who sees carriers the same way: the role, the Black Raven acting it, a Coroner in
 * its disguise), never for anyone else, spectators included. The server syncs only whether the platter is laced.
 * 放了病原体病毒的餐盘上升起的绿色微粒（所有者 2026-12-12：「可以被毒理看到，其他人都不行」）：只为毒理学家绘制（与看到带毒者的
 * 判定相同：该职业、扮演它的黑羽鸦、伪装成它的验尸官），其他任何人（包括旁观者）都看不到。服务端只同步餐盘是否放了病毒。
 */
@Environment(EnvType.CLIENT)
@Mixin(BeveragePlateBlockEntity.class)
public abstract class BeveragePlateVirusParticleMixin {
    @Unique
    private static final DustParticleEffect SPARKDLC$VIRUS_DUST = new DustParticleEffect(
            new Vector3f(
                    ((PathogenRules.LACED_PLATTER_COLOR >> 16) & 0xFF) / 255.0F,
                    ((PathogenRules.LACED_PLATTER_COLOR >> 8) & 0xFF) / 255.0F,
                    (PathogenRules.LACED_PLATTER_COLOR & 0xFF) / 255.0F
            ),
            1.0F
    );

    @Inject(method = "clientTick", at = @At("TAIL"))
    private static void sparkdlc$spawnVirusDust(
            World world,
            BlockPos pos,
            BlockState state,
            BlockEntity blockEntity,
            CallbackInfo ci
    ) {
        if (!(blockEntity instanceof VirusPlatterAccess virus)
                || !virus.sparkdlc$isVirusLaced()
                || !PathogenVisibility.isToxicologistViewer(MinecraftClient.getInstance().player)
                || world.getRandom().nextBetween(0, 20) < 17) {
            return;
        }
        double offsetX = (world.getRandom().nextDouble() - 0.5D) * 0.3D;
        double offsetZ = (world.getRandom().nextDouble() - 0.5D) * 0.3D;
        world.addParticle(
                SPARKDLC$VIRUS_DUST,
                pos.getX() + 0.5D + offsetX,
                pos.getY() + 0.2D,
                pos.getZ() + 0.5D + offsetZ,
                0.0D,
                0.15D,
                0.0D
        );
    }
}
