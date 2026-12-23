package dev.caecorthus.sparkdlc.client.role;

import dev.caecorthus.sparkdlc.client.economy.KillerTeamEconomyClientHooks;
import dev.caecorthus.sparkdlc.client.gui.OwnerInventoryPresenter;
import dev.caecorthus.sparkdlc.client.hooks.AbilityKeyBridge;
import dev.caecorthus.sparkdlc.client.hooks.DeathRayClientHooks;
import dev.caecorthus.sparkdlc.client.hooks.GrandWitchFearClientHooks;
import dev.caecorthus.sparkdlc.client.hooks.KidnapperThrowClientHooks;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindClient;
import dev.caecorthus.sparkdlc.client.role.civilian.judge.JudgeClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.savior.SaviorClient;
import dev.caecorthus.sparkdlc.client.role.civilian.savior.SaviorDomainClient;
import dev.caecorthus.sparkdlc.client.role.civilian.seeker.SeekerClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.tarotreader.TarotDivinationClientState;
import dev.caecorthus.sparkdlc.client.role.civilian.timekeeper.TimekeeperWatchClientHooks;
import dev.caecorthus.sparkdlc.client.role.jiahao.corruptcop.CorruptCopMusicController;
import dev.caecorthus.sparkdlc.client.role.killer.assassin.AssassinGuessSources;
import dev.caecorthus.sparkdlc.client.role.killer.bomber.TimedBombMarkerClientStore;
import dev.caecorthus.sparkdlc.client.role.killer.hunter.DoubleBarrelMuzzleClient;
import dev.caecorthus.sparkdlc.client.role.killer.magician.MagicianPuppetStandIn;
import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.WitchMaidenClientModule;
import dev.caecorthus.sparkdlc.client.role.neutral.criminalreasoner.CriminalReasonerClientModule;
import dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesSkillKeys;
import dev.caecorthus.sparkdlc.client.role.neutral.shadowjester.ShadowJesterShowdownMusicController;
import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawaySensesClient;
import dev.caecorthus.sparkdlc.client.sabotage.BlackoutSightClient;
import dev.caecorthus.sparkdlc.client.skill.PrimaryAbilityController;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.client.tablet.TabletHeldHud;
import dev.caecorthus.sparkdlc.client.tablet.screen.TabletClientState;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.doctor4t.wathe.client.WatheClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;

/**
 * Role ticks and resets have separate slots in client start-up: kit listeners precede traits, role sessions
 * follow them, and the ability key comes after the world hooks. These are not role-change or death resets.
 * 职业套件监听先于词条，职业会话在词条之后，共享按键晚于世界钩子。连接重置不等于换职或死亡清理。
 */
public final class RoleClientLifecycle {
    private static ClientWorld muzzleWorld;

    private RoleClientLifecycle() {
    }

