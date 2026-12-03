package dev.caecorthus.sparkdlc.mixin.wathe;

import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.gamemode.MurderGameMode;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/**
 * The mod's one accessor on Wathe's {@code MurderGameMode}.
 * 本 mod 在 Wathe {@code MurderGameMode} 上唯一的访问器。
 */
@Mixin(value = MurderGameMode.class, remap = false)
public interface MurderGameModeAccessor {
    /**
     * Wathe's private role draw, with every hook the mod adds to it. The dual-select preview runs it once to see who
     * would get which role; while it does, the hand-out steps inside it are skipped
     * ({@code DualSelectDraw#isPreviewing}).
     * Wathe 私有的身份抽取，连同本模组加在其中的全部钩子。双选预览运行它一次，看谁会拿到哪个身份；运行期间其中的发放步骤被跳过
     * （{@code DualSelectDraw#isPreviewing}）。
     */
    @Invoker("assignRolesAndGetKillerCount")
    static int sparkdlc$assignRolesAndGetKillerCount(ServerWorld world, List<ServerPlayerEntity> players,
                                                     GameWorldComponent gameComponent) {
        throw new AssertionError();
    }
}
