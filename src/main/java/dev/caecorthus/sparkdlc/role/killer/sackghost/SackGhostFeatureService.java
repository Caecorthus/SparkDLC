package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.command.settings.RoleListCategories;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Set;

/**
 * The Sack Ghost's feature hub (one line in {@code event.RoleEvents}): wires the role's payloads and listeners at
 * start-up. The foundation part is complete; the sections marked "core stream" and "arts stream" are where the two
 * server streams add their own registrations, each in its own block so they do not collide.
 * 布袋鬼的功能总入口（{@code event.RoleEvents} 中的一行）：在启动时接好职业的数据包与监听器。地基部分已完成；标有“core stream”与
 * “arts stream”的段落是两条服务端工作线各自添加注册的位置，各占一块以免冲突。
 */
public final class SackGhostFeatureService {
    /**
     * The phase of {@code GameEvents.ON_FINISH_INITIALIZE} and of {@code RoleAssigned} in which a Sack Ghost starts,
     * after the default one. / {@code GameEvents.ON_FINISH_INITIALIZE} 与 {@code RoleAssigned} 中布袋鬼开始的阶段，位于默认阶段之后。
     */
    static final Identifier ROUND_START_PHASE = SparkDLC.id("sack_ghost_round_start");

    private static boolean registered;

    private SackGhostFeatureService() {
    }

    /** Idempotent. / 幂等。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // ---- Foundation / 地基 ----
        RoleListCategories.assign(SackGhostRules.ROLE_ID, RoleListCategories.CROSSOVER_STARRAIL);
        // Owner 2026-12-11, 2026-12-15: Conscience conflicts with every 【联动-残月】 role but the Cat Necromancer and
        // Remilia, who pass theirs to the Cat Killers and servants they make. / 所有者 2026-12-11、2026-12-15：善良与
        // 【联动-残月】职业冲突，只有猫娘召唤师与蕾米莉亚可以持有，并传给她们造出的猫娘杀手与仆从。
        SparkTraitsApi.registerRoleExcludedTraits(SackGhostRules::isSackGhost, Set.of(TraitIds.CONSCIENCE));

        PayloadTypeRegistry.playC2S().register(UseSackGhostDrawC2SPacket.ID, UseSackGhostDrawC2SPacket.CODEC);
        PayloadTypeRegistry.playC2S().register(UseSackGhostRealmC2SPacket.ID, UseSackGhostRealmC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(SackGhostRealmS2CPayload.ID, SackGhostRealmS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SackGhostEffectS2CPayload.ID, SackGhostEffectS2CPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseSackGhostDrawC2SPacket.ID,
                (payload, context) -> SackGhostService.tryDraw(context.player()));
        ServerPlayNetworking.registerGlobalReceiver(UseSackGhostRealmC2SPacket.ID,
                (payload, context) -> SackGhostRealmService.tryOpen(context.player()));

        // Whatever the role and the arts keep on a player ends with the role, Wathe's reset and the round.
        // 职业与诡物记在玩家身上的一切，随身份变更、Wathe 的重置与回合结束而清空。
        RoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof ServerPlayerEntity serverPlayer) {
                SackGhostService.reset(serverPlayer);
            }
        });
        ResetPlayer.EVENT.register(SackGhostService::reset);
        GameEvents.ON_FINISH_FINALIZE.register((world, game) -> {
            for (PlayerEntity player : world.getPlayers()) {
                if (player instanceof ServerPlayerEntity serverPlayer) {
                    SackGhostService.reset(serverPlayer);
                }
            }
        });

        // The realm's verdict is no ordinary kill: trait protections (Last Escape, Last Stand, Depression, Stands
        // Firm) do not answer it. / 里世界判死不是普通击杀：词条保护（绝处逢生、背水一战、抑郁、立场坚定）不对它作答。
        ServerLifecycleEvents.SERVER_STARTING.register(server ->
                SparkTraitsApi.registerTerminalDeathReason(SparkDlcDeathReasons.SACK_GHOST_CONDEMNED));

        SackGhostVictims.register();

        // ---- core stream: the ticker, the round start (SackGhostComponent.begin), erosion, the draw, soul devour,
        // the gun warning, the shop and the loadout. ----
        // ---- 核心部分：计时器、回合开始（SackGhostComponent.begin）、侵蚀、抽取、魂噬、枪械警示、商店与初始物品。----
        // The one ticker of the role, for every player online. / 职业唯一的计时器，面向每名在线玩家。
        ServerTickEvents.END_SERVER_TICK.register(SackGhostService::tickAll);
        // The role starts in its own phase after the default one, at the round start and on a mid-round assignment
        // alike: the roles are final, the reset listener above has run, and Wathe's own role-assigned handler, which
        // sets a killer's starting balance (100 or more) in the default phase, has had its turn, so the kit's 50 coins
        // are what stays. / 职业在默认阶段之后的独立阶段开始，回合开始与对局中途的身份分配都是如此：此时身份已最终确定，上面的
        // 重置监听器已运行，Wathe 自身在默认阶段为杀手设置初始余额（不少于 100）的身份分配处理器也已执行，因此留下的是开局物资的
        // 50 金币。
        GameEvents.ON_FINISH_INITIALIZE.addPhaseOrdering(Event.DEFAULT_PHASE, ROUND_START_PHASE);
        GameEvents.ON_FINISH_INITIALIZE.register(ROUND_START_PHASE, SackGhostService::onRoundStart);
        RoleAssigned.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, ROUND_START_PHASE);
        RoleAssigned.EVENT.register(ROUND_START_PHASE, SackGhostService::onRoleAssigned);
        // Soul devour on the default phase; the realm melee listens in a phase before it.
        // 魂噬在默认阶段；里世界近战在其之前的阶段监听。
        AttackEntityCallback.EVENT.register(SackGhostService::onAttack);
        ReplayRegistry.registerSkillFormatter(SackGhostRules.DRAW_SKILL_ID, SackGhostService::formatDrawReplay);
        SackGhostShopService.register();

        // ---- realm stream: the realm, the body, the substitute death, the protection hook, the final death and the
        // replay line. ----
        // ---- 里世界部分：里世界、本体、替死、保护钩子、终局死亡与回放记录。----
        // The realm: its melee phase, the Taotie selection veto, the marks' and the ghost's lifecycle, the replay line.
        // 里世界：近战阶段、饕餮选取否决、标记与布袋鬼的生命周期、回放记录。
        SackGhostRealmService.register();
        // Vanilla damage never touches the realm ghost or the shade (the pool's own landing asks the immunity too).
        // 原版伤害碰不到里世界鬼形态与鬼影（血量池自己的落点同样会询问该免疫）。
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(SackGhostProtection::allowDamage);
        // The form immunity's classic hook: a KillPlayer.BEFORE listener of the roles' step, after the Devil's Sister's
        // rule (immunity 20 in SparkDLC.registerProtections). Keep it the last line of this block: nothing registered
        // above may move it. / 形态免疫的原模式钩子：职业步骤中的 KillPlayer.BEFORE 监听，排在恶魔之妹的规则之后
        // （SparkDLC.registerProtections 中的第 20 项免疫）。保持为本段的最后一行：上面注册的内容不得改变其位置。
        KillPlayer.BEFORE.register(ClassicProtection.before(SackGhostProtection.PROTECTION));

        // ---- arts stream: the eight arts, the effigy, the victims' upkeep, the Shroud breakers. ----
        // ---- 诡物部分：八种诡物、草人、受害者状态维护、打破隐身的各种行为。----
        dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtFeature.register();
    }
}
