package dev.caecorthus.sparkdlc.client.role.civilian.professor;

import dev.caecorthus.sparkdlc.client.instinct.InstinctViewer;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumTargetComponent;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerRules;
import dev.caecorthus.sparkdlc.role.civilian.professor.ProfessorSerumRules;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.client.WatheClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.agmas.noellesroles.Noellesroles;

/**
 * 教授试剂相关的客户端事件。
 */
public final class ProfessorSerumClientHooks {
    private static boolean registered;

    private ProfessorSerumClientHooks() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        GetInstinctHighlight.EVENT.register(ProfessorSerumClientHooks::serumInstinctHighlight);
    }

    private static GetInstinctHighlight.HighlightResult serumInstinctHighlight(Entity entity) {
        if (!(entity instanceof PlayerEntity target)) {
            return null;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        PlayerEntity localPlayer = client.player;
        if (localPlayer == null || !WatheClient.isPlayerPlayingAndAlive()) {
            return null;
        }

        ProfessorSerumTargetComponent targetComponent = ProfessorSerumTargetComponent.KEY.get(target);
        // Seeing who is under a serum is the Professor's private information, not part of using a serum: the server
        // sends the door-passing and sedative timers only to the target and to Professors
        // (ProfessorSerumTargetComponent#writeSyncPacket). It stays with the role.
        // 看见谁处于试剂效果中是教授的私有情报，不属于试剂的使用：穿门与镇静计时只由服务端发给目标本人和教授
        // （ProfessorSerumTargetComponent#writeSyncPacket）。它仍只属于该身份。
        // The viewer's disguise is resolved once per frame (InstinctViewer). / 观察者的伪装每帧只解析一次。
        InstinctViewer frame = InstinctViewer.current();
        boolean localProfessor = frame != null && (frame.game().isRole(localPlayer, Noellesroles.PROFESSOR)
                || CoronerRules.isProfessor(frame.disguiseRole()));

        if (localProfessor) {
            int color = targetComponent.highestPriorityHighlightColor();
            if (color != -1) {
                return GetInstinctHighlight.HighlightResult.always(
                        color,
                        ProfessorSerumRules.SERUM_HIGHLIGHT_PRIORITY
                );
            }
            return null;
        }

        if (targetComponent.hasInvisibility()) {
            return GetInstinctHighlight.HighlightResult.always(
                    -1,
                    ProfessorSerumRules.INVISIBILITY_SKIP_PRIORITY
            );
        }
        return null;
    }
}
