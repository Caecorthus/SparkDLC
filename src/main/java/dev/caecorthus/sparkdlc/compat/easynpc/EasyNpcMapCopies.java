package dev.caecorthus.sparkdlc.compat.easynpc;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.merchant.MerchantComponent;
import dev.caecorthus.sparkdlc.round.mapreset.slime.NativeSlimeWorld;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;

/**
 * Keeps the merchants of a map that are NPCs of Easy NPC ({@value #MOD_ID}). That mod remembers for a year, by UUID and
 * for the whole server, which NPCs were deleted, and removes such an NPC wherever it loads again. Every copy of a map
 * holds the same NPC under the same UUID, so a delete in one copy, even in an editing copy that is then thrown away,
 * would take the merchant out of every later round. In a copy the map decides who stands there: a merchant that loads
 * from it loses its mark first.
 *
 * <p>Easy NPC is optional and not on the compile classpath, so its public method is reached by reflection, and
 * fail-open: with an Easy NPC whose method moved, one warning is logged and nothing happens.</p>
 *
 * 保住地图中由 Easy NPC（{@value #MOD_ID}）的 NPC 充当的商人。该模组会在整个服务器范围内按 UUID 记住哪些 NPC 被删除过，为期一年，
 * 并在这样的 NPC 再次加载时将其移除。地图的每个副本都以同一 UUID 持有同一个 NPC，因此在某个副本中删除它（哪怕是随后被丢弃的编辑副本），
 * 之后每一局都会失去这个商人。在副本中由地图决定谁站在那里：从地图加载的商人会先被清除该标记。
 *
 * <p>Easy NPC 是可选模组，不在编译类路径上，因此通过反射调用它的公开方法，失败即放行：遇到方法已变动的 Easy NPC 时只记录一次警告，
 * 之后什么都不做。</p>
 */
public final class EasyNpcMapCopies {
    public static final String MOD_ID = "easy_npc";
    private static final String MANAGER_CLASS = "de.markusbordihn.easynpc.entity.NPCEntityManager";

    /** Before the default phase, where Easy NPC reads the mark. / 在默认阶段之前；Easy NPC 在默认阶段读取该标记。 */
    private static final Identifier KEEP_PHASE = SparkDLC.id("keep_map_merchant");

    // Set when a call failed, so a broken seam is logged once and then left alone. Server thread.
    // 调用失败后置位，接缝损坏时只记录一次，之后不再尝试。服务端线程。
    private static boolean failed;

    private EasyNpcMapCopies() {
    }

    public static void register() {
        if (!FabricLoader.getInstance().isModLoaded(MOD_ID)) {
            return;
        }
        MethodHandle clearDeleted;
        try {
            Class<?> manager = Class.forName(MANAGER_CLASS, false, EasyNpcMapCopies.class.getClassLoader());
            clearDeleted = MethodHandles.publicLookup().findStatic(manager, "clearNPCDeleted",
                    MethodType.methodType(void.class, UUID.class));
        } catch (ReflectiveOperationException | LinkageError failure) {
            SparkDLC.LOGGER.warn("Easy NPC's deletion record not found; a merchant deleted in one copy of a map"
                    + " disappears from all of them", failure);
            return;
        }
        ServerEntityEvents.ENTITY_LOAD.addPhaseOrdering(KEEP_PHASE, Event.DEFAULT_PHASE);
        ServerEntityEvents.ENTITY_LOAD.register(KEEP_PHASE, (entity, world) -> keep(clearDeleted, entity, world));
    }

    private static void keep(MethodHandle clearDeleted, Entity entity, ServerWorld world) {
        if (failed || !Registries.ENTITY_TYPE.getId(entity.getType()).getNamespace().equals(MOD_ID)
                || !NativeSlimeWorld.isRuntime(world) || !MerchantComponent.isMerchant(entity)) {
            return;
        }
        try {
            clearDeleted.invokeExact(entity.getUuid());
        } catch (Throwable failure) {
            failed = true;
            SparkDLC.LOGGER.warn("Easy NPC's deletion record could not be cleared; a merchant deleted in one copy of a"
                    + " map disappears from all of them", failure);
        }
    }
}
