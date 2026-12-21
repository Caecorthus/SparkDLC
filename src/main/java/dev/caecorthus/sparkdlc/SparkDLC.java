package dev.caecorthus.sparkdlc;

import dev.caecorthus.sparkdlc.command.SparkDlcCommands;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesCollisionCompatibility;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesHiddenEquipmentRegistry;
import dev.caecorthus.sparkdlc.event.RoleKitEvents;
import dev.caecorthus.sparkdlc.event.RoleEvents;
import dev.caecorthus.sparkdlc.faction.FactionCompatibilityEvents;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthService;
import dev.caecorthus.sparkdlc.health.BodyHealthSpectators;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionArmStrain;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionEffects;
import dev.caecorthus.sparkdlc.health.condition.BodyConditionService;
import dev.caecorthus.sparkdlc.item.blade.BladeStance;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.item.bat.WatheBat;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPoseHistory;
import dev.caecorthus.sparkdlc.health.medical.MedicalEffects;
import dev.caecorthus.sparkdlc.health.medical.MedicalSessions;
import dev.caecorthus.sparkdlc.health.medical.MedicalStamina;
import dev.caecorthus.sparkdlc.item.m16a4.M16A4Service;
import dev.caecorthus.sparkdlc.legacy.LegacyFiles;
import dev.caecorthus.sparkdlc.legacy.LegacyRegistryAliases;
import dev.caecorthus.sparkdlc.navigation.TaskNavigationService;
import dev.caecorthus.sparkdlc.net.SparkDlcPackets;
import dev.caecorthus.sparkdlc.net.version.SparkDlcVersionHandshake;
import dev.caecorthus.sparkdlc.record.MatchRecordBroadcaster;
import dev.caecorthus.sparkdlc.record.PsychoRecorder;
import dev.caecorthus.sparkdlc.replay.SparkReplayBootstrap;
import dev.caecorthus.sparkdlc.replay.role.RoleKitReplayFormatters;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertEntities;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelRules;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistEffects;
import dev.caecorthus.sparkdlc.role.civilian.knight.CrossSwordStabService;
import dev.caecorthus.sparkdlc.role.civilian.saint.flash.HolyFlashEntities;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorDomainService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorLightsaberCombatService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorParticles;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorPistolService;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerSounds;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerEntities;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEntities;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenFeatherRegistry;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterEffects;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterEntities;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterShotgunAimClaims;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterEntities;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterParticles;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.FocusedFootstepsEffects;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherEntities;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithParticipationRules;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.zone.AbyssListenerEntities;
import dev.caecorthus.sparkdlc.role.witch.curser.CurserFeatureService;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionGunnerEntities;
import dev.caecorthus.sparkdlc.role.witch.riftwalker.gate.RiftGateEntities;
import dev.caecorthus.sparkdlc.round.antifastround.AntiFastRoundBootstrap;
import dev.caecorthus.sparkdlc.round.mapreset.LobbyMapResetBootstrap;
import dev.caecorthus.sparkdlc.mapedit.MapSelectionSettings;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.round.revive.FinalDeaths;
import dev.caecorthus.sparkdlc.round.revive.RevivalOffers;
import dev.caecorthus.sparkdlc.round.start.RoundStartHandGuard;
import dev.caecorthus.sparkdlc.skill.BuiltInWitchSkills;
import dev.caecorthus.sparkdlc.team.CaecorthusTeamSync;
import dev.caecorthus.sparkdlc.trait.civilian.jester.JesterTraitService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandFinalMomentService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandService;
import dev.caecorthus.sparkdlc.trait.lifecycle.TraitGameHooks;
import dev.caecorthus.sparkdlc.trait.registry.BuiltInTraits;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.trait.replay.TraitReplayEvents;
import dev.caecorthus.sparkdlc.trait.replay.TraitReplayTooltips;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Common entrypoint of SparkDLC, and the whole common start-up of the mod: {@link #onInitialize} is the list of
 * steps, each step is a method below that names what it registers.
 *
 * <p><b>The order of the steps and of the calls inside them is behaviour, not layout.</b> Listeners on one event run
 * in registration order and many of them are first-wins or edit a shared list (kill, win-condition, shop, door,
 * blackout, chat and login-query events); the faction policy lists (effective-faction resolvers, player-affect
 * rules, collision exemptions) are evaluated in registration order; a creative tab lists items in the order of its
 * entries. The sequence is the one the mod had as five separate mods started in mod-id order (faction and round
 * services, then the kits of the Wathe and NoellesRoles roles, then traits, then the mod's own roles), and
 * {@code ./gradlew runGameTest -PstartupOrderDump=<dir>} writes it down so that two builds can be compared. Add a
 * new registration at the end of the step it belongs to; move an existing one only with that comparison in hand.</p>
 *
 * SparkDLC 的通用入口，也是本模组通用端的全部启动流程：{@link #onInitialize} 是步骤清单，每个步骤是下方的一个方法，
 * 方法名说明它注册的内容。
 *
 * <p><b>步骤之间以及步骤内部调用的顺序属于行为，而不是排版。</b>同一事件的监听器按注册顺序执行，其中许多是先到先得或会修改
 * 共享列表（击杀、胜利条件、商店、门、停电、聊天与登录查询事件）；阵营策略列表（生效阵营解析器、玩家影响规则、碰撞豁免）
 * 按注册顺序求值；创造模式物品栏按条目顺序列出物品。该顺序沿用本模组还是五个独立 mod 时按 mod id 启动的顺序（阵营与对局服务，
 * 然后是 Wathe 与 NoellesRoles 职业的套件，然后是词条，最后是本模组自有职业），
 * {@code ./gradlew runGameTest -PstartupOrderDump=<目录>} 会把它写下来，以便比较两个构建。新增注册请追加到所属步骤的末尾；
 * 只有拿着这份比较结果才可以移动已有的注册。</p>
 */
public final class SparkDLC implements ModInitializer {
    public static final String MOD_ID = "sparkdlc";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** An id of this mod: {@code sparkdlc:<path>}. / 本模组的 id：{@code sparkdlc:<path>}。 */
    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        // Files written under the old names, before any feature reads the new ones (the team-list cache is read by
        // the faction and round services on both sides; the client-only files follow in SparkDLCClient).
        // 以旧名字写出的文件，要在任何功能读取新名字之前带过来（团队名单缓存在两端都由阵营与对局服务在启动时读取；
        // 仅客户端的文件在 SparkDLCClient 中处理）。
        LegacyFiles.carryOverCommon(FabricLoader.getInstance().getConfigDir());
        startFactionAndRoundServices();
        registerRoleKitContent();
        // Payload types and server receivers of the whole mod. They are kept per payload id, so this line has no
        // order to keep; it stands where the first of the three former hubs was called, before any listener that
        // could send or receive one. / 全模组的数据包类型与服务端接收器。它们按数据包 id 保存，因此这一行没有需要保持的顺序；
        // 它位于原先三个注册中心中最先被调用的那个的位置，早于任何可能收发这些数据包的监听器。
        SparkDlcPackets.register();
        registerRoleKitGameplay();
        // The one version handshake. Its login query has no order to keep, but its play confirmation is sent from a
        // player-join listener: the role kits registered theirs before it and the traits and the mod's own roles
        // register theirs after it, as it was while the trait system sent the first of two confirmations. A client
        // behind a proxy is confirmed by that packet alone, so what a join listener sends reaches it before or after
        // the confirmation according to this place.
        // 唯一的版本握手。登录查询没有需要保持的顺序，但 play 确认由玩家加入监听器发送：职业套件的加入监听器在它之前注册，
        // 词条与本模组自有职业的在它之后注册，与原先由词条系统发送两个确认中的第一个时相同。代理之后的客户端只靠这个数据包确认，
        // 因此加入监听器发送的内容先于还是晚于确认到达客户端，取决于这个位置。
        SparkDlcVersionHandshake.registerServer();
        registerTraits();
        registerOwnRoleContent();
        registerOwnRolesAndSkills();
        registerOwnRoleGameplay();
        registerBodyHealth();
        registerBlades();
        registerProtections();
        // Every command of the mod, and the old command names, in one place.
        // 本模组的全部命令以及旧命令名，统一在一处注册。
        SparkDlcCommands.register();
        // One creative tab for the whole mod, once every feature has registered its items.
        // 所有功能注册完物品后，注册全模组唯一的创造模式物品栏。
        SparkDlcItemGroups.register();
        // Old registry ids of the five former mods, once every new id is registered and before the registries freeze.
        // 五个旧模组的旧注册表 id：在所有新 id 注册完成之后、注册表冻结之前设为别名。
        LegacyRegistryAliases.register();
        // Task navigation (the owner-only route guide): its tick, round, player and block-update listeners, appended
        // last so every earlier listener keeps its place; it hooks nothing that runs before it.
        // 任务导航（仅本人可见的路线引导）：其 tick、对局、玩家与方块更新监听器，追加在最后，所有更早的监听器位置不变；
        // 它不挂接任何先于它运行的东西。
        TaskNavigationService.register();
        // Static rope gear (the killer and Impostor power ascender, the killer shop's rope deployer): its tick, round,
        // reset and disconnect listeners, appended last for the same reason; it hooks nothing that runs before it.
        // 静力绳装备（杀手与内鬼的动力爬绳器、杀手商店的包芯静力绳放置器）：其 tick、对局、重置与断线监听器，出于同样的原因
        // 追加在最后；它不挂接任何先于它运行的东西。
        StaticRopeService.register();
        // Round-start map briefing: one ON_FINISH_INITIALIZE listener, appended after task navigation and static rope so
        // every earlier listener keeps its place; it reads the round once and changes nothing.
        // 开局地图简报：一个 ON_FINISH_INITIALIZE 监听器，追加在任务导航与静力绳之后，所有更早的监听器位置不变；
        // 它只读取一次对局，不做任何改动。
        dev.caecorthus.sparkdlc.mapintro.MapIntroService.register();
        // Speaking-player HUD (who the listener hears): its tick and stop listeners, appended after task navigation,
        // static rope and the map briefing. / 说话玩家列表（听者正在听见谁）：其 tick 与停服监听器，追加在任务导航、静力绳和
        // 地图简报之后。
        dev.caecorthus.sparkdlc.voice.hud.SpeakerActivityService.register();
        // The time stop (「The World」, 2026-12-08): its two sounds, the tick, round, join, disconnect and stop listeners
        // and the frozen players' interaction lock, appended last so every earlier listener keeps its place. Roles add
        // their mover rules from their own steps; the rules are only asked when a stop starts.
        // 时停（「The World」，2026-12-08）：两条声音、tick、对局、加入、断线与停服监听器，以及被冻结者的交互锁，追加在最后，
        // 所有更早的监听器位置不变。职业在各自的步骤中添加可行动规则；这些规则只在时停开始时被询问。
        dev.caecorthus.sparkdlc.timestop.TimeStopService.register();
        // The Slime and Incendiary Grenades (items of no role, 2026-12-08): the sparkdlc:slimed effect, the areas'
        // end-of-world-tick step and their finalize and stop cleanup, appended last so every earlier listener keeps its
        // place; the effect is the last status effect registered, so no earlier raw id moves.
        // 粘液弹与燃烧弹（不属于任何职业的物品，2026-12-08）：sparkdlc:slimed 效果、区域的世界刻末步骤及其收尾与停服清理，追加在
        // 最后，所有更早的监听器位置不变；该效果是最后注册的状态效果，因此更早的原始 id 都不移动。
        dev.caecorthus.sparkdlc.item.areagrenade.AreaGrenadeService.register();
        // The two instinct moodles (2026-12-13): display-only effects, registered after sparkdlc:slimed, the last effect
        // before them, so no earlier raw id moves. / 两个本能 moodle（2026-12-13）：仅用于显示的效果，在它们之前最后注册的
        // sparkdlc:slimed 之后注册，因此更早的原始 id 都不移动。
        dev.caecorthus.sparkdlc.instinct.InstinctMoodleEffects.register();
        // Brave and the Specter's fear moodle (sparkdlc:brave, sparkdlc:specter_fear, 2026-12-15), the last status effects
        // registered, so no earlier raw id moves. / 勇敢与幽魂恐惧的 moodle（sparkdlc:brave、sparkdlc:specter_fear，
        // 2026-12-15），最后注册的状态效果，因此更早的原始 id 都不移动。
        dev.caecorthus.sparkdlc.role.killer.specter.SpecterEffects.register();
        // The Handcuffs' moodle (sparkdlc:handcuffed, 2026-12-16): a display-only effect, registered after
        // sparkdlc:specter_fear, the last effect before it, so no earlier raw id moves. / 手铐的 moodle
        // （sparkdlc:handcuffed，2026-12-16）：仅用于显示的效果，在它之前最后注册的 sparkdlc:specter_fear 之后注册，因此更早的
        // 原始 id 都不移动。
        dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsEffects.register();
        // The Rival Longblade (an item of no role, 2026-12-08): its two blade-clash sounds, registered last so no earlier
        // raw id moves, then its attack routing, death and round-end deletion, appended last so every earlier listener
        // keeps its place. / 对立长刀（不属于任何职业的物品，2026-12-08）：两条拼刀声音，最后注册，更早的原始 id 都不移动；然后是其
        // 攻击分派、死亡与对局结束时的删除，追加在最后，所有更早的监听器位置不变。
        SparkDlcSounds.registerRivalBladesSounds();
        dev.caecorthus.sparkdlc.item.rivallongblade.RivalLongbladeService.register();
        // The Barbarian Blade (an item of no role, 2026-12-09): its blade profile, death and round-end deletion,
        // appended last so every earlier listener keeps its place.
        // 野人利刃（不属于任何职业的物品，2026-12-09）：其刀刃配置、死亡与对局结束时的删除，追加在最后，所有更早的监听器位置不变。
        dev.caecorthus.sparkdlc.item.barbarianknife.BarbarianKnifeService.register();
        // The Tomato (an item of no role, 2026-12-09): its splat sound, registered last so no earlier sound's raw id
        // moves, then the end of trips and sauce at a reset or a death and the round-end sweep of flying tomatoes,
        // appended last so every earlier listener keeps its place.
        // 西红柿（不属于任何职业的物品，2026-12-09）：碎裂声最后注册，更早的声音原始 id 都不移动；然后是重置或死亡时结束摔倒与
        // 番茄酱、回合结束时清除飞行中的西红柿，追加在最后，所有更早的监听器位置不变。
        SparkDlcSounds.registerTomatoSounds();
        dev.caecorthus.sparkdlc.item.tomato.TomatoService.register();
        // The Ora Fist and the Ripple (items of no role, 2026-12-09): the fist's doors, rush and its endings, then the
        // Ripple, appended last so every earlier listener keeps its place.
        // 欧拉一拳与波纹之力（不属于任何职业的物品，2026-12-09）：欧拉一拳的开门、连打及其结束，然后是波纹之力，追加在最后，所有
        // 更早的监听器位置不变。
        dev.caecorthus.sparkdlc.item.orafist.OraFistService.register();
        // Team fight mode (owner 2026-12-05): the mode, its payloads, its truce and instinct rules, the kill reward,
        // the kit hand-out and the Operator shop, appended last: its ON_FINISH_INITIALIZE listener must run after the
        // tablet grant and its BuildShopEntries listener after every other one, and it hooks nothing that runs
        // before it. / 团队战模式（所有者 2026-12-05）：模式本身、数据包、非交战与本能规则、击杀奖励、装备发放与干员商店，
        // 追加在最后：它的 ON_FINISH_INITIALIZE 监听器必须在发放平板之后运行，BuildShopEntries 监听器必须在其他所有监听器
        // 之后运行；它不挂接任何先于它运行的东西。
        dev.caecorthus.sparkdlc.gamemode.teamfight.TeamFightService.register();
        // Demolition mode (owner 2026-12-06), right after the team fight it is built on: its ON_FINISH_INITIALIZE
        // listener hands the bomb out after the team fight's kits, and its instinct policy answers above the team
        // fight's. / 爆破模式（所有者 2026-12-06），紧随它所依托的团队战：它的 ON_FINISH_INITIALIZE 监听器在团队战发放配装之后
        // 发放炸弹，它的本能策略以高于团队战的优先级作答。
        dev.caecorthus.sparkdlc.gamemode.demolition.DemolitionService.register();
        // Rain-Prayer Village mode (owner 2026-12-13), right after the team fight modes: its ON_FINISH_INITIALIZE
        // listener hands the Operators' kits out after the tablet grant, as the team fight's does, and its instinct
        // policy answers above the team fight's, which skips everything for an Operator.
        // 祈雨村模式（所有者 2026-12-13），紧随团队战各模式：它的 ON_FINISH_INITIALIZE 监听器与团队战的一样在发放平板之后发放
        // 干员的装备，它的本能策略以高于团队战的优先级作答（团队战的策略对干员跳过一切）。
        dev.caecorthus.sparkdlc.gamemode.rainvillage.RainVillageService.register();
        // TACZ Refabricated (optional): no prone position in a murder round (owner 2026-12-07), one start-of-tick
        // listener, only when TACZ is loaded; appended after team fight, which hooks nothing it depends on.
        // TACZ Refabricated（可选）：谋杀对局中不能趴下（所有者 2026-12-07），一个刻开始监听器，仅在加载了 TACZ 时注册；
        // 追加在团队战之后，团队战不依赖它挂接的任何东西。
        dev.caecorthus.sparkdlc.compat.tacz.TaczCrawlModes.register();
        dev.caecorthus.sparkdlc.compat.SreMapBlocks.register();
        dev.caecorthus.sparkdlc.compat.mapcontent.MapContentBlocks.register();
        dev.caecorthus.sparkdlc.compat.mapcontent.SceneItems.register();
        dev.caecorthus.sparkdlc.compat.mapcontent.task.MapTaskService.register();
        dev.caecorthus.sparkdlc.compat.mapcontent.player.MapPlayerBaselineService.register();
        dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneAmbienceParticles.register();
        dev.caecorthus.sparkdlc.compat.mapcontent.scene.SceneAmbience.register();
        dev.caecorthus.sparkdlc.compat.mapcontent.LinkedMapScenes.register();
        // Teleport pads (owner 2026-12-14): one end-of-server-tick check that moves players standing on a linked pad,
        // appended last so every earlier listener keeps its place.
        // 传送点（所有者 2026-12-14）：一个服务器刻末检查，移动站在已绑定传送点上的玩家，追加在最后，所有更早的监听器位置不变。
        dev.caecorthus.sparkdlc.block.teleport.TeleportPadService.register();
        // The round's map interaction lock (2026-12-14): one entity-use and one entity-attack callback that keep a playing
        // player away from the map's storage and loot props, appended last so every earlier listener keeps its place;
        // the block half is a mixin (MapInteractionLockMixin) and registers nothing. / 对局地图交互锁（2026-12-14）：
        // 一个实体使用与一个实体攻击回调，让参与对局的玩家无法使用地图里的储物与可取物道具，追加在最后，所有更早的监听器
        // 位置不变；方块部分是混入（MapInteractionLockMixin），不注册任何东西。
        dev.caecorthus.sparkdlc.round.interaction.MapInteractionLock.register();
        // Map editing (2026-12-14): an editor's entity uses and attacks count as unsaved work, since they write no block.
        // / 地图编辑（2026-12-14）：编辑者对实体的使用与攻击不写方块，计为未保存工作。
        dev.caecorthus.sparkdlc.mapedit.MapEditChangeLedger.registerActivityHooks();
        // The Handcuffs (owner 2026-12-16): the hands lock of a cuffed player, the empty-hand take-off and the cleanup,
        // appended last so every earlier listener keeps its place; the lock orders its own phase before the phases
        // that act ahead of the default one. / 手铐（所有者 2026-12-16）：被铐玩家的双手锁、空手取下与清理，追加在最后，所有
        // 更早的监听器位置不变；该锁会把自己的阶段排在那些先于默认阶段行动的阶段之前。
        dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsService.register();
        dev.caecorthus.sparkdlc.role.civilian.bartender.ShakerScreenHandler.register();
        // Merchants (owner 2026-12-15): one entity-use callback in a phase after every lock, and the replay line of
        // their purchases; appended last. / 商人（所有者 2026-12-15）：一个排在所有锁定之后的实体使用回调，以及其购买的回放
        // 文本；追加在最后。
        dev.caecorthus.sparkdlc.merchant.MerchantService.register();
        // With Easy NPC installed only: one entity-load callback in a phase before the default one. / 仅在装有 Easy NPC 时：
        // 一个排在默认阶段之前的实体加载回调。
        dev.caecorthus.sparkdlc.compat.easynpc.EasyNpcMapCopies.register();
    }

    /**
     * The faction registry with the native factions and the faction win service, NoellesRoles collision glue,
     * compatibility events, replay, match record, anti-fast-round, lobby map reset, the round-start empty hand,
     * revival offers and team sync.
     * 阵营注册表（含原生阵营与阵营胜利服务）、NoellesRoles 碰撞兼容、兼容事件、回放、对局记录、防速通、
     * 大厅地图重置、开局空手、复活邀请与团队名单同步。
     */
    private static void startFactionAndRoundServices() {
        SparkFactionApi.bootstrap();
        NoellesCollisionCompatibility.register();
        FactionCompatibilityEvents.register();
        SparkReplayBootstrap.register();
        MatchRecordBroadcaster.register();
        PsychoRecorder.register();
        AntiFastRoundBootstrap.register();
        dev.caecorthus.sparkdlc.compat.SlimeModStorageCompat.install();
        LobbyMapResetBootstrap.register();
        RoundStartHandGuard.register();
        // Revival offers: expiry, disconnect and round-boundary listeners; the payloads are in the packet hub.
        // 复活邀请：过期、断线与回合边界监听器；数据包在数据包注册中心。
        RevivalOffers.register();
        // Final deaths: the round and server boundaries that empty the set. / 终局死亡：清空集合的回合与服务器边界。
        FinalDeaths.register();
        CaecorthusTeamSync.start();
    }

    /**
     * Sounds, entities, data components, blocks and items of the kits for the Wathe and NoellesRoles roles.
     * Wathe 与 NoellesRoles 职业套件的声音、实体、数据组件、方块与物品。
     */
    private static void registerRoleKitContent() {
        SparkDlcSounds.registerRoleKitSounds();
        SparkDlcEntities.registerRoleKitEntities();
        SparkDlcDataComponents.register();
        SparkDlcBlocks.registerSabotageFixtures();
        SparkDlcItems.registerRoleKitItems();
        SparkDlcItemGroups.registerRoleKitSection();
    }

    /**
     * Event listeners and replay formatters of those kits, of sabotage, the tablet and the killer team economy.
     * 这些套件以及破坏、平板电脑与杀手团队经济的事件监听器和回放格式化器。
     */
    private static void registerRoleKitGameplay() {
        RoleKitEvents.register();
        RoleKitReplayFormatters.register();
        // No purchase with a stack on the cursor of the limited inventory. Its ShopPurchase.BEFORE listener is in a
        // phase of its own ahead of the default one, so it has no order to keep among the listeners above and below.
        // 受限物品栏的光标上拿着物品堆时不能购物。它的 ShopPurchase.BEFORE 监听器位于先于默认阶段的独立阶段，因此与上下方的
        // 监听器之间没有需要保持的顺序。
        dev.caecorthus.sparkdlc.inventory.LimitedInventoryShopGuard.register();
    }

    /**
     * Data component, particles and sounds of the trait system, the built-in traits and their services and replay
     * texts. 词条系统的数据组件、粒子与声音，内置词条及其服务和回放文本。
     */
    private static void registerTraits() {
        SparkDlcParticles.register();
        SparkDlcSounds.registerTraitSounds();
        BuiltInTraits.register();
        MapSelectionSettings.register(new MapSelectionSettings.Traits(
                () -> TraitRegistry.values().stream().map(trait -> new MapSelectionSettings.TraitOption(
                        trait.id(), trait.nameTranslationKey(), trait.color())).toList(),
                world -> {
                    var settings = new net.minecraft.nbt.NbtCompound();
                    TraitWorldComponent.KEY.get(world).writeToNbt(settings, world.getRegistryManager());
                    return settings;
                },
                (world, settings) -> TraitWorldComponent.KEY.get(world).readFromNbt(settings, world.getRegistryManager()),
                (world, changes) -> {
                    var component = TraitWorldComponent.KEY.get(world);
                    changes.forEach((id, enabled) -> {
                        if (component.isTraitEnabled(id) != enabled) component.setTraitEnabled(id, enabled);
                    });
                }), (id, kind) -> dev.caecorthus.sparkdlc.legacy.LegacyIds.canonical(id, kind));
        LastStandService.register();
        LastStandFinalMomentService.register();
        JesterTraitService.register();
        TraitGameHooks.register();
        TraitReplayTooltips.register();
        TraitReplayEvents.registerFormatters();
    }

    /**
     * Sounds, particles, status effects, entities, data components and items of the mod's own roles, and the items
     * NoellesRoles hides in other players' hands. Items come after the data components they carry and before the
     * hidden-equipment registrations that name them.
     * 本模组自有职业的声音、粒子、状态效果、实体、数据组件与物品，以及交给 NoellesRoles 在他人手中隐藏的物品。
     * 物品位于其携带的数据组件之后、点名它们的隐藏装备注册之前。
     */
    private static void registerOwnRoleContent() {
        SparkDlcSounds.registerRoleSounds();
        SaviorParticles.register();
        SeekerSounds.register();
        HunterEffects.register();
        OrthopedistEffects.register();
        GuardianAngelEffects.register();
        FocusedFootstepsEffects.register();
        HunterEntities.register();
        SpecterEntities.register();
        SpecterParticles.register();
        ControlExpertEntities.register();
        AbyssListenerEntities.register();
        RiftGateEntities.register();
        SeekerEntities.register();
        HolyFlashEntities.register();
        PotionGunnerEntities.register();
        MiniWitherEntities.register();
        BlackRavenCrowEntities.register();
        BlackRavenFeatherRegistry.register();
        // BEAR smoke round entity type. / BEAR 烟雾榴弹实体类型。
        dev.caecorthus.sparkdlc.role.civilian.bear.launcher.BearEntities.register();
        SparkDlcItems.registerRoleItems();
        // BEAR items (launcher, smoke round, Rys-T, earplugs), after the data components they carry and before the tab.
        // BEAR 物品（发射器、烟雾榴弹、Rys-T、耳塞），位于其携带的数据组件之后、物品栏之前。
        dev.caecorthus.sparkdlc.role.civilian.bear.BearItems.register();
        SparkDlcItemGroups.registerRoleSection();
        SparkDlcEntities.registerRoleEntities();
        // NoellesRoles remains the packet-filter owner; this mod only extends its hidden-item predicate.
        // NoellesRoles 仍负责装备包过滤，本模组这里只扩展其隐藏物品判定。
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.perfumeEssence());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.cologne());
        // Only the Orthopedist's shop sells it, so a visible one in the hand would expose the role like the Cologne.
        // 只有骨科大夫的商店出售它，手中可见的外骨骼会像古龙水一样暴露身份。
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.exoskeleton());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.blackRavenLedger());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.timeStealerClock());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.timeStealerGiftWatch());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.timeStamp());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.blackRavenMask());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.prophetNecrology());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.tollBell());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.seekerCar());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.seekerCamera());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.reconScanner());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.detectionDevice());
        // Angler: the rod, bait and every non-weapon fish; the Key Fish and Swordfish stay visible on purpose.
        // 钓鱼佬：鱼竿、鱼饵与所有非武器类的鱼；钥匙鱼与剑鱼刻意保持可见。
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.fishingRod());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.fishBait());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.salmon());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.cod());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.clownfish());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.goldfish());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.glimmerfish());
        // Blind: the cane is hidden in round (D9); a held ComTac would expose the role the same way.
        // 盲人：盲杖局内隐藏（D9）；手持的 ComTac 同样会暴露身份。
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.whiteCane());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.comTac());
        // Abyss Listener: the bound Shriek Gun is hidden in hand (owner default N11); the flask stays visible.
        // 聆渊者：绑定的啸音铳手持时对他人隐藏（所有者默认 N11）；孢瓶保持可见。
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.shriekGun());
        // Riftwalker: the Rift Gate stack is hidden in hand, like the Seeker devices.
        // 隙行者：裂隙门手持时对他人隐藏，与搜寻者设备相同。
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.riftGate());
        // 泽渡可可: the lightstick and the Split Screen are hidden in hand, so neither her shop nor her audience shows.
        // 泽渡可可：应援棒与小分屏手持时对他人隐藏，既不暴露她的商店，也不暴露她的观众。
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.kokoLightstick());
        NoellesHiddenEquipmentRegistry.register(SparkDlcItems.kokoSplitScreen());
        // Ghost arts: hidden in hand for whoever holds one (by item, never by role). The client half, which also
        // empties the holder's own hand and a spectator's view, is client.role.killer.sackghost.GhostArtHandVisibility.
        // 诡物：无论谁手持都隐藏（按物品，从不按职业）。客户端部分（同时清空持有者自己手中以及旁观者视角中的模型）见
        // client.role.killer.sackghost.GhostArtHandVisibility。
        for (dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt art
                : dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt.values()) {
            NoellesHiddenEquipmentRegistry.register(SparkDlcItems.ghostArt(art));
        }
    }

    /**
     * The Witch, Murderous Witch and Jiahao factions with every role of the mod, then the built-in skills.
     * 魔女、杀意魔女与嘉豪阵营及本模组的全部职业，然后是内置技能。
     */
    private static void registerOwnRolesAndSkills() {
        SparkDlcRoles.register();
        BuiltInWitchSkills.register();
    }

    /**
     * The services that register listeners together with their payloads, hitbox history, the event listeners of the
     * mod's own roles, forced cooldowns, the Wraith text-chat gates and the Assassin guess order refreshed once the
     * server has started. 连同数据包一起注册监听器的服务、碰撞箱历史、本模组自有职业的事件监听器、强制冷却、冤魂文字聊天限制，
     * 以及服务器启动后刷新的刺客猜测顺序。
     */
    private static void registerOwnRoleGameplay() {
        // These five register event listeners (kill, death, attack, tick, disconnect and server-stop cleanup) next to
        // their own payloads, so they keep the place and the order they had inside the former packet hub of the
        // mod's own roles: first in this step. / 这五个服务在注册自身数据包的同时注册事件监听器（击杀、死亡、攻击、tick、
        // 断线与停服清理），因此保持它们在原自有职业数据包注册中心内的位置与顺序：位于本步骤最前。
        CrossSwordStabService.register();
        SaviorPistolService.register();
        SaviorLightsaberCombatService.register();
        SaviorDomainService.register();
        HunterShotgunAimClaims.register();
        PlayerHitboxHistory.register();
        CurserFeatureService.register();
        RoleEvents.register();
        dev.caecorthus.sparkdlc.cooldown.provider.RoleForcedCooldowns.register();
        // The M16A4 (an item of no role): its reload intent and recoil payloads, the reload timer with its cleanup
        // listeners and its replay line. Appended after every role service, so each earlier listener keeps its place.
        // M16A4（不属于任何职业的物品）：换弹意图与后坐数据包、换弹计时及其清理监听器，以及回放文本。追加在所有职业服务
        // 之后，既有监听器的位置都不变。
        M16A4Service.register();
        // 侠客 and 双面怜人 (PR #21): their listeners and terminal death reason, appended after the M16A4 for the same
        // reason, so every earlier listener keeps its place. / 侠客与双面怜人（PR #21）：其监听器与终结死因，出于同样的
        // 原因追加在 M16A4 之后，所有更早的监听器位置不变。
        dev.caecorthus.sparkdlc.role.civilian.xiake.XiaKe.registerGameplay();
        dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedPairing.register();
        // The dual-select game mode (PR #7): the mode, its pick payload and the drop of an abandoned pick. Appended
        // after PR #21, so every earlier listener keeps its place. / 双选模式（PR #7）：模式本身、选择数据包与被放弃抉择的
        // 清理。追加在 PR #21 之后，所有更早的监听器位置不变。
        dev.caecorthus.sparkdlc.gamemode.dualselect.DualSelectService.register();
        // The self-select game mode (owner 2026-12-14): the mode and its payloads. Registered beside the dual-select
        // mode; it adds no listener to an ordered event here. / 自选模式（所有者 2026-12-14）：模式本身及其数据包。与双选
        // 模式相邻注册；这里不向任何有序事件添加监听器。
        dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectService.register();
        // The Apprentice Wand (an item of no role, 2026-12-08): its replay line, its fields' world tick and round
        // cleanup, and the revolver it leaves on its holder's death or live-round disconnect. Appended after the
        // dual-select mode, so every earlier listener keeps its place. / 见习法杖（不属于任何职业的物品，2026-12-08）：
        // 回放文本、领域的世界刻与回合清理，以及持有者死亡或对局中断线时留下的左轮。追加在双选模式之后，所有更早的监听器位置不变。
        dev.caecorthus.sparkdlc.item.apprenticewand.ApprenticeWandService.register();
        // 孤行者 Lone Walker and the 难民 Refugee trait (PR #53, the fourth StarRailExpress crossover, 2026-12-08): the
        // Lone Walker's loadout, buffs, win and kill effects, the Refugee's revival queue, the Lone Walker Moment and
        // its rewind. Appended after the Apprentice Wand, so every earlier listener keeps its place.
        // 孤行者与难民词条（PR #53，第四个 StarRailExpress 联动，2026-12-08）：孤行者的装备、增益、胜利与击杀特效，难民的复活
        // 队列、孤行者时刻及其回溯。追加在见习法杖之后，所有更早的监听器位置不变。
        dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerService.register();
        dev.caecorthus.sparkdlc.role.neutral.lonewalker.RefugeeComponent.register();
        dev.caecorthus.sparkdlc.role.neutral.lonewalker.LoneWalkerMomentManager.register();
        // Next-hit sight (2026-12-14): the Blade of Justice's and the Dream axe's pending pair marks, synced at the end of
        // each server tick to the player who struck them. Appended after the Lone Walker, so every earlier listener
        // keeps its place; it only sends packets. / 下一击透视（2026-12-14）：义之剑与巨幕铁斧的待定成对标记，在每个服务端刻
        // 结束时同步给打出标记的玩家。追加在孤行者之后，所有更早的监听器位置不变；它只发送数据包。
        dev.caecorthus.sparkdlc.item.lethalmark.LethalMarks.register();
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(
                (message, sender, params) -> mayUseTextChat(sender)
        );
        ServerMessageEvents.ALLOW_COMMAND_MESSAGE.register((message, source, params) -> {
            ServerPlayerEntity sender = source.getPlayer();
            return sender == null || mayUseTextChat(sender);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> SparkDlcRoles.refreshAssassinGuessRoleOrder());
        // The communication rules of a self-select opening: their clean-up on server stop and on a disconnect. Appended
        // at the end of this step, so every earlier listener keeps its place; the chat gate above already asks them.
        // 自选局开局阶段的交流规则：服务器停止与玩家断线时的清理。追加在本步骤末尾，所有更早的监听器位置不变；上面的聊天门槛已会询问它们。
        dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComms.register();
    }

    /**
     * The body-health pool: its reset on Wathe's {@code ResetPlayer} and on a death ({@code KillPlayer.AFTER}). It
     * belongs to no role, kit or trait and was added after the fusion, so it is a step of its own after every
     * gameplay step: its listeners run after every older listener of those two events and none of them changes place. The pose history of the body-part hitboxes
     * records at the end of each server tick, after every older end-of-tick listener for the same reason.
     * 部位血量池：在 Wathe 的 {@code ResetPlayer} 时以及死亡时（{@code KillPlayer.AFTER}）重置。它不属于任何职业、套件或
     * 词条，且在融合之后新增，因此单独成为排在所有玩法步骤之后的一步：它的监听器在这两个事件所有更早的监听器之后执行，
     * 后者的位置均不变。部位命中箱的
     * 姿态历史在每个服务端刻结束时记录，出于同样的原因排在所有更早的刻末监听器之后。
     */
    private static void registerBodyHealth() {
        BodyHealthService.register();
        BodyPoseHistory.register();
        // Body conditions (2026-12-01): their status effects, then their wound listener, round edges and end-of-tick
        // step, appended after the pool's own steps so that every listener above keeps its place; the end-of-tick
        // step runs after the pose history's.
        // 伤病状态（2026-12-01）：先注册其状态效果，再注册其伤口监听器、回合节点与刻末步骤；追加在血量池自身的步骤之后，
        // 使上方每个监听器的位置不变；刻末步骤在姿态历史之后执行。
        BodyConditionEffects.register();
        BodyConditionService.register();
        // The arm strain of a hand action observes Fabric's five interaction callbacks from a phase of its own.
        // 手部动作造成的手臂劳损在自己的阶段中观察 Fabric 的五个交互回调。
        BodyConditionArmStrain.register();
        // Medical items (2026-12-01): their two effects (vigor, the hidden regeneration fatigue), then the inventory
        // sessions and the stamina of the two effects, each an end-of-tick step appended after the body conditions' own.
        // 医疗物品（2026-12-01）：先注册其两个效果（活力、隐藏的再生疲劳），再注册背包会话与这两个效果的体力部分，各为一个刻末
        // 步骤，追加在伤病状态自身的步骤之后。
        MedicalEffects.register();
        MedicalSessions.register();
        MedicalStamina.register();
        // The pool as the landing of health mode and the bleed-out resolver of the death cause (2026-12-03, mode
        // parity): two entries of the attack core, no listener, so nothing above changes place.
        // 血量池作为血量模式的落点，以及死因的流血致死解析器（2026-12-03，模式互通）：攻击核心的两项登记，不是监听器，
        // 因此上方没有任何东西改变位置。
        Attacks.registerPoolLanding(BodyDamageService.POOL);
        DeathCause.registerResolver(BodyConditionService::resolveDeath);
        // Spectators' view of the living players' health (2026-12-03): an end-of-tick catch-up sync for a player who
        // has just become a spectator, appended last; it only sends packets.
        // 旁观者查看存活玩家血量（2026-12-03）：为刚成为旁观者的玩家补发同步的刻末步骤，追加在最后；它只发送数据包。
        BodyHealthSpectators.register();
        // The ward (owner 2026-12-13): cleared by ResetPlayer and by a death, appended last so that every listener
        // above keeps its place.
        // 灵障（所有者 2026-12-13）：由 ResetPlayer 与死亡清空，追加在最后，使上方每个监听器的位置不变。
        dev.caecorthus.sparkdlc.health.ward.Wards.register();
        // The vitality (owner 2026-12-15): its condition exemption, its ends and its shield's recovery; appended last.
        // 单条生命（所有者 2026-12-15）：它的伤病豁免、结束时机与护盾恢复；追加在最后。
        dev.caecorthus.sparkdlc.health.vitality.VitalityService.register();
    }

    /**
     * The blade mechanic of body-health mode ({@code item.blade}): the use-key guard of the raised stance, the plain
     * click of every blade as a rule of the health feature, and the weapons themselves (so far the Wathe knife,
     * {@code item.knife}), then the Wathe bat's attack damage ({@code item.bat}; with the knife's, the two Wathe items
     * this mod gives a body-hit attack-damage attribute, {@code health.MeleeAttackDamage}), and last the start-up
     * check that every melee weapon of the damage sheet carries that attribute ({@code MeleeAttackDamage.register}; it runs
     * when the registries freeze and only reads). Added after the
     * body-health pool it builds on, so it follows that step: the guard is the last {@code UseItemCallback} listener
     * of its phase, behind every lock of a role, and none of them changes place.
     * 部位血量模式下的刀刃机制（{@code item.blade}）：举刀架势对使用键的限制、作为血量功能规则登记的各把刀的普通左键，以及武器
     * 本身（目前为 Wathe 小刀，{@code item.knife}），随后是 Wathe 球棒的攻击伤害（{@code item.bat}；与小刀的一起，是本模组为其
     * 加上部位受击攻击伤害属性的两件 Wathe 物品，{@code health.MeleeAttackDamage}），最后是“伤害表中的每把近战武器都带有该属性”的
     * 启动检查（{@code MeleeAttackDamage.register}；在注册表冻结时运行，只读不写）。它建立在部位血量池之上且晚于后者
     * 加入，因此排在该步骤之后：其限制是所在阶段最后一个 {@code UseItemCallback} 监听器，位于所有职业的锁之后，后者的
     * 位置均不变。
     */
    private static void registerBlades() {
        BladeStance.register();
        BladeStrike.register();
        WatheKnife.register();
        WatheBat.register();
        // The single-move melee weapons of the damage sheet read MeleeAttackDamage.of too (the blades declare
        // themselves in BladeStrike.register). / 伤害表中的单招式近战武器同样读取 MeleeAttackDamage.of（刀刃在
        // BladeStrike.register 中自行声明）。
        MeleeAttackDamage.requireWeapons("a melee weapon of the damage sheet", stack -> stack.isOf(WatheItems.BAT)
                || stack.isOf(SparkDlcItems.tacticalTomahawk()) || stack.isOf(SparkDlcItems.peachwoodSword())
                || stack.isOf(SparkDlcItems.saviorLightsaber()) || stack.isOf(SparkDlcItems.ceremonialSword()));
        MeleeAttackDamage.register();
    }

    /**
     * The protections: what answers an attack before it lands, in both damage modes ({@code attack.api.Protections}):
     * the immunities and the shields of every feature, the repeats and the pierce floors, each under the id its
     * feature owns, listed here and nowhere else. THE ORDER WRITTEN HERE IS BEHAVIOUR: within each of the two lists
     * the rules are asked in registration order, every immunity before any shield, and the first shield that takes an
     * attack is the one that is spent, so the order of the shield registrations is the order in which a victim's
     * protections are used up. On the pool the landing asks the lists in this order; in classic mode each protection
     * keeps its kill hook where it always was (that order is Wathe's), and a converted hook asks its rule here by id
     * ({@code attack.api.ClassicProtection}), so the two orders must stay the same. A feature offers a registrar and
     * this step calls the registrars in the order decided by the owner; a feature never registers its rule from its
     * own start-up step, where the order would follow the start-up order by accident. Added after the body-health pool
     * and the weapons on it; the one event listener it registers (Wathe's {@code ShouldPiercePsychoArmour}, for the
     * psycho armour's "one ask per hit") is appended to an event whose invoker answers true if any listener does, and
     * the attack core's {@code ResetPlayer} listener only forgets a death cause, so no existing listener changes place
     * or meaning. A protection not listed here still answers only the kill.
     * 各项保护：在一次攻击落下之前作答的东西，两种伤害模式共用（{@code attack.api.Protections}）：各功能的免疫与护盾、重复规则
     * 与穿透下限，各以其功能拥有的 id 注册，统一且仅在此处列出。这里的书写顺序就是行为：两张列表各自按注册顺序询问，所有免疫先于
     * 任何护盾，而第一个接下攻击的护盾就是被消耗的那一个，因此护盾的注册顺序即受害者各项保护被用掉的顺序。血量池按此顺序询问；
     * 原模式下每项保护的击杀钩子留在原处（那是 Wathe 的顺序），已转换的钩子按 id 在这里询问其规则
     * （{@code attack.api.ClassicProtection}），因此两种顺序必须保持一致。各功能提供注册入口，由本步骤按所有者定下的顺序调用；功能
     * 绝不在自己的启动步骤里注册规则，否则顺序会意外地跟随启动顺序。本步骤排在部位血量池及其上的武器之后；它注册的唯一一个事件
     * 监听器（Wathe 的 {@code ShouldPiercePsychoArmour}，用于疯魔护甲的“每次受击只问一次”）追加在一个“任一监听回答 true 即为
     * true”的事件上，攻击核心的 {@code ResetPlayer} 监听器只遗忘死因，因此现有监听器的位置与含义均不变。未在此列出的保护仍然只对
     * 击杀作答。
     */
    private static void registerProtections() {
        // The attack core's own listener (it forgets a player's last death cause when Wathe resets the player).
        // 攻击核心自己的监听器（Wathe 重置玩家时遗忘其最近一次死因）。
        Attacks.bootstrap();

        // Immunities, in the order they are asked. / 免疫，按询问顺序。
        // The REAL order of their kill hooks on Wathe's five-argument killPlayer, so an attack meets them in the same
        // order in both damage modes (2026-12-03, mode parity). With MixinExtras 0.5 a higher @WrapMethod priority
        // wraps a lower one, so inside the attack core's own wrap (3000) classic meets: the traits' wrap (2000), the
        // 1000 wraps, the Judge's wrap (500, the innermost), then the body: its HEAD hooks by injector order, then by
        // mixin priority, then by config entry (AttackCoreGameTest, ImmunityParityGameTest read this from the class Mixin
        // produces), then the KillPlayer.BEFORE listeners: Hanna's in a phase of its own ahead of the default phase,
        // then the default phase in registration order (NoellesRoles' one listener first: it registers before any
        // listener of this mod; then the traits' step, then the roles' step). Only a protection with a side effect
        // cares which of two immunities that would both stop an attack comes first (the Return, the dormant Fiend, the
        // pardon, the never-voiding interference, kill link and interrupts): an attack an earlier immunity stops
        // reaches none of them, as for the kill. The cat's spectre, Hiro's fake-dead victims, a feigning Fiend and
        // swallowed players are spectators, which the landing point already turns away before any rule.
        // 与它们挂在 Wathe 五参 killPlayer 上的击杀钩子的<b>真实</b>顺序相同，因此两种伤害模式下一次攻击遇到它们的顺序相同
        // （2026-12-03，模式互通）。在 MixinExtras 0.5 中，@WrapMethod 优先级较高者包住较低者，因此在攻击核心自身的包装（3000）
        // 之内，原模式依次遇到：词条的包装（2000）、各 1000 包装、法官的包装（500，最内层），然后是方法体：其 HEAD 钩子先按注入器
        // order、再按 mixin 优先级、再按配置条目排序（AttackCoreGameTest、ImmunityParityGameTest 从 Mixin 实际生成的类中读出这一点），
        // 然后是 KillPlayer.BEFORE 监听：汉娜的位于默认阶段之前的独立阶段，然后是按注册顺序的默认阶段（NoellesRoles 唯一的监听
        // 最先：它先于本模组的任何监听注册；然后是词条步骤，再是职业步骤）。只有带副作用的保护才在意两项都会挡下攻击的免疫谁先谁后
        // （回归、休眠魔人、宽恕、从不判无效的干扰、击杀链接与各项打断）：被更早的免疫挡下的攻击到不了它们，与击杀相同。猫的幽灵形态、希罗假死的受害者、假死中的魔人与被吞噬者都是旁观者，落点在
        // 询问任何规则之前就已把它们挡在外面。
        // 1. Last Escape's window, victim side (the traits' wrap, priority 2000, the outermost of the old wraps).
        //    脱险窗口，受害方（词条的包装，优先级 2000，旧包装中最外层）。
        Protections.registerImmunity(dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService.WINDOW_PROTECTION,
                dev.caecorthus.sparkdlc.trait.killer.escape.LastEscapeService::answer);
        // 2. The Judge's sentence, attacker-side (the Judge's wrap, priority 500, the innermost wrap).
        //    法官的判决，作用于攻击方（法官的包装，优先级 500，最内层包装）。
        Protections.registerImmunity(dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution.SENTENCE_PROTECTION,
                dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution::answer);
        // 3. Hiro's Return (HEAD order 900, ahead of every default-order HEAD hook; owner ruling 3, "这个也改": any
        //    attack by a player in her window fires it before any shield is spent). It blocks.
        //    希罗的死亡回归（HEAD order 900，先于所有默认 order 的 HEAD 钩子；所有者裁决 3「这个也改」：窗口期内玩家的任何攻击都在
        //    任何护盾被消耗之前触发它）。挡下攻击。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnService.RETURN_PROTECTION,
                dev.caecorthus.sparkdlc.role.killer.hiro.returning.HiroReturnService::answer);
        // 4. The faction veto, the rift door and Wraith isolation among its policies (HEAD 1000, config entry 12).
        //    阵营否决，其策略包括裂隙门与冤魂隔离（HEAD 1000，配置条目 12）。
        Protections.registerImmunity(dev.caecorthus.sparkdlc.faction.target.PlayerAffectGuard.PROTECTION,
                dev.caecorthus.sparkdlc.faction.target.PlayerAffectGuard::answer);
        // 5. The Jester's fake corpse (HEAD 1000, config entry 131). / 小丑的假尸体（HEAD 1000，配置条目 131）。
        Protections.registerImmunity(dev.caecorthus.sparkdlc.role.neutral.jester.JesterMomentService.FAKE_CORPSE_PROTECTION,
                dev.caecorthus.sparkdlc.role.neutral.jester.JesterMomentService::answerFakeCorpse);
        // 6. The Knight duel's interference (HEAD 1000, config entry 246), one that never voids: a third party's attack
        //    on a duelist that 1-5 let through punishes the attacker, also one that 7-15 or a shield then stops (owner
        //    ruling 3). / 骑士决斗干扰（HEAD 1000，配置条目 246），从不判无效：1-5 放行的、第三方对决斗者的攻击会处死攻击者，
        //    随后被 7-15 或护盾挡下的也是如此（所有者裁决 3）。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelInterference.PROTECTION,
                dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelInterference::answer);
        // 7. The Raven Form kill link (HEAD 1000, config entry 453), one that never voids: an attack that 1-6 let
        //    through on a Black Raven a weapon substituted for his crow this tick ends his session first, and one inside
        //    an open blast scope is recorded for the Wathe grenade's crow pass, also one that 8-15 or a shield then
        //    stops (2026-12-03, mode parity: as a kill hook alone it missed a pool hit that only wounds or is absorbed).
        //    化鸦击杀链接（HEAD 1000，配置条目 453），从不判无效：1-6 放行的、落在本刻被武器替身为乌鸦的黑羽鸦身上的攻击先结束其
        //    会话，打开的爆炸作用域中的攻击被记录下来供 Wathe 手雷的乌鸦扫描使用，随后被 8-15 或护盾挡下的也是如此（2026-12-03，
        //    模式互通：仅作为击杀钩子时，它漏掉了只造成伤势或被吸收的血量池受击）。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets.KILL_LINK_PROTECTION,
                dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowTargets::answer);
        // 8. The Rope's interrupt (HEAD 1030), one that never voids: an attack on a strangler that 1-7 let through
        //    interrupts the strangle, also one that 9-15 or a shield then stops (owner 2026-11-30).
        //    绳索打断（HEAD 1030），从不判无效：1-7 放行的、落在勒杀者身上的攻击会打断勒杀，随后被 9-15 或护盾挡下的也是如此
        //    （所有者 2026-11-30）。
        Protections.registerImmunity(dev.caecorthus.sparkdlc.item.rope.RopeStrangleService.INTERRUPT_PROTECTION,
                dev.caecorthus.sparkdlc.item.rope.RopeStrangleService::answer);
        // 9. The Otherworld target void (HEAD 1040). / 里世界索敌作废（HEAD 1040）。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldService.TARGET_VOID_PROTECTION,
                dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldService::answer);
        // 9a. The save of Dio's Final Carnival (HEAD 1045; owner 2026-12-09): an attack that would kill a Dio whose
        //     Carnival is ready (every classic attack; on the pool a hit that would leave it lethal, as for the pardon)
        //     is blocked and starts 30 s of temporary life. After 1-9, which decide who may hurt whom, and before every
        //     shield in both modes: the Carnival is spent first and that hit asks and spends no shield layer. A wound
        //     and a death it refuses (forced, terminal, positional, swallowed) pass on to 10-21 and the shields.
        //     迪奥「最后的狂欢」的保命（HEAD 1045；所有者 2026-12-09）：会杀死狂欢已就绪的迪奥的攻击（原模式的每次攻击；血量池上
        //     为会让其致死的受击，与宽恕相同）被挡下并开启 30 秒临时生命。排在决定“谁能伤害谁”的 1-9 之后、两种模式下所有护盾
        //     之前：狂欢最先被用掉，那一击不询问、不消耗任何护盾层。伤势与它拒绝的死亡（强制、终结、位置性、被吞下）继续交给
        //     10-21 与护盾。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.killer.dio.DioCarnival.SAVE_PROTECTION,
                dev.caecorthus.sparkdlc.role.killer.dio.DioCarnival::answer);
        // 10. The dormant Fiend (HEAD 1090), a barrier: the attack is blocked, the attacker pays a kill's price and the
        //     Fiend reacts. / 休眠魔人（HEAD 1090），一道屏障：攻击被挡下，攻击者付出击杀的代价，魔人作出反应。
        Protections.registerImmunity(dev.caecorthus.sparkdlc.role.neutral.fiend.FiendImmunityService.DORMANT_PROTECTION,
                dev.caecorthus.sparkdlc.role.neutral.fiend.FiendImmunityService::answer);
        // 11. The Charon's pardon (HEAD 1200; owner ruling 3: asked before the shields, as in classic, where it comes
        //     before every KillPlayer.BEFORE listener and the psycho-armour step; the Democracy Shield's HEAD 1100 and the
        //     Rys-T ricochet's HEAD 1050 do come before it in classic, and stay shields here). It holds a lethal attack
        //     (blocked) and replays it when the window runs out, asking only the protections after it
        //     (AttackScope.replayHeld). / 卡戎的宽恕（HEAD 1200；所有者裁决 3：与原模式一样先于护盾询问——原模式中它先于所有
        //     KillPlayer.BEFORE 监听与疯魔护甲步骤；民主盾牌的 HEAD 1100 与 Rys-T 跳弹的 HEAD 1050 在原模式中确实排在它之前，在此
        //     仍是护盾）。它扣住致命攻击（blocked），窗口到期时重放，只询问排在它之后的保护（AttackScope.replayHeld）。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPardonService.PARDON_PROTECTION,
                dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPardonService::answer);
        // 12. Hanna's float interrupt (the first KillPlayer.BEFORE listener: its own phase runs ahead of the default
        //     phase), one that never voids: an attack by another player that 1-11 let through interrupts her float, also
        //     one that 13-15 or a shield then stops (2026-12-03, mode parity: as a kill hook alone it missed a pool hit
        //     that only wounds or is absorbed). As for the pardon, the Democracy Shield's HEAD 1100 and the Rys-T
        //     ricochet's HEAD 1050 come before its listener in classic, and stay shields here.
        //     汉娜的浮游打断（第一个 KillPlayer.BEFORE 监听：其独立阶段先于默认阶段执行），从不判无效：1-11 放行的、其他玩家的攻击
        //     会打断她的浮游，随后被 13-15 或护盾挡下的也是如此（2026-12-03，模式互通：仅作为击杀钩子时，它漏掉了只造成伤势或被
        //     吸收的血量池受击）。与宽恕相同，民主盾牌的 HEAD 1100 与 Rys-T 跳弹的 HEAD 1050 在原模式中排在其监听之前，在此仍是护盾。
        Protections.registerImmunity(dev.caecorthus.sparkdlc.role.civilian.hanna.HannaFloatService.INTERRUPT_PROTECTION,
                dev.caecorthus.sparkdlc.role.civilian.hanna.HannaFloatService::answer);
        // 13. NoellesRoles' Jester stasis (its own KillPlayer.BEFORE listener, the first default-phase BEFORE listener;
        //     this mod does not own that hook, so the rule is the pool's reading of it, Ceremonial Sword and Savior skip
        //     included). / NoellesRoles 的小丑禁锢（其自己的 KillPlayer.BEFORE 监听，第一个默认阶段的 BEFORE 监听；本模组并不
        //     拥有该钩子，因此这条规则是血量池对它的读取，包括对仪礼剑与救世主的跳过）。
        Protections.registerImmunity(dev.caecorthus.sparkdlc.role.neutral.jester.JesterMomentService.STASIS_PROTECTION,
                dev.caecorthus.sparkdlc.role.neutral.jester.JesterMomentService::answerStasis);
        // 14. Stands Firm (KillPlayer.BEFORE, the traits' step). / 立场坚定（KillPlayer.BEFORE，词条步骤）。
        Protections.registerImmunity(dev.caecorthus.sparkdlc.trait.global.StandsFirmService.PROTECTION,
                dev.caecorthus.sparkdlc.trait.global.StandsFirmService::answer);
        // 15. The Pig God's chase freeze (KillPlayer.BEFORE, the roles' step). / 皮革噶的的追杀定身（KillPlayer.BEFORE，职业步骤）。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodFeatureService.CHASE_FREEZE_PROTECTION,
                dev.caecorthus.sparkdlc.role.civilian.piggod.PigGodFeatureService::answer);
        // 16. The Rival Blades' gun evasion (KillPlayer.BEFORE, the roles' step, registered after the Pig God's): a rival's
        //     shot into the dodge i-frames is voided, into an open parry it starts a clash and is blocked.
        //     对立双刃的枪击闪避（KillPlayer.BEFORE，职业步骤，注册在皮革噶的之后）：宿敌的一枪打在闪避无敌帧内则无效，打在打开
        //     的格挡上则开始拼刀并被挡下。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeEvasion.PROTECTION,
                dev.caecorthus.sparkdlc.role.neutral.rivalblades.combat.RivalBladeEvasion::answer);
        // 17. A Cat Killer never kills a Cat Necromancer (KillPlayer.BEFORE, the roles' step, registered after the Rival
        //     Blades'; owner 2026-12-09): every attack a Cat Killer answers for on a Cat Necromancer is voided.
        //     猫娘杀手永远杀不死猫娘召唤师（KillPlayer.BEFORE，职业步骤，注册在对立双刃之后；所有者 2026-12-09）：猫娘杀手负责的、
        //     落在猫娘召唤师身上的每次攻击都判为无效。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerProtection.PROTECTION,
                dev.caecorthus.sparkdlc.role.killer.catkiller.CatKillerProtection::answer);
        // 18. A servant never kills Remilia (KillPlayer.BEFORE, the roles' step, registered after the Cat Killer's;
        //     owner 2026-12-09): every attack a servant answers for on a Remilia is voided.
        //     仆从永远杀不死蕾米莉亚（KillPlayer.BEFORE，职业步骤，注册在猫娘杀手之后；所有者 2026-12-09）：仆从负责的、落在
        //     蕾米莉亚身上的每次攻击都判为无效。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantProtection.PROTECTION,
                dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantProtection::answer);
        // 19. The Devil's Sister cannot hurt Remilia or the Maid Sakuya (KillPlayer.BEFORE, the roles' step, registered
        //     after the servant's; owner 2026-12-09): every such attack she answers for is voided.
        //     恶魔之妹伤害不了蕾米莉亚与女仆长咲夜（KillPlayer.BEFORE，职业步骤，注册在仆从之后；所有者 2026-12-09）：她负责的
        //     这类攻击都判为无效。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruProtection.PROTECTION,
                dev.caecorthus.sparkdlc.role.neutral.furandoru.FurandoruProtection::answer);
        // 20. The Sack Ghost's two untouchable forms (KillPlayer.BEFORE, the roles' step, registered after the Devil's
        //     Sister's; owner 2026-12-09): the realm ghost voids every attack but true damage (the Savior Pistol, the
        //     Savior Lightsaber, the Ceremonial Sword) and a hit that came through its lying body; the shade of the
        //     substitute death voids every attack.
        //     布袋鬼的两种不可触碰形态（KillPlayer.BEFORE，职业步骤，注册在恶魔之妹之后；所有者 2026-12-09）：里世界鬼形态下，
        //     除真实伤害（救世主手枪、救世主光剑、仪式剑）与经由其躺卧本体而来的命中外，一切攻击无效；替死的鬼影下，一切攻击无效。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostProtection.PROTECTION,
                dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostProtection::answer);
        // 21. The Barbarian's wild guard (KillPlayer.BEFORE, the roles' step, registered after the Sack Ghost's;
        //     owner 2026-12-09): an attack a player of another effective faction (owner 2026-12-16) answers for on a
        //     Barbarian who holds 150 coins and is not in the berserk form is stopped, and starts the form.
        //     野人的野性抵挡（KillPlayer.BEFORE，职业步骤，注册在布袋鬼之后；所有者 2026-12-09）：由有效阵营不同的玩家
        //     （所有者 2026-12-16）负责、落在持有 150 金币且不在魔了形态中的野人身上的攻击被挡下，并开始该形态。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianProtection.PROTECTION,
                dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianProtection::answer);
        // 22. The Decree Mage's 禁止杀人 (KillPlayer.BEFORE, the roles' step, registered after the Barbarian's; owner
        //     2026-12-09): every attack whose answering player stands bound in such a domain when it lands is voided,
        //     except forced and trait-terminal ones and harm set up earlier (poison, bleed-out, the Tofana backlash,
        //     fused explosives, burning areas, traps, curses). Keep it the last immunity before the resistance.
        //     律令法师的“禁止杀人”（KillPlayer.BEFORE，职业步骤，注册在野人之后；所有者 2026-12-09）：攻击落下时，为它负责的
        //     玩家若被该领域约束，攻击即判无效；强制与词条终结的攻击，以及此前已种下的伤害（中毒、失血、托法娜反噬、带引信的
        //     爆炸物、燃烧区域、陷阱、诅咒）除外。保持它是抗性之前的最后一项免疫。
        Protections.registerImmunity(
                dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMurderProtection.PROTECTION,
                dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMurderProtection::answer);

        // Shields, in the order they are asked and spent. / 护盾，按询问与消耗的顺序。
        // The Democracy Shield first, as the owner fixed for kills ("Democracy shield → everything else"); then the
        // rest in the order their kill hooks spend them today: the KillPlayer.BEFORE listeners in dispatch order
        // (NoellesRoles' one listener, Iron Man else whiskey, which NoellesRoles registers before any listener of this
        // mod; then the Ninja's parry and the Guardian Angel's shield, in this mod's registration order; checked with
        // runGameTest -PstartupOrderDump), then the layers Wathe's killPlayer asks after BEFORE, at its psycho-armour
        // step in mixin config order: the Stowaway bounty's earned shield (PR #31), the Otherworld shield, the Two-Faced
        // curtain shield, the Bell Ringer's earned layer, then the psycho armour itself. The vest is part of the Democracy Shield's rule: one layer of a classic
        // attack on a victim the pool does not cover, armour only on the pool (owner 2026-11-30). The Close Quarters
        // parry needs no rule: it cancels a melee attack before any damage.
        // 民主盾牌最先，与所有者为击杀定下的顺序一致（“民主盾牌 → 其他一切”）；其余按它们的击杀钩子如今的消耗顺序：
        // KillPlayer.BEFORE 监听按分发顺序（NoellesRoles 唯一的监听：铁人，否则威士忌——NoellesRoles 先于本模组的任何监听注册；
        // 然后是忍者格挡与守护天使护盾，按本模组的注册顺序；已用 runGameTest -PstartupOrderDump 核对），再是 Wathe 的 killPlayer
        // 在 BEFORE 之后、于其疯魔护甲结算点按 mixin 配置顺序询问的各层（偷渡客悬赏的奖励护盾（PR #31）、里世界护盾、双面怜人谢幕护盾、敲钟人获得的护盾层，
        // 最后是疯魔护甲本身）。防弹衣属于民主盾牌的规则：对血量池不覆盖的受害者的原模式攻击是一层护盾，在血量池上只是护甲
        // （所有者 2026-11-30）。狭路相逢格挡无需规则：它在任何伤害之前取消近战攻击。
        dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardProtectionService.registerHitShield();
        dev.caecorthus.sparkdlc.compat.noellesroles.NoellesShieldLayersCompat.registerHitShield();
        dev.caecorthus.sparkdlc.role.killer.ninja.NinjaFeatureService.registerHitShield();
        dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelFeatureService.registerShield();
        dev.caecorthus.sparkdlc.role.neutral.stowaway.StowawayKillRewardService.registerHitShield();
        dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillService.registerHitShield();
        dev.caecorthus.sparkdlc.role.neutral.dualfaced.DualFacedService.registerHitShield();
        dev.caecorthus.sparkdlc.role.killer.bellringer.BellRingerBuffs.registerHitShield();
        dev.caecorthus.sparkdlc.compat.wathe.WathePsychoArmourCompat.registerHitShield();

        // Last of all the shields, the Rys-T ricochet: it spends nothing, and only a hit no shield has taken can strike
        // the head, so a deflection is rolled and shown only for a hit that lands. Keep it the last shield.
        // 所有护盾之后是 Rys-T 跳弹：它不消耗任何东西，而只有没被任何护盾接下的受击才会打到头上，因此只对会落下的受击掷骰并表现
        // 弹开。请保持它是最后一个护盾。
        Protections.registerShield(
                dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.BearRicochetService.RICOCHET_PROTECTION,
                dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.BearRicochetService::answerHit);

        // Repeats: the Second Strike trait lands a hit a shield took whole once more (owner 2026-11-30).
        // 重复：二次打击词条让被护盾整个接下的受击再落一次（所有者 2026-11-30）。
        Protections.registerRepeat(dev.caecorthus.sparkdlc.trait.killer.KillerTraitService.SECOND_STRIKE_REPEAT,
                dev.caecorthus.sparkdlc.trait.killer.KillerTraitService::repeatsShieldedHit);
        // Heavy Artillery (police trait): a Wathe gun shot within 5 blocks that a shield took whole lands once more,
        // the kill-time second kill call on the pool (owner 2026-11-30); only the shot being landed is asked.
        // 重炮手（警职词条）：5 格内被护盾整个接下的 Wathe 枪击再落一次，即击杀时第二次击杀调用在血量池上的形式（所有者
        // 2026-11-30）；只就正在落下的那一枪询问。
        Protections.registerRepeat(
                dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService.HEAVY_ARTILLERY_REPEAT,
                dev.caecorthus.sparkdlc.trait.civilian.police.VigilanteVeteranTraitService::repeatsShieldedHit);

        // Pierce floors: the Dream's brewed strength makes each of his attacks pierce at least one layer, in both damage
        // modes (owner ruling 4, 2026-12-03). The largest floor wins, so their order does not matter. A weapon's own
        // pierce is declared on its attack (the AXMC's round, the Savior's weapons, the Bandit's long barrel).
        // 穿透下限：巨幕的药水力量使他的每次攻击至少击穿一层，两种伤害模式相同（所有者裁决 4，2026-12-03）。取最大的下限，
        // 因此顺序无关紧要。武器自身的穿透声明在其攻击上（AXMC 的子弹、救世主的武器、强盗的长枪管）。
        dev.caecorthus.sparkdlc.role.killer.dream.DreamRole.registerHitPierce();

        // Last of the immunities, 18., vanilla Resistance, POOL-ONLY BY DESIGN (owner revision 2026-12-01; the R-03 serum
        // gives Resistance II): it scales the damage of a hit, and a classic attack is a whole kill with no damage to
        // scale, so it has no classic hook and answers pass for a classic attack (the parity test lists it exempt for
        // this reason). On the pool every hit on a player with Resistance, from any source, gets vanilla's factor
        // max(0, 1 − 0.2 × (amplifier + 1)) on every part and goes on, except a source vanilla's Resistance lets
        // through (BYPASSES_RESISTANCE: the void, /kill); at V and above the factor is 0 and the hit is voided. It
        // spends nothing, so its place after every veto only means a hit already voided is never scaled. The factor is
        // collected with the others and applied, before armour, only when the hit lands (BodyDamageService); every
        // later rule, shields included, is asked about the unscaled BodyHit. A condition's damage (bleed ticks,
        // strain) asks no rule and is not reduced.
        // 免疫的最后一项（第 18 项），原版抗性提升，<b>按设计只作用于血量池</b>（所有者修订 2026-12-01；R-03 试验剂给予抗性提升 II）：
        // 它缩放受击的伤害，而原模式的攻击是一次完整的击杀，没有可缩放的伤害，因此它没有原模式钩子，对原模式攻击答复放行（对照测试
        // 据此把它列为豁免）。在血量池上，带有抗性提升（任何来源）的玩家所受的每一击在每个部位上得到原版系数
        // max(0, 1 − 0.2 × (等级 + 1)) 后继续，原版抗性放过的来源（BYPASSES_RESISTANCE：虚空、/kill）除外；V 级及以上系数为 0，受击
        // 判为无效。它不消耗任何东西，因此排在所有否决之后只意味着已被判无效的受击从不被缩放。该系数与其他系数一起收集，只在受击
        // 落下时于护甲之前生效（BodyDamageService）；之后的每条规则（包括护盾）被询问时看到的都是未缩放的 BodyHit。伤病伤害（出血
        // 跳伤、劳损）不询问任何规则，不减免。
        Protections.registerImmunity(MedicalEffects.RESISTANCE_PROTECTION, MedicalEffects::answerResistanceHit);

        // The gate of the pool beyond health mode (Attacks.landsOnPool, 2026-12-03): the Saint's shot stays off the pool
        // and keeps its outright kill call, which never kills and roots its victim.
        // 血量池在血量模式之外的关口（Attacks.landsOnPool，2026-12-03）：圣徒的一枪不进入血量池、保留其直接击杀调用，该调用从不
        // 致死并禁锢受害者。
        Attacks.registerPoolExclusion(
                dev.caecorthus.sparkdlc.role.civilian.saint.SaintGunShotService.NON_LETHAL_SHOT_POOL_EXCLUSION,
                dev.caecorthus.sparkdlc.role.civilian.saint.SaintGunShotService::isNonLethalShot);

        // Dio's Final Carnival (owner 2026-12-09), the temporary life: the pool does not take the hits of a Dio living
        // on it, so every attack on him is its weapon's own kill call in both modes, which his 2500 wrap runs past
        // every shield (AttackScope.runPastShields): one hit that lands kills, the immunities still answer. The save
        // itself is immunity 9a above.
        // 迪奥的最后的狂欢（所有者 2026-12-09）的临时生命：血量池不接靠它活着的迪奥的受击，因此两种模式下对他的每次攻击都是武器
        // 自己的击杀调用，由他的 2500 包装越过所有护盾执行（AttackScope.runPastShields）：落下的一击即致死，免疫照常作答。
        // 保命本身是上面的免疫 9a。
        Attacks.registerPoolExclusion(
                dev.caecorthus.sparkdlc.role.killer.dio.DioCarnival.POOL_EXCLUSION,
                dev.caecorthus.sparkdlc.role.killer.dio.DioCarnival::keepsOffPool);
    }

    private static boolean mayUseTextChat(ServerPlayerEntity sender) {
        // 禁止发言 (Decree Mage): a player bound by it sends no chat and no /me or /say, and is told so.
        // “禁止发言”（律令法师）：被其约束的玩家无法发送聊天以及 /me、/say，并收到提示。
        if (dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeHands.refusesText(sender)) {
            return false;
        }
        // The opening of a self-select round (owner 2026-12-14): no participant writes in public while it is on, so
        // that the killers' silence gives nobody away; the sender is told so. /msg and /teammsg are refused where
        // 禁止发言 refuses them (MessageCommandDecreeSpeechMixin, TeamMsgCommandDecreeSpeechMixin).
        // 自选局的开局阶段（所有者 2026-12-14）：进行期间任何参与者都不能公开发言，这样杀手的沉默不会暴露任何人；发送者会收到提示。
        // /msg 与 /teammsg 在“禁止发言”拒绝它们的同一处被拒绝（MessageCommandDecreeSpeechMixin、TeamMsgCommandDecreeSpeechMixin）。
        if (dev.caecorthus.sparkdlc.gamemode.selfselect.SelfSelectComms.refusesPublicText(sender)) {
            return false;
        }
        if (!WraithStateService.isActive(sender)) {
            return true;
        }
        var role = GameWorldComponent.KEY.get(sender.getWorld()).getRole(sender);
        return WraithParticipationRules.mayUseTextChat(
                true,
                GuardianAngelRules.isGuardianAngel(role),
                sender.isCreative()
        );
    }
}
