package dev.caecorthus.sparkdlc.client;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.role.neutral.dualfaced.DualFacedClient;
import dev.caecorthus.sparkdlc.SparkDlcParticles;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.achievement.AchievementGalaxy;
import dev.caecorthus.sparkdlc.client.health.WeaponDamageTooltips;
import dev.caecorthus.sparkdlc.client.health.condition.BodyConditionClient;
import dev.caecorthus.sparkdlc.client.health.condition.WatheBloodRequirement;
import dev.caecorthus.sparkdlc.client.health.spectator.SpectatorHealthHud;
import dev.caecorthus.sparkdlc.client.achievement.AchievementAdvancements;
import dev.caecorthus.sparkdlc.client.achievement.AchievementClientState;
import dev.caecorthus.sparkdlc.client.block.ShiningNeonPillarClient;
import dev.caecorthus.sparkdlc.client.block.vending.VendingMachineClient;
import dev.caecorthus.sparkdlc.client.config.SparkDlcConfigManager;
import dev.caecorthus.sparkdlc.client.creative.NoellesCreativeEntries;
import dev.caecorthus.sparkdlc.client.economy.RoleEconomyClientHooks;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookClientState;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookInventoryButton;
import dev.caecorthus.sparkdlc.client.guidebook.GuidebookResources;
import dev.caecorthus.sparkdlc.client.hooks.HunterTrapClientHooks;
import dev.caecorthus.sparkdlc.client.hooks.OrthopedistClientHooks;
import dev.caecorthus.sparkdlc.client.hooks.ProphetCorpseHighlightClientHooks;
import dev.caecorthus.sparkdlc.client.hooks.AbilityKeyBridge;
import dev.caecorthus.sparkdlc.client.hooks.WitchCohortClientHooks;
import dev.caecorthus.sparkdlc.client.hooks.WitchInstinctSuppressionClientHooks;
import dev.caecorthus.sparkdlc.client.hooks.WitchPoisonVisionClientHooks;
import dev.caecorthus.sparkdlc.client.hud.charge.ChargeIndicatorHud;
import dev.caecorthus.sparkdlc.client.item.blade.BladeStanceClient;
import dev.caecorthus.sparkdlc.client.item.pistol.PistolLeftClick;
import dev.caecorthus.sparkdlc.client.item.knife.WatheKnifeClient;
import dev.caecorthus.sparkdlc.client.input.InstinctKeyController;
import dev.caecorthus.sparkdlc.client.instinct.InstinctViewer;
import dev.caecorthus.sparkdlc.client.item.CapsuleClient;
import dev.caecorthus.sparkdlc.client.item.FlashlightModelClient;
import dev.caecorthus.sparkdlc.client.item.M67Client;
import dev.caecorthus.sparkdlc.client.item.PerfumerItemsClient;
import dev.caecorthus.sparkdlc.client.item.m16a4.M16A4Client;
import dev.caecorthus.sparkdlc.client.item.m1903a4.M1903A4Client;
import dev.caecorthus.sparkdlc.client.legacy.LegacyClientNames;
import dev.caecorthus.sparkdlc.client.net.ClientPlaySessions;
import dev.caecorthus.sparkdlc.client.net.SparkDlcClientPackets;
import dev.caecorthus.sparkdlc.client.net.version.SparkDlcClientVersionHandshake;
import dev.caecorthus.sparkdlc.client.ponder.PonderSupport;
import dev.caecorthus.sparkdlc.client.record.MatchRecordClient;
import dev.caecorthus.sparkdlc.client.render.ClientFrame;
import dev.caecorthus.sparkdlc.client.render.LocalViewerSnapshot;
import dev.caecorthus.sparkdlc.client.render.WraithClientState;
import dev.caecorthus.sparkdlc.client.render.entity.BananaPeelRenderer;
import dev.caecorthus.sparkdlc.client.render.entity.HunterTrapEntityRenderer;
import dev.caecorthus.sparkdlc.client.render.entity.NinjaGrapplingHookEntityRenderer;
import dev.caecorthus.sparkdlc.client.replay.ReplayClient;
import dev.caecorthus.sparkdlc.client.role.RoleClientLifecycle;
import dev.caecorthus.sparkdlc.client.role.civilian.apprentice.ApprenticeClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.athlete.AthleteClient;
import dev.caecorthus.sparkdlc.client.role.civilian.attendant.flashlight.FlashlightLights;
import dev.caecorthus.sparkdlc.client.role.civilian.attendant.flashlight.FlashlightRenderer;
import dev.caecorthus.sparkdlc.client.role.civilian.blind.BlindClient;
import dev.caecorthus.sparkdlc.client.role.civilian.bodyguard.BodyguardClient;
import dev.caecorthus.sparkdlc.client.role.civilian.controlexpert.ControlExpertStatusHud;
import dev.caecorthus.sparkdlc.client.role.civilian.controlexpert.ControlExpertStunClient;
import dev.caecorthus.sparkdlc.client.role.civilian.coroner.CoronerClientHooks;
import dev.caecorthus.sparkdlc.client.role.civilian.demonhunter.DemonHunterSniffClientHooks;
import dev.caecorthus.sparkdlc.client.role.civilian.discoverer.DiscovererClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.maidsakuya.MaidSakuyaClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.engineer.EngineerClientHooks;
import dev.caecorthus.sparkdlc.client.role.civilian.fisher.FisherClient;
import dev.caecorthus.sparkdlc.client.role.civilian.hanna.HannaClient;
import dev.caecorthus.sparkdlc.client.role.civilian.judge.JudgeClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.junker.JunkerClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.knight.KnightDuelClient;
import dev.caecorthus.sparkdlc.client.role.civilian.knight.KnightSwordClient;
import dev.caecorthus.sparkdlc.client.role.civilian.medium.MediumClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.noa.NoaClient;
import dev.caecorthus.sparkdlc.client.role.civilian.perfumer.PerfumerClientHooks;
import dev.caecorthus.sparkdlc.client.role.civilian.professor.ProfessorSerumClientHooks;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.recruit.RecruitClientPresentation;
import dev.caecorthus.sparkdlc.client.role.civilian.savior.SaviorClient;
import dev.caecorthus.sparkdlc.client.role.civilian.seeker.SeekerClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.sherry.SherryClient;
import dev.caecorthus.sparkdlc.client.role.civilian.spiritualist.SpiritPossessionClient;
import dev.caecorthus.sparkdlc.client.role.civilian.undercover.UndercoverClient;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecClientModule;
import dev.caecorthus.sparkdlc.client.role.civilian.vendetta.VendettaKnifeModelLoadingPlugin;
import dev.caecorthus.sparkdlc.client.role.civilian.waiter.WaiterTaskRevealClientHooks;
import dev.caecorthus.sparkdlc.client.role.jiahao.corruptcop.CorruptCopClientHooks;
import dev.caecorthus.sparkdlc.client.role.jiahao.insider.InsiderClient;
import dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao.SphinxHaoClient;
import dev.caecorthus.sparkdlc.client.role.killer.bandit.BanditRevolverClient;
import dev.caecorthus.sparkdlc.client.role.killer.bellringer.BellRingerClient;
import dev.caecorthus.sparkdlc.client.role.killer.blackraven.BlackRavenClientModule;
import dev.caecorthus.sparkdlc.client.role.killer.blackraven.crow.BlackRavenCrowClient;
import dev.caecorthus.sparkdlc.client.role.killer.blackraven.crow.BlackRavenCrowWorldClient;
import dev.caecorthus.sparkdlc.client.role.killer.bomber.BomberDroneClient;
import dev.caecorthus.sparkdlc.client.role.killer.bomber.TimedBombMarkerClientStore;
import dev.caecorthus.sparkdlc.client.role.killer.hiro.HiroClientModule;
import dev.caecorthus.sparkdlc.client.role.killer.hunter.DoubleBarrelMuzzleClient;
import dev.caecorthus.sparkdlc.client.role.killer.hunter.HunterTrapDismantleHud;
import dev.caecorthus.sparkdlc.client.role.killer.magician.MagicianPlaybackEntityRenderer;
import dev.caecorthus.sparkdlc.client.role.killer.morphling.MorphlingClientHooks;
import dev.caecorthus.sparkdlc.client.role.killer.ninja.NinjaGrappleClientPull;
import dev.caecorthus.sparkdlc.client.role.killer.partyanimal.PartyBalloonClientHooks;
import dev.caecorthus.sparkdlc.client.role.killer.partyanimal.PartyAnimalSelfBuzzClient;
import dev.caecorthus.sparkdlc.client.role.killer.partyanimal.PartygoerClientHooks;
import dev.caecorthus.sparkdlc.client.role.killer.partyanimal.PartygoerInstinctClientHooks;
import dev.caecorthus.sparkdlc.client.role.killer.specter.SpecterClientModule;
import dev.caecorthus.sparkdlc.client.role.killer.timestealer.TimeStealerClient;
import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.MiniWitherClient;
import dev.caecorthus.sparkdlc.client.role.killer.witchmaiden.WitchMaidenClientModule;
import dev.caecorthus.sparkdlc.client.role.neutral.criminalreasoner.CriminalReasonerClientModule;
import dev.caecorthus.sparkdlc.client.role.neutral.ferryman.FerrymanClient;
import dev.caecorthus.sparkdlc.client.role.neutral.jester.JesterMomentGrayscaleLifecycle;
import dev.caecorthus.sparkdlc.client.role.neutral.koko.KokoClient;
import dev.caecorthus.sparkdlc.client.role.neutral.pathogen.PathogenClientHooks;
import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawaySensesClient;
import dev.caecorthus.sparkdlc.client.role.neutral.stowaway.StowawaySkillsClient;
import dev.caecorthus.sparkdlc.client.role.neutral.taotie.TaotieHeadClientHooks;
import dev.caecorthus.sparkdlc.client.role.neutral.vulture.SkateboardClient;
import dev.caecorthus.sparkdlc.client.role.neutral.vulture.VultureSuperCurseClientHooks;
import dev.caecorthus.sparkdlc.client.role.witch.abysslistener.AbyssListenerClient;
import dev.caecorthus.sparkdlc.client.role.witch.bewitched.BewitchedClientPresentation;
import dev.caecorthus.sparkdlc.client.role.witch.grandwitch.GrandWitchClientModule;
import dev.caecorthus.sparkdlc.client.role.witch.potiongunner.PotionGunnerClient;
import dev.caecorthus.sparkdlc.client.role.witch.potiongunner.PotionShellEntityRenderer;
import dev.caecorthus.sparkdlc.client.role.witch.riftwalker.RiftwalkerClient;
import dev.caecorthus.sparkdlc.client.round.RevivalOfferClient;
import dev.caecorthus.sparkdlc.client.round.mapreset.MapResetHud;
import dev.caecorthus.sparkdlc.client.hud.rolecard.RoleCardHud;
import dev.caecorthus.sparkdlc.client.hud.rolecard.RoleCardState;
import dev.caecorthus.sparkdlc.client.sabotage.SabotageClient;
import dev.caecorthus.sparkdlc.client.sabotage.linesight.BlackoutLineSightWiring;
import dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityController;
import dev.caecorthus.sparkdlc.client.tablet.TabletChatNotifier;
import dev.caecorthus.sparkdlc.client.tablet.TabletClientHighlights;
import dev.caecorthus.sparkdlc.client.tablet.TabletHeldHud;
import dev.caecorthus.sparkdlc.client.trait.audio.DepressionRageLoopController;
import dev.caecorthus.sparkdlc.client.trait.audio.FinalMomentMusicController;
import dev.caecorthus.sparkdlc.client.trait.hud.DepressionHud;
import dev.caecorthus.sparkdlc.client.trait.instinct.InstinctViewerContext;
import dev.caecorthus.sparkdlc.client.trait.killer.BluePoisonMarkerClientStore;
import dev.caecorthus.sparkdlc.client.trait.killer.NewKillerTraitsClient;
import dev.caecorthus.sparkdlc.client.world.LoadedEntities;
import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.vision.FactionCohortRules;
import dev.caecorthus.sparkdlc.faction.vision.FactionInstinctRules;
import dev.caecorthus.sparkdlc.net.version.SparkDlcServerConnection;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertEntities;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelRules;
import dev.caecorthus.sparkdlc.role.civilian.saint.flash.HolyFlashEntities;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterEntities;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithParticipationRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionGunnerEntities;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandFinalMomentService;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.ratatouille.client.util.ambience.AmbienceUtil;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import dev.doctor4t.wathe.api.event.AllowPlayerChat;
import dev.doctor4t.wathe.api.event.CanSeePoison;
import dev.doctor4t.wathe.api.event.GetInstinctHighlight;
import dev.doctor4t.wathe.api.event.ShouldAllowSuppressedKey;
import dev.doctor4t.wathe.api.event.ShouldShowCohort;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.particle.PoisonParticle;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.render.entity.FlyingItemEntityRenderer;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client entrypoint of SparkDLC, and the whole client start-up of the mod: {@link #onInitializeClient} is the list of
 * steps, each named for what it registers.
 *
 * <p><b>The order of the steps and of the calls inside them is behaviour, not layout</b>, for the reasons given on
 * {@link dev.caecorthus.sparkdlc.SparkDLC}. On the client the order-sensitive registrations are the instinct
 * highlight, cohort, chat and suppressed-key listeners, the HUD layers (drawn in registration order), the session
 * resets on JOIN and DISCONNECT, the end-of-tick listeners and the Role Skill 2 key, which keeps the first handler
 * registered for a role: the role kits register theirs before the mod's own roles do. The sequence is the one the
 * mod had as five separate mods started in mod-id order (settings, guidebook and achievements first, then faction
 * and replay, the kits of the Wathe and NoellesRoles roles, traits, and the mod's own roles), and
 * {@code ./gradlew runClientAudit -PstartupOrderDump=<dir>} writes it down so that two builds can be compared.</p>
 *
 * SparkDLC 的客户端入口，也是本模组客户端的全部启动流程：{@link #onInitializeClient} 是步骤清单，各步骤以注册内容命名。
 *
 * <p><b>步骤之间以及步骤内部调用的顺序属于行为，而不是排版</b>，原因见 {@link dev.caecorthus.sparkdlc.SparkDLC}。
 * 客户端上对顺序敏感的注册有：本能高亮、同伙、聊天与被压制按键的监听器，HUD 图层（按注册顺序绘制），JOIN 与 DISCONNECT 时的
 * 会话重置，tick 结束监听器，以及“职业技能 2”按键（每个职业只保留最先注册的处理器：职业套件先于本模组自有职业注册）。
 * 该顺序沿用本模组还是五个独立 mod 时按 mod id 启动的顺序（先是设置、指南与成就，然后是阵营与回放、Wathe 与 NoellesRoles
 * 职业的套件、词条，最后是本模组自有职业），{@code ./gradlew runClientAudit -PstartupOrderDump=<目录>} 会把它写下来，
 * 以便比较两个构建。</p>
 */
public final class SparkDLCClient implements ClientModInitializer {
    /** Logger name kept from before the fusion so existing log filters still match. / 保留融合前的日志名，已有的日志过滤规则仍然有效。 */
    private static final Logger LOGGER = LoggerFactory.getLogger("SparkDLC/Achievements");

    private static SparkDlcConfigManager configManager;
    /** The world Wathe's muzzle map was last cleared for. 上次为之清空 Wathe 枪口表的世界。 */

    @Override
    public void onInitializeClient() {
        // Blood - Wathe is required on the client but cannot be a "depends" (a dedicated server never has the
        // client-only mod): stop here, before anything registers, when it is missing or too old.
        // Blood - Wathe 在客户端为必需，但不能写成 "depends"（专用服务器上永远没有这个仅客户端模组）：缺失或过旧时在任何注册之前就停止。
        WatheBloodRequirement.check();
        // Files and key bindings saved under the old names, before any module reads the new ones.
        // 以旧名字保存的文件与按键绑定，要在任何模块读取新名字之前带过来。
        LegacyClientNames.carryOver();
        startSettingsGuidebookAndAchievements();
        startFactionAndReplayClient();
        // The play receivers that belong to no client feature module, for the whole mod. Receivers are kept per
        // payload id, so this line has no order to keep. / 不属于任何客户端功能模块的 play 接收器，覆盖全模组。接收器按数据包 id
        // 保存，因此这一行没有需要保持的顺序。
        SparkDlcClientPackets.register();
        registerRoleKitClient();
        RoleClientLifecycle.registerKitTicksAndResets();
        registerTraitClient();
        registerOwnRoleClient();
        registerWraithChatAndJumpRules();
        RoleClientLifecycle.registerSessionResets();
        registerOwnRoleWorldHooks();
        RoleClientLifecycle.registerSharedAbilityKey();
        registerWitchCohortAndPoisonVision();
        registerLateRoleHubs();
        registerBladeClient();
        registerBodyConditionClient();
        registerWeaponDamageTooltips();
        registerSpectatorHealthHud();
        // The dual-select pick sheet (PR #7), appended last so every earlier client listener keeps its place.
        // 双选模式的抉择页（PR #7），追加在最后，所有更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.gamemode.dualselect.DualSelectClient.register();
        // The self-select opening screen (owner 2026-12-14), beside the dual-select sheet.
        // 自选模式的开局界面（所有者 2026-12-14），与双选抉择页相邻。
        dev.caecorthus.sparkdlc.client.gamemode.selfselect.SelfSelectClient.register();
        registerPistolLeftClick();
        // Task navigation (the owner-only route guide): key, snapshot receiver, tick, particles and HUD, appended
        // last so every earlier client listener keeps its place. / 任务导航（仅本人的路线引导）：按键、快照接收器、tick、
        // 粒子与 HUD，追加在最后，所有更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.navigation.TaskNavigationClient.register();
        // Role Codex: the identity catalogue's own key, next to the guidebook's.
        // 身份图鉴：它自己的按键，紧挨指南的按键。
        dev.caecorthus.sparkdlc.client.codex.CodexClient.register();
        // Power ascender (the owner's own climbing on a static rope): clip receiver, connection edges, steering tick and
        // the jump-key exemption, appended last so every earlier client listener keeps its place. / 动力爬绳器（本人沿
        // 静力绳攀爬）：扣绳接收器、连接节点、驱动 tick 与跳跃键豁免，追加在最后，所有更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.item.staticrope.PowerAscenderClient.register();
        // Round-start map briefing: snapshot receiver, tick, session resets and HUD, appended after task navigation and
        // static rope so every earlier client listener keeps its place. / 开局地图简报：快照接收器、tick、会话重置与 HUD，
        // 追加在任务导航和静力绳之后，所有更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.hud.mapintro.MapIntroState.register();
        // Speaking-player HUD: receiver, tick, connection cleanup and HUD, appended after task navigation, static rope and
        // the map briefing. / 说话玩家列表：接收器、tick、连接清理与 HUD，追加在任务导航、静力绳和地图简报之后。
        dev.caecorthus.sparkdlc.client.hud.voice.SpeakerHudClient.register();
        // The button in Wathe's in-round inventory that opens every status effect by category, appended last so every
        // earlier screen hook keeps its place. / Wathe 局内背包中按分类打开全部状态效果的按钮，追加在最后，所有更早的界面挂接
        // 位置不变。
        dev.caecorthus.sparkdlc.client.hud.moodle.MoodleInventoryView.register();
        // The hotbar wheel: key, start-of-tick driver, HUD and connection edges, appended last so every earlier client
        // listener keeps its place. / 快捷栏轮盘：按键、tick 开始时的驱动、HUD 与连接节点，追加在最后，所有更早的客户端
        // 监听器位置不变。
        dev.caecorthus.sparkdlc.client.hotbar.HotbarWheel.register();
        // The time stop (「The World」, 2026-12-08): sync receiver, start/end-of-tick hold of a frozen local player and
        // of the round clock, the grey filter's fade and lifecycle, appended last so every earlier client listener
        // keeps its place. / 时停（「The World」，2026-12-08）：同步接收器、tick 开始与结束时对被冻结本地玩家及对局时钟的保持、
        // 灰色滤镜的渐变与生命周期，追加在最后，所有更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.timestop.TimeStopClient.register();
        // Append the editor after existing client listeners to preserve their registration order.
        dev.caecorthus.sparkdlc.client.mapedit.MapEditClient.register();
        // The Barbarian's berserk form (2026-12-09): the end-of-tick hold of the blade's hotbar slot, appended last so
        // every earlier client listener keeps its place.
        // 野人的魔了形态（2026-12-09）：刻末保持利刃所在的快捷栏格，追加在最后，所有更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.role.civilian.barbarian.BarbarianBerserkClient.register();
        // The map environment boundary: snapshot cache, editor preview clock and snow source. Appended
        // after the editor so the editor's own world-switch cleanup lands first on the shared tick.
        // 地图环境边界：快照缓存、编辑预览时钟与雪源。追加在编辑器之后，使编辑器自己的换图清理在共享
        // tick 上先执行。
        dev.caecorthus.sparkdlc.client.mapedit.MapEnvironmentClient.register();
        // The instinct moodles (2026-12-13): the end-of-tick choice of 本能 / 本能屏蔽 for the status-effect row and the
        // disconnect reset, appended after every earlier tick listener so the instinct state they read is final.
        // 本能 moodle（2026-12-13）：刻末为状态效果行选择“本能”或“本能屏蔽”，以及断线重置；追加在所有更早的 tick 监听器之后，
        // 使其读取的本能状态已是本刻最终值。
        dev.caecorthus.sparkdlc.client.instinct.InstinctMoodles.register();
        net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlocks(
                net.minecraft.client.render.RenderLayer.getCutout(), dev.caecorthus.sparkdlc.compat.SreMapBlocks.cutoutBlocks());
        dev.caecorthus.sparkdlc.client.compat.mapcontent.MapContentClient.register();
        var sreGlass = dev.caecorthus.sparkdlc.compat.SreMapBlocks.glassBlock();
        if (sreGlass != null) net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap.INSTANCE.putBlock(
                sreGlass, net.minecraft.client.render.RenderLayer.getTranslucent());
    }

    /**
     * The settings file, the achievement galaxy layout, Ponder, the charge HUD, the guidebook, the creative entries,
     * the round-start role card, and their tick and session listeners. The settings are loaded first: every later
     * step may read them.
     * 设置文件、成就银河排布、Ponder、蓄力 HUD、指南、创造模式条目、开局身份卡，以及它们的 tick 与会话监听器。设置最先加载：之后的每个步骤都可能读取它。
     */
    private static void startSettingsGuidebookAndAchievements() {
        configManager = SparkDlcConfigManager.load();
        // Lay the achievement galaxy out now, off the render thread. 现在就在渲染线程之外排布成就银河。
        Thread galaxy = new Thread(SparkDLCClient::layOutGalaxy, "SparkDLC galaxy layout");
        galaxy.setDaemon(true);
        galaxy.start();
        PonderSupport.init();
        ChargeIndicatorHud.register();
        GuidebookResources.register();
        NoellesCreativeEntries.register();
        ClientTickEvents.END_CLIENT_TICK.register(GuidebookClientState::tick);
        GuidebookInventoryButton.register();
        ClientTickEvents.END_CLIENT_TICK.register(AchievementClientState::tick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            // A proxy's server switch fires no DISCONNECT, only a new JOIN, so a latched instinct toggle is dropped
            // here too. JOIN runs on the client thread as the game-join packet finishes, before the new world is
            // ticked or drawn, so nothing of the new session has read the key yet.
            // 代理切换服务器不会触发 DISCONNECT，只会再次触发 JOIN，因此这里也清除锁定的本能切换。JOIN 在客户端线程上、
            // 进入游戏数据包处理完毕时触发，此时新世界尚未 tick 或绘制，新会话还没有读取过该按键。
            InstinctKeyController.reset();
            // A server with no advancements of its own never sends the update that would restore the page.
            // 自身没有任何进度的服务器不会发送更新包，因此加入时主动补上成就页。
            AchievementAdvancements.restore(handler.getAdvancementHandler());
        });
        // Fabric fires DISCONNECT from the Netty thread when the channel closes, while these resets touch state the
        // client thread reads (the guide session, the card texture, the round tracker); so they run there, in order.
        // 通道关闭时 Fabric 在 Netty 线程上触发 DISCONNECT，而这些重置涉及客户端线程读取的状态（指南会话、信息卡纹理、
        // 对局跟踪器），因此按原顺序放到客户端线程上执行。
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            InstinctKeyController.reset();
            GuidebookClientState.disconnect();
            AchievementClientState.disconnect();
        }));
        ClientTickEvents.END_CLIENT_TICK.register(RoleClientLifecycle::forgetMuzzles);
        // Round-start role card: timer on the client tick, the card on the HUD, gone on disconnect (client thread).
        // Registered last in this step, so every earlier listener keeps its place.
        // 开局身份卡：计时器在客户端刻上推进，卡片画在 HUD 上，断开连接时清除（在客户端线程上）。放在本步骤最后注册，
        // 不改变之前任何监听器的位置。
        ClientTickEvents.END_CLIENT_TICK.register(RoleCardState::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(RoleCardState::clear));
        RoleCardHud.register();
    }

    /**
     * The version handshake of the whole mod, replay screen, match record, map-reset HUD, and the faction instinct
     * highlight and cohort listeners. 全模组的版本握手、回放界面、对局记录、地图重置 HUD，以及阵营本能高亮与同伙监听器。
     */
    private static void startFactionAndReplayClient() {
        SparkDLC.LOGGER.info("Initializing SparkDLC faction and replay client hooks.");
        // The one version handshake: the login-query answer and the play confirmation receiver. Receivers are kept
        // per channel, so their place in the start-up is free; the session edges that drop the confirmation stay in
        // the trait and own-role session listeners below, where the two former flags had them.
        // 唯一的版本握手：登录查询的应答与 play 确认接收器。接收器按频道保存，因此它在启动流程中的位置没有约束；
        // 丢弃确认的会话节点仍留在下方词条与自有职业的会话监听器中，即原先两个标记各自所在的位置。
        SparkDlcClientVersionHandshake.registerClient();
        // Replay screen: snapshot receiver, keybind, and the map-voting button. 回放界面：快照接收、按键与投票界面按钮。
        ReplayClient.register();
        // Match record: store-only receiver behind SparkMatchRecordClient. 对局记录：仅保存，经 SparkMatchRecordClient 读取。
        MatchRecordClient.register();
        // Lobby map reset: progress line at the top of the HUD. 大厅地图重置：HUD 顶部的进度行。
        MapResetHud.register();
        // Revival offers: the dead player's confirm screen. 复活邀请：死者的确认界面。
        RevivalOfferClient.register();

        // Bridge through Wathe's event so other add-ons can still win by priority.
        // 通过 wathe 事件桥接，保留下游模组按优先级覆盖的空间。
        GetInstinctHighlight.EVENT.register(target -> {
            PlayerEntity viewer = MinecraftClient.getInstance().player;
            if (viewer == null) {
                return null;
            }

            GameWorldComponent gameComponent = GameWorldComponent.KEY.get(viewer.getWorld());
            if (!FactionInstinctRules.shouldUseCustomHighlight(
                    GameFunctions.isPlayerPlayingAndAlive(viewer),
                    GameFunctions.isPlayerSpectatingOrCreative(viewer)
            )) {
                return null;
            }
            // Wathe fires this several times per visible entity per frame, so stay allocation-free and stateless.
            // wathe 每帧对每个可见实体多次触发此事件，因此保持无分配、无状态。
            FactionInstinctPolicy.InstinctResult policyResult =
                    FactionInstinctRules.policyResultOrNull(viewer, target, gameComponent);
            if (policyResult != null) {
                return toWatheHighlight(policyResult);
            }
            return fallbackInstinctHighlight(viewer, target, gameComponent);
        });

        // Cohort display is visual only; it must not put custom factions into native killer teams.
        // 同伙显示只影响视觉提示，不能把自定义阵营塞进原生杀手队伍。
        ShouldShowCohort.EVENT.register((viewer, target) -> {
            GameWorldComponent gameComponent = GameWorldComponent.KEY.get(viewer.getWorld());
            if (FactionCohortRules.sharesCohort(viewer, target, gameComponent)) {
                return ShouldShowCohort.CohortResult.show();
            }
            return null;
        });
    }

    /**
     * Client hubs of the kits for the Wathe and NoellesRoles roles, of sabotage and of the tablet. The Role Skill 2
     * handlers registered here come before those of the mod's own roles, and the first one per role wins.
     * Wathe 与 NoellesRoles 职业套件、破坏与平板电脑的客户端注册中心。这里注册的“职业技能 2”处理器先于本模组自有职业的处理器，
     * 每个职业以最先注册的为准。
     */
    private static void registerRoleKitClient() {
        // Clock for the per-frame caches of hot render hooks (instinct outlines, skins). / 热点渲染钩子逐帧缓存的时钟。
        ClientFrame.register();
        InstinctViewer.register();
        // Loaded drones, Partygoers and corpses, so per-frame picks can skip empty searches. / 已加载的无人机、派对客与尸体，
        // 让逐帧选取跳过必然落空的搜索。
        LoadedEntities.register();
        BanditRevolverClient.register();
        BodyguardClient.register();
        CapsuleClient.register();
        FlashlightModelClient.register();
        M67Client.initialize();
        PerfumerItemsClient.register();
        BomberDroneClient.initialize();
        // Planted timed-bomb traps arrive privately to trap viewers. / 已埋设的定时炸弹陷阱只私下发给陷阱观察者。
        TimedBombMarkerClientStore.register();
        CoronerClientHooks.register();
        CorruptCopClientHooks.register();
        DemonHunterSniffClientHooks.register();
        UndercoverClient.register();
        EngineerClientHooks.register();
        FlashlightLights.register();
        FlashlightRenderer.register();
        JesterMomentGrayscaleLifecycle.register();
        MorphlingClientHooks.register();
        PartyBalloonClientHooks.register();
        PathogenClientHooks.register();
        PerfumerClientHooks.register();
        ProfessorSerumClientHooks.register();
        RoleEconomyClientHooks.register();
        SkateboardClient.register();
        TaotieHeadClientHooks.register();
        // Spiritualist Wraith possession; the key and Wraith sight bind by direct calls to the Role Skill 2 key registry and
        // WraithViewerGates. / 灵界行者附身冤魂；按键与冤魂可见通过直接调用“职业技能 2”按键注册表与 WraithViewerGates 挂接。
        SpiritPossessionClient.register();
        TabletClientHighlights.register();
        TabletChatNotifier.register();
        TabletHeldHud.register();
        SabotageClient.register();
        // Blackout line vision: block edge lines over the dark frame for players the server grants it.
        // 熄灯线条视野：为服务端给予的玩家在黑暗画面上绘制方块边缘线。
        BlackoutLineSightWiring.register();
        // Binds to the Role Skill 2 key by a direct call to its registry.
        // 直接调用按键注册表挂接到“职业技能 2”按键。
        VultureSuperCurseClientHooks.register();
        PartygoerClientHooks.register();
        // Party Animal's self voice change confirm screen (owner 2026-12-14). / 派对狂对自己变声的确认界面（所有者 2026-12-14）。
        PartyAnimalSelfBuzzClient.register();
        PartygoerInstinctClientHooks.register();
        WaiterTaskRevealClientHooks.register();
    }

    /**
     * Owner-inventory adapter, killer-trait client, blue-poison particles, session resets (with the
     * confirmed-server flag's login and JOIN edges), the Final Moment highlight and the trait tick.
     * 所有者背包适配器、杀手词条客户端、蓝毒粒子、会话重置（含已确认服务端标记的登录与 JOIN 节点）、终局时刻高亮与词条 tick。
     */
    private static void registerTraitClient() {
        dev.caecorthus.sparkdlc.client.trait.gui.OwnerInventoryClientAdapter.install();
        NewKillerTraitsClient.initialize();
        ParticleFactoryRegistry.getInstance().register(SparkDlcParticles.BLUE_POISON, PoisonParticle.Factory::new);
        // A new connection starts unconfirmed, even if the previous one never reached its play session. This and the
        // play DISCONNECT listener below are the flag's only resets on those two edges.
        // 新连接从未确认状态开始，即使上一个连接没有进入 play 会话。此处与下方的 play DISCONNECT 监听器是这两个节点上
        // 对该标记仅有的重置。
        ClientLoginConnectionEvents.INIT.register((handler, client) -> SparkDlcServerConnection.reset());
        /*
         * JOIN also starts a play session after a proxy backend switch, which fires no DISCONNECT: session-scoped
         * state must not survive it. JOIN runs on the client thread. The forced-melee cooldown snapshot is cleared by
         * NewKillerTraitsClient's own JOIN listener.
         * 代理切换后端同样会触发 JOIN 开始新的 play 会话，但不会触发 DISCONNECT：会话级状态不能跨过它保留。
         * JOIN 在客户端线程执行。强制近战冷却快照由 NewKillerTraitsClient 自己的 JOIN 监听清理。
         */
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> resetTraitSession(client, true));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            // The volatile flag is safe to drop from the network thread; features gated on it go dark at once.
            // volatile 标记可以在网络线程上直接清除；依赖它的功能随即停用。
            SparkDlcServerConnection.reset();
            ClientPlaySessions.runSessionCleanup(client, handler, () -> resetTraitSession(client, false));
        });
        registerFinalMomentHighlight();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            DepressionRageLoopController.tick(client);
            FinalMomentMusicController.tick(client);
            dev.caecorthus.sparkdlc.client.trait.jester.JesterMomentInventoryLock.tick(client);
            if (SparkDlcServerConnection.isConfirmedServer()) {
                DepressionHud.tick();
            }
        });
    }

    private static void resetTraitSession(MinecraftClient client, boolean joining) {
        BluePoisonMarkerClientStore.clear();
        FinalMomentMusicController.reset(client);
        if (joining) {
            SparkDlcServerConnection.beginPlaySession();
        }
        dev.caecorthus.sparkdlc.client.trait.gui.OwnerInventoryClientAdapter.resetNativeCard();
        InstinctViewerContext.clear();
    }

    /**
     * Client hubs of the mod's own roles: the Role Skill 2 key binding, entity renderers and the role-owned HUD
     * rows. 本模组自有职业的客户端注册中心：“职业技能 2”按键绑定、实体渲染器与各职业自有的 HUD 行。
     */
    private static void registerOwnRoleClient() {
        SparkDLC.LOGGER.info("Initializing SparkDLC role client hooks.");
        // Per-world-pass memo of local-viewer facts read by the instinct, outline and Blind hooks.
        // 本能、描边与盲人钩子读取的本地观察者事实，按世界渲染 pass 缓存。
        LocalViewerSnapshot.register();
        SecondaryAbilityController.registerKeyBinding();
        BlackRavenClientModule.register();
        GrandWitchClientModule.register();
        ApprenticeClientModule.register();
        SpecterClientModule.register();
        // 二阶堂希罗 (2026-11-11): role-owned HUD hub. / 二阶堂希罗（2026-11-11）：职业自有 HUD 注册中心。
        HiroClientModule.register();
        WitchMaidenClientModule.register();
        MiniWitherClient.register();
        BlackRavenCrowClient.register();
        BellRingerClient.init();
        TimeStealerClient.init();
        FerrymanClient.register();
        VendettaKnifeModelLoadingPlugin.register();
        SecondaryAbilityController.reset();
        registerEntityRenderers();
        JudgeClientModule.register();
        JunkerClientModule.register();
        KnightSwordClient.register();
        KnightDuelClient.register();
        dev.caecorthus.sparkdlc.client.role.killer.dominator.DominatorClientModule.register();
        // 夏目安安: the Book Fangs Role Skill 2 handler (hypnosis instinct loss and HUD garble are NatsumeInstinctGateMixin,
        // NatsumeGarbleMixin and NatsumeHudGarbleScopeMixin). / 夏目安安：书页尖牙的职业技能 2 处理器（被催眠时失去本能与
        // HUD 乱码由 NatsumeInstinctGateMixin、NatsumeGarbleMixin 与 NatsumeHudGarbleScopeMixin 实现）。
        dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeClientModule.register();
        dev.caecorthus.sparkdlc.client.role.killer.ninja.NinjaFocusHud.register();
        SaviorClient.register();
        ProphetClientModule.register();
        ControlExpertStunClient.register();
        ControlExpertStatusHud.register();
        // Refugee and Lone Walker: the countdown HUD, the Moment HUD and the gun's client presentation (Wathe registers
        // the role banner itself with the role). / 难民与孤行者：倒计时 HUD、时刻 HUD 与枪的客户端表现（身份报幕由 Wathe 随职业
        // 注册）。
        dev.caecorthus.sparkdlc.client.lonewalker.RefugeeCountdownHud.register();
        dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerMomentHud.register();
        dev.caecorthus.sparkdlc.client.lonewalker.OutlawGunClient.register();
        dev.caecorthus.sparkdlc.client.lonewalker.LoneWalkerWatcherClient.register();
        InsiderClient.init();
        PotionGunnerClient.init();
        SeekerClientModule.register();
        FisherClient.register();
        dev.caecorthus.sparkdlc.client.role.neutral.fiend.FiendClient.init();
        StowawaySensesClient.register();
        StowawaySkillsClient.register();
        BlindClient.register();
        dev.caecorthus.sparkdlc.client.role.civilian.saint.HolyFlashAudioClient.register();
        // The Saint's drop key on a held gun (owner 2026-11-28). / 圣徒对手持枪械的丢弃键（所有者 2026-11-28）。
        dev.caecorthus.sparkdlc.client.role.civilian.saint.SaintGunDropClient.register();
        AbyssListenerClient.init();
        RiftwalkerClient.init();
        // Bewitched promotion progress line (role-owned HUD). / 魔化使晋升进度行（职业自有 HUD）。
        BewitchedClientPresentation.register();
        // Recruit first-task knife progress line (role-owned HUD). / 新兵首个任务发刀进度行（职业自有 HUD）。
        RecruitClientPresentation.register();
        // Athlete Dash line (role-owned HUD); the dash itself rides the shared ability key below.
        // 运动员冲刺行（职业自有 HUD）；冲刺本身走下方的共享技能键。
        AthleteClient.init();
        // Noa painting line (role-owned HUD); the painting itself rides the shared ability key below.
        // 诺亚作画行（职业自有 HUD）；作画本身走下方的共享技能键。
        NoaClient.init();
        // Hanna float line (role-owned HUD); the float itself rides the shared ability key below.
        // 汉娜浮游行（职业自有 HUD）；浮游本身走下方的共享技能键。
        HannaClient.init();
        // Koko's corner rows, the live stream screen, receivers and viewer window, her keyed instinct outline and her
        // Speed III toggle on the Role Skill 2 key (role-owned); going live rides the shared ability key below.
        // 可可的右下角各行、直播界面、接收器与观看小窗、按键型本能描边，以及“职业技能 2”键上的速度 III 开关（职业自有）；
        // 开播走下方的共享技能键。
        KokoClient.init();
        // 狮身豪 (Team Jiahao): HUD rows, its keyed infected outline, 《Fade》 for every client and its N key (role-owned);
        // 嘉豪病毒 rides the shared ability key below. / 狮身豪（嘉豪阵营）：HUD 行、按键型感染者描边、所有客户端的《Fade》与
        // N 键（职业自有）；嘉豪病毒走下方的共享技能键。
        SphinxHaoClient.init();
        // 犯罪推理学家 (PR #228): reasoning menu, invisibility key, instinct hide and HUD rows (role-owned); the menu
        // request rides the shared ability key below. / 犯罪推理学家（PR #228）：推理菜单、隐身键、本能屏蔽与 HUD 行（职业自有）；
        // 菜单请求走下方的共享技能键。
        CriminalReasonerClientModule.register();
        // BEAR smoke (spike): the S2C receivers that write SmokeClientState, and the disconnect cleanup.
        // BEAR 烟雾（原型）：写入 SmokeClientState 的 S2C 接收器与断线清理。
        dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.SmokeNetworkClient.register();
        // BEAR volumetric smoke (client presentation only; reads SmokeClientState). / BEAR 体积烟雾（纯客户端展示；只读 SmokeClientState）。
        dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.render.SmokeRenderWiring.register();
        // BEAR smoke under an Iris shader pack: liveness, billboard fallback, per-entity outline veto (no-op without a pack).
        // Iris 光影包下的 BEAR 烟雾：存活判定、公告板兜底、逐实体描边否决（未用光影包时不做任何事）。
        dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.shaderpack.SmokeShaderPackWiring.register();
        // Shining neon pillar (PR #2, a map-maker block registered with the role items): its settings screen receiver.
        // 闪烁霓虹灯柱（PR #2，随职业物品注册的地图作者方块）：其设置界面的接收器。
        ShiningNeonPillarClient.register();
        // Vending machine (a map-maker block registered with the role items): its glass render layer, the renderer
        // of the goods behind the glass and the receiver of its shop and editor views.
        // 售货机（随职业物品注册的地图作者方块）：玻璃的渲染层、玻璃后货品的渲染器，以及商店与编辑视图的接收器。
        VendingMachineClient.register();
        // Discoverer Night Vision line (PR #12, role-owned HUD), appended last; the request itself rides the shared
        // ability key below. / 探索者夜视行（PR #12，职业自有 HUD），追加在最后；请求本身走下方的共享技能键。
        DiscovererClientModule.init();
        // M16A4 (an item of no role): the recoil kick of each accepted round and the tick that re-arms its reload
        // input. Appended last (after the Discoverer line of PR #12), as on the common side, so each earlier client
        // listener keeps its place.
        // M16A4（不属于任何职业的物品）：每发被接受子弹的后坐，以及为换弹输入重新上闸的每刻回调。与公共端一样追加在最后
        // （位于 PR #12 的探索者夜视行之后），既有客户端监听器的位置都不变。
        M16A4Client.register();
        // M1903A4 controls (owner 2026-12-05: right click raises a 1x-4x scope, left click fires): its scope profile
        // provider and the tick that re-arms the fire input and keeps the magnification. Next to its sibling the
        // M16A4; its listeners touch only its own state and its profile answers only for the M1903A4 in use, so no
        // other listener or scope provider sees a difference from where it stands.
        // M1903A4 操作（所有者 2026-12-05：右键举起 1-4 倍瞄准镜，左键开火）：开镜配置提供者，以及为开火输入重新上闸并维护
        // 倍率的每刻回调。与同族的 M16A4 相邻；其监听器只改动自己的状态，其配置只对正在使用的 M1903A4 作答，因此它排在哪里
        // 对其他监听器与开镜提供者都没有区别。
        M1903A4Client.register();
        // PR #21, appended after the M16A4 so every earlier client listener keeps its place: 双面怜人, the Detective's
        // deduction screen, the Ninja's second skill on the Role Skill 2 key, the Commander and 侠客.
        // PR #21，追加在 M16A4 之后，所有更早的客户端监听器位置不变：双面怜人、侦探推理界面、忍者在“职业技能 2”键上的
        // 第二技能、指挥官与侠客。
        DualFacedClient.register();
        dev.caecorthus.sparkdlc.client.role.killer.dream.DreamBowModels.register();
        dev.caecorthus.sparkdlc.client.role.killer.dream.DreamMaskMusicClient.register();
        dev.caecorthus.sparkdlc.client.role.civilian.detective.DetectiveDeductionClient.register();
        dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityRegistry.register(
                dev.caecorthus.sparkdlc.role.killer.ninja.NinjaRules.ROLE_ID,
                new dev.caecorthus.sparkdlc.client.skill.SecondaryAbilityHandler() {
                    @Override
                    public void onPressed(MinecraftClient client) {
                        if (ClientPlayNetworking.canSend(
                                dev.caecorthus.sparkdlc.role.killer.ninja.UseNinjaSecondSkillC2SPacket.ID)) {
                            ClientPlayNetworking.send(
                                    new dev.caecorthus.sparkdlc.role.killer.ninja.UseNinjaSecondSkillC2SPacket());
                        }
                    }
                });
        dev.caecorthus.sparkdlc.client.role.killer.commander.CommanderClient.register();
        dev.caecorthus.sparkdlc.client.role.civilian.xiake.XiaKeClient.register();
        // 二阶堂希罗's Noose (2026-12-04): renderer, state tick, instinct outline, HUD lines and the victim's screen
        // effect. Appended last in this step, so every earlier client listener keeps its place.
        // 二阶堂希罗的套绳（2026-12-04）：渲染器、状态 tick、本能描边、HUD 行与受害者画面效果。追加在本步骤最后，所有更早的
        // 客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.item.noose.NooseClientModule.register();
        // Apprentice Wand (an item of no role): its bottom-right HUD of mana, spell and cooldown. Appended last in this
        // step, so every earlier client listener keeps its place; its spell switch on the shared ability key (G) is
        // ApprenticeWandAbilityKeyMixin and adds no listener.
        // 见习法杖（不属于任何职业的物品）：右下角的魔力、法术与冷却 HUD。追加在本步骤最后，所有更早的客户端监听器位置不变；
        // 其共享技能键（G）上的法术切换由 ApprenticeWandAbilityKeyMixin 完成，不新增监听器。
        dev.caecorthus.sparkdlc.client.item.apprenticewand.ApprenticeWandClient.register();
        // Throwing Knife (an item of no role, 2026-12-08): lets the drop key through to throw it. Appended last in this
        // step, so every earlier client listener keeps its place. / 飞刀（不属于任何职业的物品，2026-12-08）：放行丢弃键以投出
        // 飞刀。追加在本步骤最后，所有更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.item.throwingknife.ThrowingKnifeClient.register();
        // Maid Sakuya time-stop line (2026-12-08, role-owned HUD), appended last in this step after the Apprentice Wand,
        // so every earlier client listener keeps its place; the request itself rides the shared ability key.
        // 女仆长咲夜时停行（2026-12-08，职业自有 HUD），在本步骤中追加在见习法杖之后，所有更早的客户端监听器位置不变；请求本身
        // 走共享技能键。
        MaidSakuyaClientModule.init();
        // Rival Blades presentation (2026-12-08: outlines, cloak, HUD, intro, effects, music), appended last in this
        // step after Maid Sakuya, so every earlier client listener keeps its place.
        // 对立双刃表现层（2026-12-08：描边、披风、HUD、开场、特效、音乐），在本步骤中追加在女仆长咲夜之后，所有更早的客户端监听器
        // 位置不变。
        dev.caecorthus.sparkdlc.client.role.neutral.rivalblades.RivalBladesClient.init();
        // Cat Necromancer revival line (2026-12-09, role-owned HUD), appended last in this step after Rival Blades, so
        // every earlier client listener keeps its place. The Cat Killer's psycho skin is the role psycho-skin pair of
        // mixins and adds no listener.
        // 猫娘召唤师复活行（2026-12-09，职业自有 HUD），在本步骤中追加在对立双刃之后，所有更早的客户端监听器位置不变。猫娘杀手的
        // 狂暴皮肤使用职业狂暴皮肤的那一对 mixin，不新增监听器。
        dev.caecorthus.sparkdlc.client.role.killer.catnecromancer.CatNecromancerClientModule.init();
        // The Cat Killer's psycho music (owner 2026-12-09), replacing Wathe's psycho drone while a Cat Killer is in
        // psycho mode. / 猫娘杀手的疯魔音乐（所有者 2026-12-09），猫娘杀手疯魔期间代替 Wathe 的疯魔低鸣。
        dev.caecorthus.sparkdlc.client.role.killer.music.RolePsychoMusic.register();
        // Remilia and her servant (2026-12-09, role-owned HUD lines, instinct and cohort listeners), appended last in
        // this step after the Cat Killer's music, in this order, so every earlier client listener keeps its place. The
        // servant's instinct colours and the Devil's Sister's cloak are two WatheClient mixins, Remilia's psycho skin
        // is the role psycho-skin pair, and the sister's own instinct is a common instinct policy plus one line of
        // InstinctLightGateMixin; none of them adds a client listener.
        // 蕾米莉亚与她的仆从（2026-12-09，职业自有的 HUD 行、本能与同伙监听器），在本步骤中按此顺序追加在猫娘杀手的音乐之后，所有
        // 更早的客户端监听器位置不变。仆从的本能颜色与恶魔之妹的隐蔽是两个 WatheClient mixin，蕾米莉亚的狂暴皮肤使用职业狂暴皮肤的
        // 那一对 mixin，恶魔之妹自己的本能是通用本能策略加 InstinctLightGateMixin 的一行；它们都不新增客户端监听器。
        dev.caecorthus.sparkdlc.client.role.killer.remilia.RemiliaClientModule.init();
        dev.caecorthus.sparkdlc.client.role.killer.remiliaservant.RemiliaServantClientModule.init();
        // 布袋鬼 the Sack Ghost (2026-12-09: its two payload receivers, the realm state's tick and its Role Skill 2
        // handler), appended after Remilia's servant so every earlier client listener keeps its place.
        // 布袋鬼（2026-12-09：两个数据包接收器、里世界状态的 tick 以及职业技能 2 处理器），追加在大小姐的仆从之后，所有更早的
        // 客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostClientModule.init();
        // The Barbarian's Smoke Breath (2026-12-09: the smoke ball's renderer and the role-owned cooldown line),
        // appended last in this step after the Sack Ghost, so every earlier client listener keeps its place; the
        // request itself rides the shared ability key, and the "no instinct inside the smoke" gate is a WatheClient
        // mixin that adds no listener.
        // 野人的烟雾吐息（2026-12-09：烟雾球渲染器与职业自有的冷却行），在本步骤中追加在布袋鬼之后，所有更早的客户端监听器
        // 位置不变；请求本身走共享技能键，“烟雾内无本能”的拦截是一个 WatheClient mixin，不新增监听器。
        dev.caecorthus.sparkdlc.client.role.civilian.barbarian.BarbarianClientModule.init();
        // The Tomato Head (2026-12-09: the role-owned corner line and the per-tick refresh of every tomato's box),
        // appended last in this step after the Barbarian, so every earlier client listener keeps its place; the
        // request rides the shared ability key, and the tomato drawn in place of the player, the forced third person
        // and the instinct gate are mixins that add no listener. Then the Tomato (an item of no role): lets the drop
        // key through to throw it, like the Throwing Knife; its sauce overlay is an InGameHud mixin.
        // 特码头（2026-12-09：职业自有的角落行，以及每刻刷新每颗西红柿的碰撞箱），在本步骤中追加在野人之后，所有更早的客户端监听器
        // 位置不变；请求走共享技能键，以西红柿代替玩家绘制、强制第三人称与本能拦截都是 mixin，不新增监听器。随后是西红柿（不属于
        // 任何职业的物品）：与飞刀一样放行丢弃键以投出；它的番茄酱覆盖层是一个 InGameHud mixin。
        dev.caecorthus.sparkdlc.client.role.civilian.tomatohead.TomatoHeadClientModule.init();
        dev.caecorthus.sparkdlc.client.item.tomato.TomatoClient.register();
        // 承太郎 Jotaro and 迪奥 Dio (2026-12-09), appended last in this step after the Tomato, Jotaro first as in the
        // role registration, so every earlier client listener keeps its place; each module registers its own listeners.
        // 承太郎与迪奥（2026-12-09），在本步骤中追加在西红柿之后，与职业注册顺序一致、承太郎在前，所有更早的客户端监听器位置不变；
        // 各模块自行注册监听器。
        dev.caecorthus.sparkdlc.client.role.civilian.jotaro.JotaroClientModule.init();
        // The Ora Fist's client half (an item of no role, 2026-12-09): the gold arm layer on every player renderer.
        // 欧拉一拳的客户端部分（不属于任何职业的物品，2026-12-09）：每个玩家渲染器上的金色手臂层。
        dev.caecorthus.sparkdlc.client.item.orafist.OraFistClient.init();
        dev.caecorthus.sparkdlc.client.role.killer.dio.DioClientModule.init();
        // The Priest (2026-12-09: the state receiver that mirrors the sequence into the common PriestHeavenView, the
        // reset on join and disconnect, the per-tick clocks and the full-screen clock HUD), appended last in this
        // step after Dio, so every earlier client listener keeps its place; the chant screen rides the shared ability
        // key, and the overhead camera, the hidden hands, the input lock, the day-time fast-forward and the missing
        // in-wall overlay are mixins that add no listener.
        // 神父（2026-12-09：把流程镜像到通用 PriestHeavenView 的状态接收器、加入与断开连接时的重置、每刻推进的时钟与全屏时钟 HUD），
        // 在本步骤中追加在迪奥之后，所有更早的客户端监听器位置不变；咏诵界面走共享技能键，俯视镜头、隐藏的手、输入锁、昼夜快进与取消的
        // 墙内遮挡都是 mixin，不新增监听器。
        dev.caecorthus.sparkdlc.client.role.civilian.priest.PriestClientModule.init();
        // The Conductor's door control (owner 2026-12-09: role-owned corner line, and Role Skill 2 for "close"),
        // appended last in this step after the Priest, so every earlier client listener keeps its place.
        // 列车长的车门控制（所有者 2026-12-09：职业自有的角落行，以及用于“关门”的职业技能 2），在本步骤中追加在神父之后，所有
        // 更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.role.civilian.conductor.ConductorClientModule.init();
        // The Dissection Bag (2026-12-09, an item of no role): only the receiver that opens its corpse screen, kept
        // per payload id. / 解剖袋（2026-12-09，不属于任何职业的物品）：只有打开其尸体界面的接收器，按数据包 id 保存。
        dev.caecorthus.sparkdlc.client.item.dissectionbag.DissectionBagClient.register();
        // The Decree Mage (2026-12-09: the role-owned corner line, the domain banners, the cast's flash, sound and
        // voice, and the reveal of an invisible Phantom under 禁止隐身), appended last in this step after the Dissection Bag,
        // so every earlier client listener keeps its place; the word list rides the shared ability key, and the
        // domain outlines and the camera tremble are mixins that add no listener.
        // 律令法师（2026-12-09：职业自有的角落行、领域横幅、施放的闪光、音效与念白，以及“禁止隐身”下对隐身幽灵的揭示），在本步骤中
        // 追加在解剖袋之后，所有更早的客户端监听器位置不变；词库走共享技能键，领域描边与镜头震颤都是 mixin，不新增监听器。
        dev.caecorthus.sparkdlc.client.role.civilian.decreemage.DecreeMageClientModule.init();
        dev.caecorthus.sparkdlc.client.role.civilian.piggod.PigChaseSound.register();
        // The Devil's Sister's clock music (owner 2026-12-12), one background ambience appended last in this step, so
        // every earlier client listener keeps its place. / 恶魔之妹的拨快时针音乐（所有者 2026-12-12），一条背景环境音，在本步骤中
        // 追加在最后，所有更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.role.neutral.furandoru.FurandoruClockMusic.register();
        // Next-hit sight (2026-12-14): the receiver of the server's lethal-mark list and its outline, appended last in
        // this step, so every earlier client listener keeps its place. / 下一击透视（2026-12-14）：服务端致命标记名单的
        // 接收器及其描边，在本步骤中追加在最后，所有更早的客户端监听器位置不变。
        dev.caecorthus.sparkdlc.client.item.lethalmark.LethalMarkClient.register();
        // The Sniper's prone skill (owner 2026-12-16): the role-owned corner line, appended last in this step, so
        // every earlier client listener keeps its place; the request rides the shared ability key.
        // 狙击手的趴下技能（所有者 2026-12-16）：职业自有的角落行，在本步骤中追加在最后，所有更早的客户端监听器位置不变；请求走
        // 共享技能键。
        dev.caecorthus.sparkdlc.client.role.jiahao.sniper.SniperClientModule.init();
        // Handcuffs (owner 2026-12-16): the escape timer, the worn cuffs' layer and the wearer's moodle,
        // appended last in this step, so every earlier client listener keeps its place.
        // 手铐（所有者 2026-12-16）：挣脱计时、戴着的手铐的渲染层与佩戴者的状态图标，在本步骤中追加在最后，所有更早的客户端监听器
        // 位置不变。
        dev.caecorthus.sparkdlc.client.item.handcuffs.HandcuffsClient.register();
        dev.caecorthus.sparkdlc.client.role.civilian.bartender.ShakerScreen.register();
    }

    /** What an active Wraith may type and whether it may jump. / 活跃冤魂能否打字、能否跳跃。 */
    private static void registerWraithChatAndJumpRules() {
        AllowPlayerChat.EVENT.register(player -> {
            if (!SparkDlcServerConnection.isConfirmedServer()) {
                return false;
            }
            var role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
            return WraithParticipationRules.mayUseTextChat(
                    WraithClientState.isActive(player),
                    GuardianAngelRules.isGuardianAngel(role),
                    player.isCreative()
            );
        });
        ShouldAllowSuppressedKey.EVENT.register(keyBinding -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!SparkDlcServerConnection.isConfirmedServer()
                    || client.player == null
                    || keyBinding != client.options.jumpKey) {
                return false;
            }
            // Wathe 会先询问该事件再压制跳跃键；活跃冤魂必须无视地图禁跳和跳跃体力检查。
            boolean activeWraith = WraithClientState.isActive(client.player);
            return activeWraith && WraithParticipationRules.mayJump(true, false);
        });
    }

    /**
     * Instinct suppression, Hunter traps, the double-barrel muzzle, the Ninja grapple pull, Orthopedist and Prophet
     * hooks and the ceremonial-sword music. 本能压制、猎人陷阱、双管猎枪枪口、忍者钩爪牵引、正骨师与预言家钩子，以及仪式剑配乐。
     */
    private static void registerOwnRoleWorldHooks() {
        WitchInstinctSuppressionClientHooks.register();
        HunterTrapClientHooks.register();
        dev.caecorthus.sparkdlc.client.hooks.RealityAnchorClientHooks.register();
        HunterTrapDismantleHud.register();
        DoubleBarrelMuzzleClient.register();
        NinjaGrappleClientPull.register();
        OrthopedistClientHooks.register();
        ProphetCorpseHighlightClientHooks.register();
        registerGrandWitchCeremonialSwordBgm();
    }

    /** Grand Witch cohort hiding and hidden-poison vision. / 大魔女同伙隐藏与隐藏毒药可见性。 */
    private static void registerWitchCohortAndPoisonVision() {
        ShouldShowCohort.EVENT.register((viewer, target) -> {
            if (!SparkDlcServerConnection.isConfirmedServer()) {
                return null;
            }
            if (WitchCohortClientHooks.isGrandWitchCohortPair(viewer, target)) {
                return ShouldShowCohort.CohortResult.hide(110);
            }
            return null;
        });
        CanSeePoison.EVENT.register(WitchPoisonVisionClientHooks::canSeeHiddenPoison);
    }

    /** The hubs that are appended last on purpose: BEAR, Medium, Sherry, then USEC. / 有意追加在最后的注册中心：BEAR、通灵师、雪莉，然后是 USEC。 */
    private static void registerLateRoleHubs() {
        // BEAR client hub (work packages append there), before USEC, which stays last.
        // BEAR 客户端注册中心（各工作包在其中追加），位于 USEC 之前，USEC 保持最后。
        dev.caecorthus.sparkdlc.client.role.civilian.bear.BearClientModule.register();
        // Medium client hub (Role Skill 2 key = 幽灵的加护), after BEAR and before USEC, which stays last.
        // 通灵师客户端注册中心（职业技能 2 键 = 幽灵的加护），位于 BEAR 之后、USEC 之前，USEC 保持最后。
        MediumClientModule.register();
        // 橘雪莉 client hub (PR #206: panel, Role Skill 2 key, private outlines, corner HUD), after the Medium and
        // before USEC, which stays last.
        // 橘雪莉客户端注册中心（PR #206：面板、职业技能 2 键、私有描边、右下角 HUD），位于通灵师之后、USEC 之前，USEC 保持最后。
        SherryClient.register();
        // USEC client hub, appended last: scope, HUD, attachment screen, impact cracks.
        // USEC 客户端注册中心，追加在最后：开镜、HUD、配件界面、命中裂痕。
        UsecClientModule.register();
    }

    /**
     * The client half of the blade mechanic of body-health mode ({@code client.item.blade}) and its weapons: the
     * Wathe knife ({@code client.item.knife}), then the stabs of the Vendetta knife, the Cross Sword and the Swordfish
     * (each a {@code BladeClientStabs} entry, no listener; the Kunai stabs with its use key and needs none). The last
     * step, as the blade mechanic is the last gameplay step on the common side: its {@code UseItemCallback} listener
     * answers after every other one (the locks that fail a use and the common {@code BladeStance.blocksUse}), and
     * every earlier listener keeps its place.
     * 部位血量模式下刀刃机制的客户端部分（{@code client.item.blade}）及其武器：Wathe 小刀（{@code client.item.knife}），随后是
     * 复仇刀、十字剑与剑鱼的刺击（各为一项 {@code BladeClientStabs} 登记，没有监听器；苦无用使用键刺出，不需要）。
     * 它是最后一个步骤，正如刀刃机制在公共端是最后一个玩法步骤：它的 {@code UseItemCallback} 监听器在其他所有监听器（让使用失败的
     * 各种锁，以及公共端的 {@code BladeStance.blocksUse}）之后作答，之前的每个监听器都保持原位。
     */
    private static void registerBladeClient() {
        BladeStanceClient.register();
        WatheKnifeClient.register();
        dev.caecorthus.sparkdlc.client.role.civilian.vendetta.VendettaKnifeClientUse.register();
        dev.caecorthus.sparkdlc.client.role.civilian.knight.CrossSwordClientStab.registerBlade();
        dev.caecorthus.sparkdlc.client.role.civilian.fisher.SwordfishClientUse.register();
        // The Barbarian Blade (2026-12-09): always ready, so no BladeClientStabs entry; only its release hook.
        // 野人利刃（2026-12-09）：随时可刺，因此没有 BladeClientStabs 登记；只有它的松手钩子。
        dev.caecorthus.sparkdlc.client.item.barbarianknife.BarbarianKnifeClientUse.register();
    }

    /**
     * The client half of the body conditions ({@code client.health.condition}): the Pain view (sharpened, edges
     * blurred), the Tremor scope shake and the blood drips of bleeding players. Appended after the blade client: it adds
     * one end-of-tick listener and its session resets, and every earlier registration keeps its place.
     * 伤病状态的客户端部分（{@code client.health.condition}）：疼痛视野（锐化、边缘模糊）、战栗开镜抖动与流血玩家的血滴。追加在
     * 刀刃客户端之后：它只新增一个 tick 结束监听器及其会话重置，之前的每项注册都保持原位。
     */
    private static void registerBodyConditionClient() {
        BodyConditionClient.register();
    }

    /**
     * The health-mode damage lines on weapon tooltips ({@code client.health.WeaponDamageTooltips}). Appended last: it
     * adds one tooltip listener, whose lines go after every earlier listener's, and every earlier registration keeps
     * its place.
     * 武器提示框上的血量模式伤害行（{@code client.health.WeaponDamageTooltips}）。追加在最后：它只新增一个提示框监听器，其行
     * 排在之前所有监听器的行之后，之前的每项注册都保持原位。
     */
    private static void registerWeaponDamageTooltips() {
        WeaponDamageTooltips.register();
    }

    /**
     * The spectator health HUD's focus tick and its resets ({@code client.health.spectator}, 2026-12-03). Appended
     * last: it adds one end-of-tick listener and a disconnect and a join listener, and every earlier registration
     * keeps its place.
     * 旁观者血量 HUD 的焦点刻处理及其重置（{@code client.health.spectator}，2026-12-03）。追加在最后：它只新增一个 tick 结束监听器、
     * 一个断开连接监听器与一个加入监听器，之前的每项注册都保持原位。
     */
    private static void registerSpectatorHealthHud() {
        SpectatorHealthHud.register();
    }

    /**
     * The gun left click's latch tick and its resets ({@code client.item.pistol}, 2026-12-03; since 2026-12-05 only for
     * a player who chose the left fire button). Appended last: it adds
     * one end-of-tick listener and a disconnect and a join listener, and every earlier registration keeps its place.
     * 枪械左键的闸门刻处理及其重置（{@code client.item.pistol}，2026-12-03；自 2026-12-05 起只对选择左键开火的玩家生效）。追加在最后：它只新增一个 tick 结束监听器、一个断开
     * 连接监听器与一个加入监听器，之前的每项注册都保持原位。
     */
    private static void registerPistolLeftClick() {
        PistolLeftClick.register();
    }

    /** The settings of the mod, loaded in the first start-up step. / 本模组的设置，在启动的第一个步骤中加载。 */
    public static SparkDlcConfigManager configManager() {
        return configManager;
    }

    public static Text abilityKeyText() {
        return AbilityKeyBridge.keyText();
    }

    private static void layOutGalaxy() {
        try {
            AchievementGalaxy.warmUp();
        } catch (LinkageError exception) {
            // Opening the page then fails too, as it would have without this thread. 之后打开成就页同样会失败，与没有这个线程时一样。
            LOGGER.error("Could not lay out the achievement galaxy", exception);
        }
    }

    private static GetInstinctHighlight.HighlightResult toWatheHighlight(
            FactionInstinctPolicy.InstinctResult result
    ) {
        if (result.skip()) {
            return GetInstinctHighlight.HighlightResult.skip();
        }
        if (result.requiresKeybind()) {
            return GetInstinctHighlight.HighlightResult.withKeybind(result.color(), result.priority());
        }
        return GetInstinctHighlight.HighlightResult.always(result.color(), result.priority());
    }

    private static GetInstinctHighlight.HighlightResult fallbackInstinctHighlight(
            PlayerEntity viewer,
            net.minecraft.entity.Entity target,
            GameWorldComponent gameComponent
    ) {
        if (!(target instanceof PlayerEntity targetPlayer)) {
            return null;
        }
        if (!FactionInstinctRules.hasCustomInstinctViewer(viewer, gameComponent)) {
            return null;
        }
        if (GameFunctions.isPlayerSpectatingOrCreative(targetPlayer)) {
            return GetInstinctHighlight.HighlightResult.skip();
        }
        int color = FactionInstinctRules.displayColor(targetPlayer, gameComponent);
        if (color == -1) {
            return null;
        }
        return GetInstinctHighlight.HighlightResult.withKeybind(color);
    }

    /**
     * Runs a DISCONNECT cleanup on the client thread. Fabric can fire DISCONNECT from the Netty thread
     * ({@code channelInactive}), where closing render resources throws and plain client caches are raced; listeners
     * keep their registration order because the client task queue is FIFO (and runs inline when already on the
     * client thread). A cleanup that only runs after a newer play session has joined is dropped, since that session's
     * JOIN listeners already reset the same state.
     * 在客户端线程上执行 DISCONNECT 清理。Fabric 可能在 Netty 线程（{@code channelInactive}）触发 DISCONNECT，
     * 在那里关闭渲染资源会抛异常，普通客户端缓存也会产生竞态；客户端任务队列先进先出（已在客户端线程时直接执行），
     * 因此各监听保持注册顺序。若清理执行时更新的 play 会话已经加入，则跳过，因为该会话的 JOIN 监听已重置同样的状态。
     */
    public static void runSessionCleanup(MinecraftClient client, ClientPlayNetworkHandler disconnected, Runnable cleanup) {
        ClientPlaySessions.runSessionCleanup(client, disconnected, cleanup);
    }

    /** Pure rule: clean up unless a different, newer play handler is already current. 纯规则：除非已有更新的 play 处理器，否则执行清理。 */
    public static boolean shouldRunSessionCleanup(Object currentHandler, Object disconnectedHandler) {
        return ClientPlaySessions.shouldRunSessionCleanup(currentHandler, disconnectedHandler);
    }

    private static void registerFinalMomentHighlight() {
        GetInstinctHighlight.EVENT.register(target -> {
            if (!SparkDlcServerConnection.isConfirmedServer()) {
                return null;
            }
            PlayerEntity viewer = MinecraftClient.getInstance().player;
            if (viewer == null || !(target instanceof PlayerEntity targetPlayer)) {
                return null;
            }
            TraitWorldComponent traitWorld = TraitWorldComponent.KEY.get(viewer.getWorld());
            if (!traitWorld.isFinalMomentActive()) {
                return null;
            }
            GameWorldComponent game = GameWorldComponent.KEY.get(viewer.getWorld());
            if (!game.hasAnyRole(targetPlayer) || !GameFunctions.isPlayerPlayingAndAlive(targetPlayer)) {
                return null;
            }

            // Final Moment reveals every living player by faction color until the round ends.
            // 终局时刻会按阵营颜色高亮所有存活玩家，直到本局结束。
            return GetInstinctHighlight.HighlightResult.always(
                    LastStandFinalMomentService.finalMomentHighlightColorForViewer(
                            viewer,
                            targetPlayer,
                            game,
                            traitWorld.isFinalMomentLooseEnd(targetPlayer.getUuid()),
                            CoronerClientHooks.resolveKillerDisguiseInstinctColor(targetPlayer)
                    ),
                    GetInstinctHighlight.HighlightResult.PRIORITY_HIGH + 1
            );
        });
    }

    private static void registerEntityRenderers() {
        // The projectile renders its synced shuriken item stack, never the upstream generic knife texture.
        // 投射物始终渲染同步的手里剑物品模型，不复用上游通用飞刀贴图。
        EntityRendererRegistry.register(
                SparkDlcEntities.ninjaShuriken(),
                context -> new FlyingItemEntityRenderer<>(context, 1.0F, true)
        );
        // The thrown Throwing Knife renders its item stack, as the shuriken. / 投出的飞刀与手里剑一样渲染其物品。
        dev.caecorthus.sparkdlc.client.item.throwingknife.ThrowingKnifeClient.registerEntityRenderer();
        // The grappling hook draws its 3D head model and the chain to the owner's hand.
        // 钩爪绘制 3D 钩头模型与连到主人手上的锁链。
        NinjaGrapplingHookEntityRenderer.registerHeadModel();
        EntityRendererRegistry.register(SparkDlcEntities.ninjaGrapplingHook(), NinjaGrapplingHookEntityRenderer::new);
        EntityRendererRegistry.register(HunterEntities.hunterTrap(), HunterTrapEntityRenderer::new);
        // The Fruit Vendor's banana peel is drawn as its item lying flat on the floor.
        // 水果贩的香蕉皮按物品平放在地上绘制。
        EntityRendererRegistry.register(SparkDlcEntities.bananaPeel(), BananaPeelRenderer::new);
        // 夏目安安's book fang: the enchanting-table book rising from the floor and snapping shut.
        // 夏目安安的书页尖牙：从地面升起并猛然合上的附魔台之书。
        EntityRendererRegistry.register(SparkDlcEntities.natsumeBookFang(),
                dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeBookFangRenderer::new);
        // 夏目安安's Mischief pencil: its 3D model and its killer-instinct outline. / 夏目安安的捣蛋鬼：3D 模型与杀手本能描边。
        dev.caecorthus.sparkdlc.client.role.killer.natsume.NatsumeMischiefClient.register();
        // The thrown Shock Device renders its synced item stack like vanilla thrown items.
        // 投出的电击装置与原版投掷物一样渲染其同步的物品。
        EntityRendererRegistry.register(ControlExpertEntities.shockDevice(), FlyingItemEntityRenderer::new);
        // The thrown Holy Flash renders its synced item stack. / 投出的圣光弹渲染其同步的物品。
        EntityRendererRegistry.register(HolyFlashEntities.holyFlash(), FlyingItemEntityRenderer::new);
        // The flying shell draws its 3D model by stack type. / 飞行中的炮弹按物品种类绘制 3D 模型。
        EntityRendererRegistry.register(PotionGunnerEntities.potionShell(), PotionShellEntityRenderer::new);
        SeekerClientModule.registerEntityRenderers();
        // BEAR smoke round (WP0 stub renderer). / BEAR 烟雾榴弹（WP0 桩渲染器）。
        dev.caecorthus.sparkdlc.client.role.civilian.bear.BearClientModule.registerEntityRenderers();
        EntityRendererRegistry.register(SparkDlcEntities.magicianPlayback(), MagicianPlaybackEntityRenderer::new);
        // Raven Form world content: Homing Feather marker and black feather particle. / 化鸦世界内容：归羽标记与黑羽粒子。
        BlackRavenCrowWorldClient.register();
        // 狮身豪's "手"枪: loaded-model predicate, fist model and the spring-fist renderer (lattice + fist).
        // 狮身豪的“手”枪：装填模型谓词、拳头模型与弹簧拳头渲染器（剪刀架 + 拳头）。
        dev.caecorthus.sparkdlc.client.role.jiahao.sphinxhao.SphinxHaoGunClient.register();
        // Reality stabilization anchor: static Blockbench element model, placed by its item.
        // 现实稳定锚：由物品放置的静态 Blockbench 元素模型。
        EntityRendererRegistry.register(SparkDlcEntities.realityAnchor(),
                dev.caecorthus.sparkdlc.client.render.entity.RealityAnchorEntityRenderer::new);
        // Static rope: the thrown deployer in flight; once deployed, the planted device, the steel core and the rope.
        // 包芯静力绳：飞行中的投出放置器；放置后为插下的装置、钢芯与绳索。
        EntityRendererRegistry.register(SparkDlcEntities.staticRope(),
                dev.caecorthus.sparkdlc.client.item.staticrope.StaticRopeEntityRenderer::new);
        // The thrown Slime and Incendiary Grenades render their item stack like vanilla thrown items.
        // 投出的粘液弹与燃烧弹像原版投掷物一样渲染其物品。
        EntityRendererRegistry.register(SparkDlcEntities.slimeGrenade(), FlyingItemEntityRenderer::new);
        EntityRendererRegistry.register(SparkDlcEntities.incendiaryGrenade(), FlyingItemEntityRenderer::new);
        // The thrown Tomato (2026-12-09) renders its item stack like a vanilla thrown item.
        // 投出的西红柿（2026-12-09）像原版投掷物一样渲染其物品。
        EntityRendererRegistry.register(SparkDlcEntities.tomatoProjectile(), FlyingItemEntityRenderer::new);
        // The Effigy ghost art's decoy: the player model with its owner's skin.
        // 替身草人诡物的诱饵：带主人皮肤的玩家模型。
        EntityRendererRegistry.register(SparkDlcEntities.sackGhostEffigy(),
                dev.caecorthus.sparkdlc.client.role.killer.sackghost.SackGhostEffigyEntityRenderer::new);
        EntityRendererRegistry.register(SparkDlcEntities.newYearPigGrill(),
                dev.caecorthus.sparkdlc.client.role.neutral.newyearpig.NewYearPigGrillRenderer::new);
    }

    private static void registerGrandWitchCeremonialSwordBgm() {
        AmbienceUtil.registerBackgroundAmbience(new BackgroundAmbience(
                SparkDlcSounds.GRAND_WITCH_CEREMONIAL_SWORD_BGM,
                player -> SparkDlcServerConnection.isConfirmedServer()
                        && WitchWorldComponent.KEY.get(player.getWorld()).hasGrandWitchCeremonialSwordBgm(),
                20
        ));
    }
}
