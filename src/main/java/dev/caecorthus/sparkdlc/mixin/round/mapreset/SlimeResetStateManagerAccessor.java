package dev.caecorthus.sparkdlc.mixin.round.mapreset;

import java.util.Map;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Only live, dirty saved-state objects are serialized on the server thread. */
@Mixin(PersistentStateManager.class)
public interface SlimeResetStateManagerAccessor {
    @Accessor("loadedStates")
    Map<String, PersistentState> sparkdlc$resetStates();
}
