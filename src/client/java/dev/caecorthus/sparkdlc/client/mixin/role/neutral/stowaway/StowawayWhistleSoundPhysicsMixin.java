package dev.caecorthus.sparkdlc.client.mixin.role.neutral.stowaway;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Stowaway's whistle passes through walls (owner 2026-12-12: "【吹哨】技能声音可以穿透墙体，在范围内玩家都可以听到"). The
 * server already sends it to every player within its fixed 12-block range, walls or not (vanilla {@code playSound}
 * with no excluded player; Minecraft itself never muffles a sound behind blocks). The muffling comes from Sound Physics
 * Remastered, an optional client mod of the modpack: its {@code calculateOcclusion} raycasts from the listener to the
 * source and turns every block in between into a low-pass cut and a quieter direct sound. For the whistle that
 * occlusion is 0, so it reaches the listener as in the open (reverb unchanged). {@code @Pseudo}, a bare method name
 * (one overload) and {@code require = 0} keep this inert when the mod is absent or its method changes.
 * 偷渡客的哨声可以穿透墙体（所有者 2026-12-12：“【吹哨】技能声音可以穿透墙体，在范围内玩家都可以听到”）。服务端本就把它发送
 * 给固定 12 格范围内的每名玩家，与墙体无关（原版 {@code playSound}，不排除任何玩家；Minecraft 自身从不让方块后的声音变闷）。
 * 变闷来自整合包中的可选客户端模组 Sound Physics Remastered：它的 {@code calculateOcclusion} 从听者向声源做射线检测，把中间的
 * 每个方块变成低通滤波与更小的直达声。对哨声该遮挡值为 0，因此听者听到的与空旷处相同（混响不变）。{@code @Pseudo}、裸方法名
 * （只有一个重载）与 {@code require = 0} 使该模组缺席或其方法改变时本 mixin 形同不存在。
 */
@Pseudo
@Mixin(targets = "com.sonicether.soundphysics.SoundPhysics", remap = false)
public abstract class StowawayWhistleSoundPhysicsMixin {
    @Inject(method = "calculateOcclusion", at = @At("HEAD"), cancellable = true, require = 0)
    private static void sparkdlc$whistleIgnoresWalls(Vec3d listener, Vec3d source, SoundCategory category,
            Identifier sound, CallbackInfoReturnable<Double> cir) {
        if (SparkDlcSounds.STOWAWAY_WHISTLE_ID.equals(sound)) cir.setReturnValue(0.0D);
    }
}
