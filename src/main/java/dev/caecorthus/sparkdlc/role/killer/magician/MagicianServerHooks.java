package dev.caecorthus.sparkdlc.role.killer.magician;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** 给 Wathe mixin 和后续扩展职业复用的录制公开入口。 */
public final class MagicianServerHooks {
    private MagicianServerHooks() {}

    /** Actions follow a running recording, not the stricter ACTIVE gate for starting one.
     * 动作跟随正在进行的录制，不套用开始录制时更严格的 ACTIVE 条件。 */
    public static @Nullable MagicianPlayerComponent recording(@Nullable ServerPlayerEntity player) {
        if (player == null) {
            return null;
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        Role role = game.getRole(player);
        if (role == null || !SparkDlcRoles.MAGICIAN_ID.equals(role.identifier())
                || !game.isRunning() || !GameFunctions.isPlayerAliveAndSurvival(player)) {
            return null;
        }
        MagicianPlayerComponent state = MagicianPlayerComponent.KEY.get(player);
        return state.stage() == MagicianStage.RECORDING ? state : null;
    }

    public static void recordAttack(@Nullable ServerPlayerEntity player) {
        record(player, MagicianRecordedAction.Type.ATTACK);
    }

    public static void recordRelease(@Nullable ServerPlayerEntity player) {
        record(player, MagicianRecordedAction.Type.RELEASE_USE_ITEM);
    }

    public static void record(@Nullable ServerPlayerEntity player, MagicianRecordedAction.Type type) {
        MagicianPlayerComponent state = recording(player);
        if (state != null) {
            state.record(type);
        }
    }

    public static void recordUse(@Nullable ServerPlayerEntity player, Hand hand) {
        MagicianPlayerComponent state = recording(player);
        if (state != null) {
            state.recordUse(hand);
        }
    }

    public static void recordBlockUse(@Nullable ServerPlayerEntity player, Hand hand, BlockHitResult hit) {
        MagicianPlayerComponent state = recording(player);
        if (state != null) {
            state.recordBlockUse(hand, hit);
        }
    }

    public static void recordSwing(@Nullable ServerPlayerEntity player, Hand hand) {
        MagicianPlayerComponent state = recording(player);
        if (state != null) {
            state.recordSwing(hand);
        }
    }

    public static void recordSlot(@Nullable ServerPlayerEntity player, int slot) {
        MagicianPlayerComponent state = recording(player);
        if (state != null) {
            state.recordSlot(slot);
        }
    }

    public static boolean skipGenericUse(ItemStack stack){ return stack.isOf(dev.doctor4t.wathe.index.WatheItems.KNIFE)||stack.isOf(dev.doctor4t.wathe.index.WatheItems.REVOLVER); }
}