    /**
     * End-of-tick listeners, the Dying Watch tooltip and the session resets of those kits.
     * 这些套件的 tick 结束监听器、濒死怀表提示与会话重置。
     */
    public static void registerKitTicksAndResets() {
        ClientTickEvents.END_CLIENT_TICK.register(CorruptCopMusicController::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client ->
                KillerTeamEconomyClientHooks.tick(client.world));
        ClientTickEvents.END_CLIENT_TICK.register(ShadowJesterShowdownMusicController::tick);
        ClientTickEvents.END_CLIENT_TICK.register(TimekeeperWatchClientHooks::tick);
        // Assassin: the ability key opens the hit list during a cooldown too (NoellesRoles only opens it when ready).
        // 刺客：冷却期间按技能键也能打开刺杀名单（NoellesRoles 只在可猜测时打开）。
        ClientTickEvents.END_CLIENT_TICK.register(AssassinGuessSources::tickAbilityKey);
        TimekeeperWatchClientHooks.registerTooltip();

        // Fabric may fire DISCONNECT on the Netty thread (channelInactive), racing the client thread that still ticks and
        // applies queued packets, so the reset runs on the client thread. JOIN (client thread, before any play packet)
        // repeats it in case MinecraftClient.disconnect dropped the queued task.
        // Fabric 可能在 Netty 线程（channelInactive）上触发 DISCONNECT，与仍在 tick 并执行排队数据包的客户端线程竞争，因此重置在
        // 客户端线程上执行。JOIN（客户端线程、任何游戏数据包之前）再重置一次，以防排队的任务被 MinecraftClient.disconnect 丢弃。
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(RoleClientLifecycle::resetRoleKitSessionState));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetRoleKitSessionState());
    }

    /** Per-connection client state that must not outlive its server (client thread only). / 不得跨服务器保留的单连接客户端状态（仅客户端线程）。 */
    private static void resetRoleKitSessionState() {
        BlackoutSightClient.reset();
        KillerTeamEconomyClientHooks.reset();
        ShadowJesterShowdownMusicController.reset();
        TimedBombMarkerClientStore.clear();
        // A stale snapshot would otherwise drive tablet outlines on the next server.
        // 否则过期快照会在下一个服务器上继续驱动平板描边。
        TabletClientState.reset();
        TabletHeldHud.reset();
    }

    /** Session state of the mod's own roles, dropped on every connection edge. / 本模组自有职业的会话状态，在每个连接节点清除。 */
    public static void registerSessionResets() {
        // Trait listeners clear the volatile confirmation earlier on login INIT and play DISCONNECT. Only a failed
        // login needs to clear it here, before handing screen and render state to the client thread.
        // 词条监听已在登录 INIT 和游戏断线时先清除确认标记。仅登录中断需在此先清标记，再将界面和渲染状态交给客户端线程。
        ClientLoginConnectionEvents.INIT.register((handler, client) ->
                onClientThread(client, RoleClientLifecycle::resetConnection));
        ClientLoginConnectionEvents.DISCONNECT.register((handler, client) -> {
            SparkDlcServerConnection.reset();
            onClientThread(client, RoleClientLifecycle::resetConnection);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                onClientThread(client, RoleClientLifecycle::resetConnection));
        // A proxy can switch backends with only JOIN. beginPlaySession in the trait listener has already kept
        // the current login's confirmation and discarded any previous backend's; do not reset that flag here.
        // 代理切换后端可能只触发 JOIN。词条监听里的 beginPlaySession 已保留本次登录的确认并丢弃旧后端标记，此处不能再清除。
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetOwnRoleSessionState());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                onClientThread(client, RoleClientLifecycle::releaseClosedWorldPlayers));
    }

    // Screen resets can grab the cursor via GLFW. Keep them inline on the client thread, before new play packets.
    // 重置界面可能通过 GLFW 抓取光标。已在客户端线程时直接执行，先于新会话的游戏数据包。
    private static void onClientThread(MinecraftClient client, Runnable reset) {
        if (client.isOnThread()) {
            reset.run();
        } else {
            client.execute(reset);
        }
    }

    private static void resetConnection() {
        resetOwnRoleSessionState();
        releaseClosedWorldPlayers();
    }

    /** Client thread: per-session state of the shared modules; never the confirmed flag. / 客户端线程：共享模块的逐会话状态；绝不包含已确认标记。 */
    private static void resetOwnRoleSessionState() {
        OwnerInventoryPresenter.reset();
        AbilityKeyBridge.reset();
        SecondaryAbilityController.reset();
        KidnapperThrowClientHooks.reset();
        DoubleBarrelMuzzleClient.reset();
        WitchMaidenClientModule.clear();
        TarotDivinationClientState.clear();
        CriminalReasonerClientModule.clear();
        JudgeClientModule.clear();
        ProphetClientModule.clear();
        SeekerClientModule.reset();
        StowawaySensesClient.reset();
        BlindClient.reset();
        SaviorDomainClient.reset();
    }

    /**
     * Connection edges (login, disconnect, join): drops client-side player references that would otherwise keep a
     * closed ClientWorld alive, namely the Magician stand-in copies, the Savior client caches (lightsaber hums and
     * held-stack state, pistol muzzle positions; {@code SaviorClient.releaseClosedWorld}) and Wathe's muzzle-position map
     * ({@code WatheClient.particleMap}, keyed by player and never cleared by Wathe). Wathe only reads and writes that
     * map on the client thread (held-item render, muzzle packet task) and never iterates it, so all of them are cleared
     * there, including when the connection event fires on Netty.
     * 连接生命周期节点（登录、断开、加入）：丢弃否则会让已关闭 ClientWorld 一直存活的客户端玩家引用，即魔术师替身副本、
     * 救世主客户端缓存（光剑嗡鸣与手持物品状态、手枪枪口位置；{@code SaviorClient.releaseClosedWorld}）与 Wathe 的枪口位置表
     * （{@code WatheClient.particleMap}，以玩家为键且 Wathe 从不清空）。Wathe 只在客户端线程（手持物品渲染、枪口数据包任务）
     * 读写该表且从不遍历它，因此它们都在该线程清理；连接事件在 Netty 线程触发时也不例外。
     */
    private static void releaseClosedWorldPlayers() {
        MagicianPuppetStandIn.reset();
        SaviorClient.releaseClosedWorld();
        // forgetMuzzles clears the same map at the end of the tick the world changed; neither covers the other (a
        // dimension change fires no connection edge, and a JOIN's muzzle packets can run before that tick ends), so
        // both stay.
        // forgetMuzzles 在世界改变的那一 tick 结束时清空同一张表；两者互不覆盖（切换维度不触发连接节点，而 JOIN 之后的枪口
        // 数据包可能在该 tick 结束前执行），因此都保留。
        clearMuzzles();
    }

    /**
     * Wathe keeps the muzzle of every gun-holding player it draws in a static map and forgets one only when that player
     * fires, so a world left behind would stay referenced through its players. The map is cleared on the client thread
     * whenever the client's world changes: a disconnect, a server switch (a proxy's reconfiguration fires no disconnect)
     * or a new dimension, whose players are all new entities.
     * Wathe 把所绘制的每个持枪玩家的枪口位置记在静态表中，只有该玩家开枪时才移除，因此离开的世界会通过其玩家一直被引用。
     * 客户端世界一旦改变就在客户端线程上清空该表：断开连接、切换服务器（代理的重新配置不会触发断开事件）或进入新维度时，
     * 其中的玩家都会是新实体。
     */
    public static void forgetMuzzles(MinecraftClient client) {
        if (client.world != muzzleWorld) {
            muzzleWorld = client.world;
            clearMuzzles();
        }
    }

    private static void clearMuzzles() {
        var muzzles = WatheClient.particleMap;
        if (muzzles != null) {
            muzzles.clear();
        }
    }

    /**
     * The end-of-tick listener of the mod's own roles. {@link PrimaryAbilityController} gives votes and duels
     * priority over the role's shared key. Exact role bindings have no priority relative to each other.
     * 本模组自有职业的 tick 结束监听器。{@link PrimaryAbilityController} 先处理投票和决斗，再处理职业共享键。
     * 真实职业绑定互斥，彼此没有优先级。
     */
    public static void registerSharedAbilityKey() {
        // Role Skill 2 of the Rival Blades (G uses the duel branch in PrimaryAbilityController).
        // 对立双刃的职业技能 2（其 G 键见 PrimaryAbilityController 的决斗分支）。
        RivalBladesSkillKeys.register();
        ClientTickEvents.END_CLIENT_TICK.register(RoleClientLifecycle::tickAbilities);
    }

    private static void tickAbilities(MinecraftClient client) {
        TarotDivinationClientState.tick(client);
        JudgeClientModule.tick(client);
        ProphetClientModule.tick(client);
        SecondaryAbilityController.tick(client);
        if (!SparkDlcServerConnection.isConfirmedServer()) {
            AbilityKeyBridge.reset();
            DeathRayClientHooks.reset();
            KidnapperThrowClientHooks.reset();
            return;
        }
        KidnapperThrowClientHooks.tick(client);
        GrandWitchFearClientHooks.tick();
        DeathRayClientHooks.tick(client);
        OwnerInventoryPresenter.tick(client);
        PrimaryAbilityController.tick(client);
    }
}
