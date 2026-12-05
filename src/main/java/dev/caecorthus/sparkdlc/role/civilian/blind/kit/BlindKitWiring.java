package dev.caecorthus.sparkdlc.role.civilian.blind.kit;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindParticipants;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.event.BlackoutEffect;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import java.util.List;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.passive.AllayEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Server wiring of the Blind's kit, economy, shop, blackout exemption and lifecycle. Round start grants in an own
 * {@code ON_FINISH_INITIALIZE} phase after Wathe's default phase, where the Conscience trait's compensation has settled
 * final roles and Wathe has started the match record (the id bound here). The kit and the {@code sparkdlc:blind}
 * state are stripped on terminal death (not a Last Stand-intercepted one), reset, finalize and disconnect, and by a
 * staggered sweep for a match participant who is not playing and alive. Owner 2026-12-01: a role change strips
 * nothing, and a living participant of another role keeps and taps the cane he holds.
 * 盲人道具、经济、商店、停电豁免与生命周期的服务端接线。开局发放位于 Wathe 默认阶段之后的自有 {@code ON_FINISH_INITIALIZE}
 * 阶段：此时良知词条的补偿已确定最终身份，Wathe 也已开始对局记录（此处绑定其 id）。终结死亡（非背水一战词条拦截的死亡）、
 * 重置、局末与断线时清除道具与 {@code sparkdlc:blind} 状态，并对不在局或已死亡的对局参与者错峰清理。所有者 2026-12-01：
 * 换职业不收走任何东西，其他职业的存活参与者保留并可敲击手中的盲杖。
 */
public final class BlindKitWiring {
    static final Identifier FINISH_INITIALIZE_PHASE = SparkDLC.id("blind_finish_initialize");
    private static boolean registered;

    private BlindKitWiring() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BlindSounds.register();
        BlindShopService.register();
        BlindEconomyService.register();
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, FINISH_INITIALIZE_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(FINISH_INITIALIZE_PHASE, (world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                BlindLoadoutService.grantRoundStart(serverWorld, game);
            }
        });
        // A new Blind is granted at once; a role change away from the Blind strips nothing
        // (BlindLoadoutService.onRoleAssigned).
        // 新盲人立即获得发放；从盲人转出的职业变化不收走任何东西（BlindLoadoutService.onRoleAssigned）。
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                BlindLoadoutService.onRoleAssigned(serverPlayer, role);
            }
        });
        // A death the Last Stand trait intercepts keeps the player in play, so the kit stays; any other death strips.
        // 被背水一战词条拦截的死亡仍在局，保留道具；其余死亡一律清除。
        KillPlayer.AFTER.register((victim, killer, reason) -> {
            if (victim != null && !SparkTraitsApi.isLastStandDeathIntercepted(victim)) {
                BlindLoadoutService.strip(victim);
            }
        });
        ResetPlayer.EVENT.register(BlindLoadoutService::strip);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            if (world instanceof ServerWorld serverWorld) {
                MinecraftServer server = serverWorld.getServer();
                for (ServerPlayerEntity player : List.copyOf(server.getPlayerManager().getPlayerList())) {
                    BlindLoadoutService.strip(player);
                }
            }
        });
        ServerDisconnectCleanup.register((player, server) -> BlindLoadoutService.strip(player));
        ServerTickEvents.END_SERVER_TICK.register(BlindKitWiring::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> BlindCaneService.forgetAll());
        // Item frames, armor stands and allays would take a held bound item out of the inventory; every other entity
        // use stays untouched. Decorated pots are handled by mixin/blind/BlindKitDecoratedPotMixin, so the item use
        // still runs.
        // 物品展示框、盔甲架与悦灵会拿走手持的绑定物品；其他实体交互不受影响。饰纹陶罐由 BlindKitDecoratedPotMixin 处理，
        // 物品使用照常进行。
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) ->
                (entity instanceof ItemFrameEntity || entity instanceof ArmorStandEntity
                        || entity instanceof AllayEntity)
                        && BlindInventoryRules.isBound(player.getStackInHand(hand))
                        ? ActionResult.FAIL : ActionResult.PASS);
        BlackoutEffect.BEFORE.register(BlindKitWiring::beforeBlackoutEffect);
    }

    /**
     * External seam (Wathe blackout, server, C7): the Blind's black screen is its own view, so Wathe's blackout
     * Blindness never reaches a living, real Blind; every other player is left to the other listeners.
     * 外部接缝（Wathe 停电，服务端，C7）：盲人的黑屏是其自身视野，因此 Wathe 停电的失明效果从不施加给存活的真实盲人；
     * 其他玩家交由其他监听器决定。
     */
    private static @Nullable BlackoutEffect.BlackoutResult beforeBlackoutEffect(ServerPlayerEntity player,
                                                                               int durationTicks) {
        return BlindParticipants.isActiveBlind(player) ? BlackoutEffect.BlackoutResult.cancel() : null;
    }

    /**
     * Every server tick: an active Blind gets the role's upkeep (grant self-heal, one cane in the hotbar, cane
     * re-scan). Anyone else who tapped a cane gets only the re-scan of his running window while he is a living
     * participant, and is swept on a staggered 20-tick cadence, which strips only a match participant who is not
     * playing and alive ({@link BlindLoadoutService#stripsStray}). Cheap when idle: one role check and one map lookup
     * per player.
     * 每个服务端 tick：激活的盲人执行职业的维护（发放自愈、快捷栏一根盲杖、盲杖补扫）。其他敲击过盲杖的人只要仍是存活参与者，
     * 就只执行其进行中窗口的补扫，并按错开的 20 刻节奏清扫；清扫只收走不在局或已死亡的对局参与者
     * （{@link BlindLoadoutService#stripsStray}）。空闲时开销很低：每名玩家一次职业判断与一次映射查询。
     */
    private static void tick(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (BlindParticipants.isActiveBlind(player)) {
                BlindLoadoutService.tickHolder(player);
                BlindCaneService.tickHolder(player);
                continue;
            }
            if (BlindCaneService.hasWindow(player.getUuid()) && BlindParticipants.isLivingParticipant(player)) {
                BlindCaneService.tickHolder(player);
            }
            if (BlindKitRules.straySweepDue(player.getServerWorld().getTime(), player.getId())
                    && BlindLoadoutService.stripsStray(player)) {
                BlindLoadoutService.strip(player);
            }
        }
    }
}
