package dev.caecorthus.sparkdlc.role.neutral.pathogen;

import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenStrainComponent;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.UUID;

/**
 * Pathogen buff registration, called once from {@code RoleKitEvents}: economy, shop, the carrier tick, the Pathogen
 * Moment ({@link PathogenMomentService}), per-round cleanup and the replay lines. The items, the antidote extension, the
 * team win, the ability hooks and the outlines are wired statically (item classes, mixins, {@code PathogenClientHooks}).
 * Since 2026-12-13 a T-Virus-revived Pathogen is no longer muted, so nothing here gates chat any more.
 * 病原体增强注册，由 {@code RoleKitEvents} 调用一次：经济、商店、带毒者刻处理、病原时刻（{@link PathogenMomentService}）、
 * 单局清理与回放文本。道具、解毒剂扩展、共同胜利、技能钩子与描边为静态接入（道具类、mixin、{@code PathogenClientHooks}）。
 * 自 2026-12-13 起被 T病毒复活的病原体不再被禁言，因此这里不再拦截聊天。
 */
public final class PathogenFeatureService {
    private static boolean registered;

    private PathogenFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        PathogenEconomyService.register();
        PathogenShopService.register();
        ServerTickEvents.END_WORLD_TICK.register(VirusService::tick);
        PathogenMomentService.register();
        // Death ends carrying; the converted flag stays until the round is reset. / 死亡结束带毒；转化标记保留到重置。
        KillPlayer.AFTER.register((victim, killer, deathReason) -> VirusService.clearPlayer(victim));
        ResetPlayer.EVENT.register(PathogenFeatureService::clearPlayer);
        GameEvents.ON_FINISH_INITIALIZE.register((world, game) -> clearWorld(world));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> clearWorld(world));
        registerReplayFormatters();
    }

    private static void clearPlayer(PlayerEntity player) {
        VirusService.clearPlayer(player);
        PathogenStrainComponent.KEY.get(player).clear();
    }

    private static void clearWorld(Object world) {
        // A Virus on a platter never outlives its round. / 餐盘里的病毒不会留到下一局。
        VirusPlatterService.clearLoadedPlates();
        if (world instanceof ServerWorld serverWorld) {
            // The moment first: it takes its own Speed off the players it buffed. / 先清病原时刻：它会取下自己给的速度。
            PathogenMomentService.clearWorld(serverWorld);
            for (ServerPlayerEntity player : serverWorld.getPlayers()) {
                clearPlayer(player);
            }
        }
    }

    private static void registerReplayFormatters() {
        registerPair(VirusService.VIRUS_USED_EVENT, "replay.global.sparkdlc.pathogen_virus_used");
        registerPair(VirusService.VIRUS_SPREAD_EVENT, "replay.global.sparkdlc.pathogen_virus_spread");
        registerPair(VirusService.VIRUS_CURED_EVENT, "replay.global.sparkdlc.pathogen_virus_cured");
        registerPair(PathogenReviveService.REVIVED_EVENT, "replay.global.sparkdlc.pathogen_revived");
        registerPair(PathogenMomentService.DETONATED_EVENT, "replay.global.sparkdlc.pathogen_detonated");
        // The moment's start names the Pathogen it was counted for. / 病原时刻开始，记下计数时的病原体。
        ReplayRegistry.registerGlobalEventFormatter(PathogenMomentService.MOMENT_START_EVENT, (recorded, match, world) -> {
            NbtCompound data = recorded.data();
            UUID actor = data.containsUuid("actor") ? data.getUuid("actor") : null;
            if (actor == null) {
                return Text.translatable("replay.global.sparkdlc.pathogen_moment_start.nobody");
            }
            return Text.translatable("replay.global.sparkdlc.pathogen_moment_start",
                    ReplayGenerator.formatPlayerName(actor, ReplayGenerator.getPlayerInfoCache(match)));
        });
    }

    /** Actor and target, recorded by {@code VirusService.recordPair}. / 由 {@code VirusService.recordPair} 记录的行为者与目标。 */
    private static void registerPair(Identifier event, String key) {
        ReplayRegistry.registerGlobalEventFormatter(event, (recorded, match, world) -> {
            NbtCompound data = recorded.data();
            UUID actor = data.containsUuid("actor") ? data.getUuid("actor") : null;
            UUID target = data.containsUuid("target") ? data.getUuid("target") : null;
            if (actor == null || target == null) {
                return null;
            }
            var playerInfoCache = ReplayGenerator.getPlayerInfoCache(match);
            return Text.translatable(key,
                    ReplayGenerator.formatPlayerName(actor, playerInfoCache),
                    ReplayGenerator.formatPlayerName(target, playerInfoCache));
        });
    }
}
