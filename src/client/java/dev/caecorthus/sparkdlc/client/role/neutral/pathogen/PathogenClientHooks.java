package dev.caecorthus.sparkdlc.client.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.hud.corner.CornerHudStack;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.VirusCarrierComponent;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenRules;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenVisibility;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Pathogen buff outlines (Q10, Q11) and the Pathogen Moment's corner line ({@link PathogenMomentHud}, 2026-12-13).
 * A living Pathogen sees fellow Pathogens through walls at any distance and carriers in dark green with line of sight.
 * A living Toxicologist (Black Raven acting overlay and Coroner disguise included) sees carriers in green, or purple
 * when they are also poisoned, with line of sight.
 * <p>
 * Priority {@code PRIORITY_DEFAULT + 40} beats NoellesRoles' own outlines (priority 0: Pathogen lime, Toxicologist
 * poison) but stays below explicit skips (+100) and the Professor's invisibility (300). Whole-method vetoes such as
 * Fear, the never-outlined Black Raven (a police role since 2026-10-21) and the Corrupt Cop concealment still hide
 * everything. The trait instinct rules answer blue-poisoned targets for Toxicologists before this event, so a
 * blue-poisoned carrier keeps the trait colour.
 * 病原体增强描边（Q10、Q11）与病原时刻的右下角行（{@link PathogenMomentHud}，2026-12-13）。存活病原体可无视距离穿墙看到其他病原体，并在视线内以深绿看到带毒者；存活毒理学家（含黑羽鸦
 * 扮演覆盖层与验尸官伪装）在视线内以绿色看到带毒者，同时中毒时为紫色。
 * <p>
 * 优先级 {@code PRIORITY_DEFAULT + 40}：高于 NoellesRoles 自身描边（优先级 0：病原体亮绿、毒理学家中毒色），低于显式跳过
 * （+100）与教授隐身（300）。恐惧、永不被描边的黑羽鸦（2026-10-21 起为警察）、黑警隐蔽等整方法否决仍会隐藏一切。
 * 特质的本能规则在本事件之前为毒理学家处理蓝毒目标，因此蓝毒带毒者保持特质给出的颜色。
 */
public final class PathogenClientHooks {
    public static final int HIGHLIGHT_PRIORITY = GetInstinctHighlight.HighlightResult.PRIORITY_DEFAULT + 40;
    private static boolean registered;

    private PathogenClientHooks() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(PathogenClientHooks::highlight);
        // The Pathogen Moment's progress line, in the skill zone of the bottom-right HUD portal (owner 2026-12-13).
        // 病原时刻进度行，位于右下角 HUD 接口的技能区（所有者 2026-12-13）。
        CornerHudStack.register(SparkDLC.id("pathogen_moment"), CornerHudStack.Zone.SKILL, 0,
                PathogenMomentHud::render);
        PathogenMomentTargetClient.register();
    }

    private static @Nullable GetInstinctHighlight.HighlightResult highlight(Entity entity) {
        if (!(entity instanceof PlayerEntity target)) {
            return null;
        }
        PlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer == null || viewer == target || !WatheClient.isPlayerPlayingAndAlive()) {
            return null;
        }
        boolean pathogenViewer = PathogenVisibility.isPathogen(viewer);
        boolean carrier = VirusCarrierComponent.isCarrier(target);
        // Everyone but a Pathogen only ever sees carriers: skip the alive lookups for the rest of the crowd.
        // 病原体以外的人只会看到带毒者：其余人群跳过存活查询。
        if (!pathogenViewer && !carrier || !GameFunctions.isPlayerPlayingAndAlive(target)) {
            return null;
        }
        Integer color = null;
        if (pathogenViewer) {
            color = PathogenRules.pathogenViewColor(
                    PathogenVisibility.isPathogen(target), carrier, carrier && viewer.canSee(target));
        } else if (carrier && PathogenVisibility.isToxicologistViewer(viewer)) {
            color = PathogenRules.toxicologistViewColor(
                    true, PlayerPoisonComponent.KEY.get(target).poisonTicks > 0, viewer.canSee(target));
        }
        return color == null ? null : GetInstinctHighlight.HighlightResult.always(color, HIGHLIGHT_PRIORITY);
    }
}
