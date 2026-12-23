package dev.caecorthus.sparkdlc.role.killer.specter;

import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Specter feature wiring.
 * <ul>
 *   <li>Client presentation: the always-on sanity outline. The server resolves the bands in
 *       {@link SpecterPlayerComponent}; this policy only reads the owner-private synced map and the cowardice flags
 *       that are synced only to their owner and to Specters, so other viewers are unaffected.</li>
 *   <li>Round edges (Hunter trap pattern): every loaded ghost trigger is discarded when the winner is determined and
 *       again at finalize; triggers in unloaded chunks are caught by their own match-id check on load.</li>
 * </ul>
 * 幽魂功能接线。客户端表现：常驻理智描边。区间由服务端在 {@link SpecterPlayerComponent} 中判定；本策略只读取仅本人同步的映射，
 * 以及只同步给本人与幽魂的怯懦标记，其他观察者不受影响。回合节点（猎人捕兽夹模式）：判定胜负时与回合收尾时各清除一次所有已加载的
 * 鬼魂触发器；未加载区块中的触发器在加载后由自身的对局 id 检查清除。
 */
public final class SpecterFeatureService {
    private static boolean registered;

    private SpecterFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        SparkFactionApi.registerInstinctPolicy(SpecterFeatureService::instinctHighlight);
        // A player who left as a Brave and comes back after the round or their death has no Brave left.
        // 带着勇敢离开、在回合结束或自己死亡后才回来的玩家，不再保有勇敢。
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            if (!GameWorldComponent.KEY.get(player.getServerWorld()).isRunning()
                    || !GameFunctions.isPlayerPlayingAndAlive(player)) {
                SpecterEffects.clearBrave(player);
            }
        });
        GameEvents.ON_WIN_DETERMINED.register((world, game, status, neutralWinner) ->
                GhostTriggerEntity.discardAll(world));
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                GhostTriggerEntity.discardAll(serverWorld);
            }
        });
    }

    /** Only assignment resets the mark and sanity bands. / 只有分配职业时才重置标记与理智区间。 */
    public static void assignForRole(ServerPlayerEntity player, @Nullable Role role) {
        SpecterPlayerComponent.KEY.get(player).assignForRole(role);
        resetLifeState(player, role);
        if (SpecterRules.isSpecter(role)) {
            // Cowardice syncs only to its owner and Specters: a new Specter needs every current flag now.
            // 怯懦只同步给本人与幽魂：新的幽魂需要立即收到当前所有标记。
            SpecterCowardiceComponent.resyncTo(player);
        }
    }

    /** A life ending never starts a new unlock timer. / 一条命结束时不会启动新的解锁倒计时。 */
    public static void clearLifeState(ServerPlayerEntity player) {
        resetLifeState(player, null);
    }

    private static void resetLifeState(ServerPlayerEntity player, @Nullable Role role) {
        SpecterFearComponent.KEY.get(player).clear();
        SpecterSecondSkillComponent.KEY.get(player).assignForRole(role);
        SpecterCowardiceComponent.KEY.get(player).clear();
        SpecterEffects.clearBrave(player);
    }

    private static FactionInstinctPolicy.InstinctResult instinctHighlight(
            PlayerEntity viewer,
            Entity target,
            GameWorldComponent gameComponent
    ) {
        if (!(target instanceof PlayerEntity targetPlayer) || targetPlayer == viewer) {
            return null;
        }
        if (!GameFunctions.isPlayerPlayingAndAlive(viewer)
                || GameFunctions.isPlayerSpectatingOrCreative(viewer)
                || !GameFunctions.isPlayerPlayingAndAlive(targetPlayer)
                || GameFunctions.isPlayerSpectatingOrCreative(targetPlayer)) {
            return null;
        }
        // Low-sanity real-mood players see the invisible Specter through walls in the role colour.
        // 低理智的真实理智玩家可以穿墙看到隐身的幽魂，使用职业色描边。
        // The kind window has its own rule for its caster ({@link #seesKindSpecter}).
        // 善良窗口对其开启者另有规则（{@link #seesKindSpecter}）。
        if (SpecterRules.isSpecter(gameComponent.getRole(targetPlayer))
                && targetPlayer.isInvisible()
                && !SpecterOtherworldComponent.KEY.get(viewer.getWorld()).isKindCaster(targetPlayer)
                && isLowSanityViewer(viewer)) {
            return FactionInstinctPolicy.InstinctResult.show(
                    SpecterRules.COLOR,
                    false,
                    SpecterRules.LOW_SANITY_SPECTER_OUTLINE_PRIORITY
            );
        }
        if (!SpecterRules.isSpecter(gameComponent.getRole(viewer))) {
            return null;
        }
        SpecterPlayerComponent component = SpecterPlayerComponent.KEY.get(viewer);
        // The active mark outranks every sanity band: the marked body is always the role colour.
        // 生效中的标记优先于所有理智区间：被标记的身体始终使用职业色。
        if (component.isMarked(targetPlayer.getUuid())) {
            return FactionInstinctPolicy.InstinctResult.show(
                    SpecterRules.COLOR,
                    false,
                    SpecterRules.MARK_OUTLINE_PRIORITY
            );
        }
        // Cowardice reads as a valid low-sanity target: blue-purple, above the normal sanity bands.
        // 怯懦按有效的低理智目标显示：蓝紫色，优先级高于普通理智区间。
        if (SpecterCowardiceComponent.KEY.get(targetPlayer).isCoward()) {
            return FactionInstinctPolicy.InstinctResult.show(
                    SpecterRules.COWARDICE_COLOR,
                    false,
                    SpecterRules.COWARDICE_OUTLINE_PRIORITY
            );
        }
        Integer color = component.highlightColor(targetPlayer.getUuid());
        if (color == null) {
            return null;
        }
        // requiresKeybind=false: the outline is always on, through walls, per the role design.
        // requiresKeybind=false：按职业设计，描边常驻且可穿墙。
        return FactionInstinctPolicy.InstinctResult.show(color, false, SpecterRules.OUTLINE_PRIORITY);
    }

    /**
     * Whether a living {@code viewer} sees the caster of the running kind Otherworld outlined (owner 2026-12-15): the
     * Brave map-wide, everyone else within 10 blocks, whatever their sanity. It holds for every alignment, so the
     * client asks it before the effective-alignment instinct rules, which hide an invisible Conscience killer. It reads
     * only what every client has: the synced window and the viewer's own effects.
     * 存活的 {@code viewer} 是否看到当前善良里世界开启者的描边（所有者 2026-12-15）：勇敢者全图可见，其他人无论理智高低在 10 格内
     * 可见。对所有阵营都成立，因此客户端在有效阵营本能规则（会隐藏隐身的善良杀手）之前询问它。只读取每个客户端都有的数据：同步的
     * 窗口与观察者自己的效果。
     */
    public static boolean seesKindSpecter(PlayerEntity viewer, PlayerEntity specter) {
        return viewer != specter
                && SpecterOtherworldComponent.KEY.get(viewer.getWorld()).isKindCaster(specter)
                && GameFunctions.isPlayerPlayingAndAlive(viewer)
                && !GameFunctions.isPlayerSpectatingOrCreative(viewer)
                && GameFunctions.isPlayerPlayingAndAlive(specter)
                && !GameFunctions.isPlayerSpectatingOrCreative(specter)
                && (SpecterEffects.isBrave(viewer)
                || viewer.squaredDistanceTo(specter) <= SpecterRules.KIND_OUTLINE_RANGE * SpecterRules.KIND_OUTLINE_RANGE);
    }

    /**
     * Real-mood player at or below 35 sanity, or a cowardly player of any mood type. Client-side (the faction core
     * only evaluates instinct policies on the client) and only for the local viewer, whose own mood, traits and
     * cowardice are synced to it, so it uses the side-neutral {@link SpecterRules#hasRealSanityEitherSide} rather than
     * the server-typed {@link SpecterRules#hasRealSanity}; both apply the Conscience/Impostor traits and exclude active
     * Wraiths the same way.
     * 真实理智不高于 35，或任何理智类型的怯懦者。在客户端求值（阵营核心只在客户端调用本能策略），且只针对本地观察者，
     * 其本人的理智、词条与怯懦都会同步给本人，因此使用两端通用的 {@link SpecterRules#hasRealSanityEitherSide}，而非仅限服务端
     * 类型的 {@link SpecterRules#hasRealSanity}；二者以相同方式计入善良/内鬼词条并排除激活冤魂。
     */
    private static boolean isLowSanityViewer(PlayerEntity viewer) {
        if (SpecterCowardiceComponent.KEY.get(viewer).isCoward()) {
            return true;
        }
        return SpecterRules.hasRealSanityEitherSide(viewer)
                && PlayerMoodComponent.KEY.get(viewer).getMood() * 100.0F <= SpecterRules.LOW_SANITY_THRESHOLD;
    }
}
