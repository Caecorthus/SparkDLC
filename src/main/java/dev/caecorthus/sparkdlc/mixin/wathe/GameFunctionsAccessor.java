package dev.caecorthus.sparkdlc.mixin.wathe;

import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/**
 * The mod's one accessor on Wathe's {@code GameFunctions}.
 * 本 mod 在 Wathe {@code GameFunctions} 上唯一的访问器。
 */
@Mixin(value = GameFunctions.class, remap = false)
public interface GameFunctionsAccessor {
    /**
     * Wathe's private ready list: the non-spectators standing in the ready area, i.e. the players its round start
     * deals roles to. The dual-select preview deals to exactly this list.
     * Wathe 私有的就绪名单：站在准备区内的非旁观者，也就是开局发身份的对象。双选预览发牌的对象正是这份名单。
     */
    @Invoker("getReadyPlayerList")
    static List<ServerPlayerEntity> sparkdlc$getReadyPlayerList(ServerWorld world) {
        throw new AssertionError();
    }
}
