package dev.caecorthus.sparkdlc.client.hooks;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.role.killer.hunter.HunterTrapDismantleHud;
import dev.caecorthus.sparkdlc.client.role.killer.hunter.HunterTrapVisibilityHelper;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterRules;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterTrapEntity;
import dev.caecorthus.sparkdlc.role.neutral.murderouswitch.rules.MurderousWitchRules;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionRules;
import dev.caecorthus.sparkdlc.role.witch.WitchInstinctPolicy;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Registers Hunter trap model loading and the Wathe instinct-outline bridge.
 * 注册猎人捕兽夹模型加载与 Wathe 本能描边桥接。
 */
public final class HunterTrapClientHooks {
    public static final Identifier HUNTER_TRAP_PLACED_MODEL_ID = SparkDLC.id("item/hunter_trap_placed");
    public static final int HIGHLIGHT_PRIORITY =
            WitchInstinctSuppressionClientHooks.SUPPRESSION_PRIORITY - 1;
    // Class-1 dismantlers outrank every other outline while the channel runs (owner 2026-11-11).
    // 第一类拆除引导期间的高亮优先级高于其他描边（所有者 2026-11-11）。
    private static final int DISMANTLER_HIGHLIGHT_PRIORITY =
            GetInstinctHighlight.HighlightResult.PRIORITY_HIGH + 10;
    private static boolean registered;

    private HunterTrapClientHooks() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ModelLoadingPlugin.register(context -> context.addModels(HUNTER_TRAP_PLACED_MODEL_ID));
        GetInstinctHighlight.EVENT.register(HunterTrapClientHooks::trapHighlight);
        GetInstinctHighlight.EVENT.register(HunterTrapClientHooks::dismantlerHighlight);
    }

    /**
     * While a class-1 player is channelling a dismantle on a trap, the Hunter sees that player outlined in the
     * Hunter's own role colour (owner 2026-11-11: never the dismantler's colour, which would tell the Hunter their
     * exact role). The trap syncs its dismantler and clears it once the presses stop, so the outline ends with the
     * channel on every client; the lookup is the per-tick set in {@link HunterTrapDismantleHud}, not a world query per
     * rendered player.
     * 第一类玩家正在引导拆除时，猎人能看到该玩家以猎人自己的职业色描边（所有者 2026-11-11：不用拆除者的职业色，否则等于把对方
     * 的具体身份告诉猎人）。夹子同步其拆除者并在按键停止后清除，因此描边在每个客户端都随引导一起结束；查询用的是
     * {@link HunterTrapDismantleHud} 每刻整理的集合，而不是每渲染一名玩家就查一次世界。
     */
    @Nullable
    private static GetInstinctHighlight.HighlightResult dismantlerHighlight(Entity target) {
        if (!(target instanceof PlayerEntity targetPlayer)
                || !HunterTrapDismantleHud.isDismantling(targetPlayer.getUuid())) {
            return null;
        }
        PlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || targetPlayer == viewer) {
            return null;
        }
        Role viewerRole = GameWorldComponent.KEY.get(viewer.getWorld()).getRole(viewer);
        if (viewerRole == null || !HunterRules.ROLE_ID.equals(viewerRole.identifier())) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.always(HunterRules.COLOR, DISMANTLER_HIGHLIGHT_PRIORITY);
    }

    @Nullable
    private static GetInstinctHighlight.HighlightResult trapHighlight(Entity target) {
        if (!(target instanceof HunterTrapEntity)) {
            return null;
        }
        PlayerEntity viewer = MinecraftClient.getInstance().player;
        // Only THROUGH_WALL gets an outline and it never depends on line of sight, so this skips the trap raycast.
        // 只有 THROUGH_WALL 才描边，它与视线无关，因此这里跳过捕兽夹射线检测。
        if (viewer == null || !HunterTrapVisibilityHelper.isVisibleThroughWalls(viewer)) {
            return null;
        }

        if (HunterTrapVisibilityHelper.usesAlwaysOnOutline(viewer)) {
            return GetInstinctHighlight.HighlightResult.always(HunterRules.COLOR, HIGHLIGHT_PRIORITY);
        }

        Role role = WitchInstinctPolicy.roleForInstinct(viewer, GameWorldComponent.KEY.get(viewer.getWorld()));
        if (role == null) {
            return null;
        }
        Identifier roleId = role.identifier();
        if (HunterRules.MURDEROUS_WITCH_ROLE_ID.equals(roleId)) {
            return GetInstinctHighlight.HighlightResult.withKeybind(
                    MurderousWitchRules.INSTINCT_COLOR,
                    HIGHLIGHT_PRIORITY
            );
        }
        // Every accomplice, special ones and the Bewitched included, shares the Grand Witch trap color.
        // 所有共犯（含特殊共犯与魔化使）与大魔女使用同一捕兽夹颜色。
        if (HunterRules.GRAND_WITCH_ROLE_ID.equals(roleId)
                || HunterRules.ACCOMPLICE_ROLE_ID.equals(roleId)
                || HunterRules.BEWITCHED_ROLE_ID.equals(roleId)
                || WitchFactionRules.isAccompliceVariantId(roleId)) {
            return GetInstinctHighlight.HighlightResult.withKeybind(
                    WitchFactionRules.NON_WITCH_INSTINCT_COLOR,
                    HIGHLIGHT_PRIORITY
            );
        }
        return null;
    }
}
