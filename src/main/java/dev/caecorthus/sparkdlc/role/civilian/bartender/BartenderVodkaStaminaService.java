package dev.caecorthus.sparkdlc.role.civilian.bartender;

import dev.doctor4t.wathe.index.WatheAttributes;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import org.agmas.noellesroles.ModEffects;
import org.agmas.noellesroles.effect.StimulationEffect;

/**
 * Keeps NoellesRoles vodka's stamina cap from outliving its Stimulation effect. Vodka adds a temporary
 * {@code MAX_SPRINT_TIME} modifier (x500, so Wathe's cap reads 100000) and removes it only in Stimulation's own last
 * tick. Whatever else ends the effect leaves the modifier behind until the player relogs: Wathe's round start and
 * {@code resetPlayer} clear every effect, and so do a few role mechanics mid-round. With the leftover cap a finite-
 * stamina player's bar reads empty all round, round after round: stamina still refills at 0.25 a tick, but 75 of
 * 100000 is an empty bar, so it looks like stamina that never comes back after the first exhaustion (bug T-0058).
 * This drops the modifier once no Stimulation is active; it does not add vodka's crash (empty stamina + exhaustion),
 * which upstream keeps for a natural end. Wathe's next stamina tick clamps the stamina to the restored cap and syncs it.
 * 防止 NoellesRoles 伏特加的体力上限比其亢奋效果活得更久。伏特加添加一个临时的 {@code MAX_SPRINT_TIME} 修饰符（×500，
 * Wathe 读到的上限为 100000），且只在亢奋效果自身最后一刻移除。其他任何方式结束该效果都会让修饰符一直留到玩家重新登录：
 * Wathe 的开局与 {@code resetPlayer} 会清空所有效果，局中也有几种职业机制会这样做。上限残留时，有限体力玩家的体力条
 * 一局接一局始终显示为空：体力仍按每刻 0.25 恢复，但 100000 中的 75 就是空条，看起来就像第一次疲惫后体力再也回不来
 * （问题 T-0058）。这里在没有亢奋效果时移除该修饰符；不追加伏特加的副作用（体力归零 + 疲惫），上游只在自然结束时施加。
 * Wathe 的下一次体力刻会把体力夹到恢复后的上限并同步。
 */
public final class BartenderVodkaStaminaService {
    private BartenderVodkaStaminaService() {
    }

    /**
     * Wathe's ResetPlayer (effects are already cleared there): the cap goes before the next round's first stamina tick.
     * Wathe 的 ResetPlayer（此时效果已清空）：在下一局第一次体力刻之前移除上限。
     */
    public static void reset(ServerPlayerEntity player) {
        releaseOrphanedCap(player);
    }

    /**
     * END_WORLD_TICK: catches an effect cleared mid-round. Drinking adds the effect and the modifier in one call, and a
     * clear-and-restore of effects happens in one call too, so the end of the tick never sees a live drink without its
     * effect.
     * 世界 tick 末：处理局中被清掉的效果。饮用时效果与修饰符在同一调用中添加，清空再恢复效果也在同一调用中完成，因此 tick
     * 末尾不会把仍在生效的饮品误判为没有效果。
     */
    public static void tick(ServerWorld world) {
        for (ServerPlayerEntity player : world.getPlayers()) {
            releaseOrphanedCap(player);
        }
    }

    private static void releaseOrphanedCap(ServerPlayerEntity player) {
        EntityAttributeInstance cap = player.getAttributeInstance(WatheAttributes.MAX_SPRINT_TIME);
        if (cap != null
                && cap.hasModifier(StimulationEffect.VODKA_STAMINA_MODIFIER_ID)
                && !player.hasStatusEffect(ModEffects.STIMULATION)) {
            cap.removeModifier(StimulationEffect.VODKA_STAMINA_MODIFIER_ID);
        }
    }
}
