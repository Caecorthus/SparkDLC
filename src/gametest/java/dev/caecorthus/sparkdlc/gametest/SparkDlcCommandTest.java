package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import dev.caecorthus.sparkdlc.command.WatheCommandTree;
import dev.caecorthus.sparkdlc.component.WitchWorldComponent;
import dev.caecorthus.sparkdlc.component.WraithRoundComponent;
import dev.caecorthus.sparkdlc.legacy.LegacyCommandAliases;
import dev.caecorthus.sparkdlc.legacy.LegacyCommandIds;
import dev.caecorthus.sparkdlc.legacy.LegacyIds;
import dev.caecorthus.sparkdlc.legacy.LegacyPermissions;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithRoundSettingsSnapshot;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithRules;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithSettings;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithConversion;
import dev.caecorthus.sparkdlc.round.mapreset.slime.SlimeMaps;
import dev.caecorthus.sparkdlc.skill.api.WitchSkillRegistry;
import dev.caecorthus.sparkdlc.tablet.TabletWorldComponent;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.config.datapack.MapEnhancementsConfiguration;
import dev.doctor4t.wathe.config.datapack.MapRegistry;
import dev.doctor4t.wathe.config.datapack.MapRegistryEntry;
import io.netty.buffer.Unpooled;
import me.lucko.fabric.api.permissions.v0.PermissionCheckEvent;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.command.CommandSource;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.CommandTreeS2CPacket;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.featuretoggle.FeatureSet;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.server.DataPackContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.CommandOutput;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.function.CommandFunction;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec2f;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.IntPredicate;

/**
 * Commands against the real server dispatcher: the full list of what the mod registers (pinned, so a change is
 * deliberate), the one {@code /sparkdlc} root with {@code /replay} as the same command under both of its names, the
 * one {@code /wathe} root Wathe's commands also hang under, and the compatibility layer: every spelling that was
 * ever published — the colon roots {@code sparkdlc:xxx} and {@code wathe:xxx}, the roots of the five former mods,
 * the old path of a subcommand that moved inside the tree — is the same command as the canonical one, in the tree a
 * client is sent and in a data-pack function too; an id typed in a former namespace resolves; and a permission
 * provider that still grants or denies a former node is honoured.
 * 针对真实服务器分发器的命令测试：本模组注册的完整命令列表（固定下来，任何改动都必须是有意的）、唯一的 {@code /sparkdlc} 根节点、
 * 在两个名字下是同一条命令的 {@code /replay}、Wathe 命令同时挂载的唯一 {@code /wathe} 根节点，以及兼容层：发布过的每一种写法——
 * 冒号根节点 {@code sparkdlc:xxx} 与 {@code wathe:xxx}、五个旧模组的根节点、在命令树里换了位置的子命令的旧路径——都与规范写法是
 * 同一条命令，在发给客户端的命令树里和数据包函数里同样如此；以旧命名空间输入的 id 能够解析；仍在授予或拒绝旧节点的权限提供者
 * 继续生效。
 */
public final class SparkDlcCommandTest implements FabricGameTest {
    /**
     * Every executable path of the mod's own commands, in registration order: the subcommands of the one
     * {@code /sparkdlc} root (the order the five mods registered their own roots in before the fusion, with
     * {@code mapControl} and {@code slimeMap} after the anti-fast-round command, then {@code healthMode},
     * {@code mapVoteNames}, the map editor, the team fight mode's {@code teamFight} and {@code loadOut}, the
     * demolition mode's {@code demolition}, {@code ward}, {@code vitality}, the Rain-Prayer Village mode's
     * {@code rainVillage} and {@code merchant}), and the {@code /replay} root, which shares its node with
     * {@code /sparkdlc replay}. The old path of a subcommand that moved is no current command and is not listed
     * here: see {@link #MOVED_PATHS}.
     * 本模组自有命令的全部可执行路径，按注册顺序排列：唯一 {@code /sparkdlc} 根节点的子命令（即融合前五个模组注册各自根节点的顺序，
     * 防速通命令之后是 {@code mapControl} 与 {@code slimeMap}，然后是 {@code healthMode}、{@code mapVoteNames}、地图编辑器、
     * 团队战模式的 {@code teamFight} 与 {@code loadOut}、爆破模式的 {@code demolition}，再是 {@code ward} 与 {@code vitality}，
     * 以及祈雨村模式的 {@code rainVillage} 与 {@code merchant}），以及与 {@code /sparkdlc replay} 共用节点的 {@code /replay}
     * 根节点。已移动子命令的旧路径不是当前命令，不在此列：见 {@link #MOVED_PATHS}。
     */
    private static final List<String> CURRENT_COMMANDS = List.of(
            "sparkdlc replay",
            "sparkdlc replay chat",
            "sparkdlc clearCooldown",
            "sparkdlc clearCooldown <targets>",
            "sparkdlc addTask <task>",
            "sparkdlc addTask <task> <targets>",
            "sparkdlc deleteTask <task>",
            "sparkdlc deleteTask <task> <targets>",
            "sparkdlc completeTask <task>",
            "sparkdlc completeTask <task> <targets>",
            "sparkdlc setSanity <value>",
            "sparkdlc setSanity <value> <targets>",
            "sparkdlc antifastround",
            "sparkdlc antifastround <enabled>",
            "sparkdlc antifastround <enabled> <seconds>",
            "sparkdlc mapControl",
            "sparkdlc mapControl <map> on",
            "sparkdlc mapControl <map> off",
            "sparkdlc slimeMap",
            "sparkdlc slimeMap status",
            "sparkdlc slimeMap status <map>",
            "sparkdlc slimeMap save",
            "sparkdlc slimeMap save <map>",
            "sparkdlc slimeMap retry",
            "sparkdlc slimeMap retry <map>",
            "sparkdlc slimeMap scan",
            "sparkdlc slimeMap legacy",
            "sparkdlc slimeMap legacy on",
            "sparkdlc slimeMap legacy off",
            "sparkdlc emergencyMeetingChances <num>",
            "sparkdlc voteTime <sec>",
            "sparkdlc detectiveCaseLimit",
            "sparkdlc detectiveCaseLimit <num>",
            "sparkdlc tabletChatInterval",
            "sparkdlc tabletChatInterval <sec>",
            "sparkdlc setPlayerAlive <player>",
            "sparkdlc setPlayerDead <player>",
            "sparkdlc listTraits",
            "sparkdlc enableTrait <trait>",
            "sparkdlc disableTrait <trait>",
            "sparkdlc addTrait <trait> <players>",
            "sparkdlc removeTrait <trait> <players>",
            "sparkdlc clearTraits <players>",
            "sparkdlc listPlayerTraits <players>",
            "sparkdlc traitSlotRollChance",
            "sparkdlc traitSlotRollChance <percent>",
            "sparkdlc setMana <amount>",
            "sparkdlc setMana <amount> <targets>",
            "sparkdlc forceAbility <ability> <players>",
            "sparkdlc forcePromotion <promotionRole> <players>",
            "sparkdlc forceAccompliceRole <role> <players>",
            "sparkdlc ghostChance <chance>",
            "sparkdlc ghostMinRequirement <players>",
            "sparkdlc thirdFactionMinRequirement <players>",
            "sparkdlc witchFactor",
            "sparkdlc witchFactor Rule Divide",
            "sparkdlc witchFactor Rule MaxCarrier",
            "sparkdlc witchFactor DivideMode <num>",
            "sparkdlc witchFactor MaxCarrierMode unlimited",
            "sparkdlc witchFactor MaxCarrierMode <num>",
            "sparkdlc healthMode",
            "sparkdlc healthMode on",
            "sparkdlc healthMode off",
            "sparkdlc healthMode set <targets> <part> <value>",
            "sparkdlc healthMode reset <targets>",
            "sparkdlc mapVoteNames",
            "sparkdlc mapVoteNames on",
            "sparkdlc mapVoteNames off",
            "sparkdlc mapVoteNames log",
            "sparkdlc mapVoteNames log <count>",
            "sparkdlc map edit",
            "sparkdlc map edit on",
            "sparkdlc map edit off",
            "sparkdlc teamFight",
            "sparkdlc teamFight healthSet <body_part> <HP>",
            "sparkdlc teamFight spawnPoint",
            "sparkdlc teamFight spawnPoint <x>",
            "sparkdlc teamFight spawnPoint <x> <y>",
            "sparkdlc teamFight spawnPoint <x> <y> <z>",
            "sparkdlc teamFight spawnPoint list",
            "sparkdlc teamFight spawnPoint remove <team>",
            "sparkdlc teamFight spawnPoint clear",
            "sparkdlc teamFight teams <num>",
            "sparkdlc teamFight armorSet",
            "sparkdlc teamFight zoneCenter",
            "sparkdlc teamFight zoneCenter <x> <z>",
            "sparkdlc teamFight zoneCenter clear",
            "sparkdlc loadOut",
            "sparkdlc demolition",
            "sparkdlc demolition spawnPoint",
            "sparkdlc demolition spawnPoint <x>",
            "sparkdlc demolition spawnPoint <x> <y>",
            "sparkdlc demolition spawnPoint <x> <y> <z>",
            "sparkdlc demolition spawnPoint list",
            "sparkdlc demolition spawnPoint remove <team>",
            "sparkdlc demolition spawnPoint clear",
            "sparkdlc demolition attackers <team>",
            "sparkdlc ward get <targets>",
            "sparkdlc ward set <targets> <points>",
            "sparkdlc ward add <targets> <points>",
            "sparkdlc ward clear <targets>",
            "sparkdlc vitality get <targets>",
            "sparkdlc vitality set <targets> <hp> <shield>",
            "sparkdlc vitality clear <targets>",
            "sparkdlc rainVillage",
            "sparkdlc rainVillage souls <count>",
            "sparkdlc rainVillage souls auto",
            "sparkdlc rainVillage spawnPoint operators",
            "sparkdlc rainVillage spawnPoint operators <x> <y> <z>",
            "sparkdlc rainVillage spawnPoint operators list",
            "sparkdlc rainVillage spawnPoint operators remove <number>",
            "sparkdlc rainVillage spawnPoint operators clear",
            "sparkdlc rainVillage spawnPoint souls",
            "sparkdlc rainVillage spawnPoint souls <x> <y> <z>",
            "sparkdlc rainVillage spawnPoint souls list",
            "sparkdlc rainVillage spawnPoint souls remove <number>",
            "sparkdlc rainVillage spawnPoint souls clear",
            "sparkdlc rainVillage altar",
            "sparkdlc rainVillage altar <x> <y> <z>",
            "sparkdlc rainVillage altar clear",
            "sparkdlc rainVillage relic medicine_bowl",
            "sparkdlc rainVillage relic medicine_bowl <x> <y> <z>",
            "sparkdlc rainVillage relic medicine_bowl clear",
            "sparkdlc rainVillage relic shuttle",
            "sparkdlc rainVillage relic shuttle <x> <y> <z>",
            "sparkdlc rainVillage relic shuttle clear",
            "sparkdlc rainVillage relic paper_bride",
            "sparkdlc rainVillage relic paper_bride <x> <y> <z>",
            "sparkdlc rainVillage relic paper_bride clear",
            "sparkdlc rainVillage relic talisman",
            "sparkdlc rainVillage relic talisman <x> <y> <z>",
            "sparkdlc rainVillage relic talisman clear",
            "sparkdlc rainVillage relic ledger",
            "sparkdlc rainVillage relic ledger <x> <y> <z>",
            "sparkdlc rainVillage relic ledger clear",
            "sparkdlc rainVillage relic blood_letter",
            "sparkdlc rainVillage relic blood_letter <x> <y> <z>",
            "sparkdlc rainVillage relic blood_letter clear",
            "sparkdlc rainVillage relic handkerchief",
            "sparkdlc rainVillage relic handkerchief <x> <y> <z>",
            "sparkdlc rainVillage relic handkerchief clear",
            "sparkdlc rainVillage escape",
            "sparkdlc merchant bind <entity>",
            "sparkdlc merchant unbind <entity>",
            "sparkdlc merchant edit <entity>",
            "replay",
            "replay chat");

    /** The two dividend branches the mod adds under Wathe's role-dividend node. / 本模组挂在 Wathe 职业除数节点下的两个除数分支。 */
    private static final List<String> WATHE_DIVIDEND_BRANCHES = List.of(
            "wathe gameSettings set roleDividend third_faction <dividend>",
            "wathe gameSettings set roleDividend ghost <dividend>");

    /**
     * The namespaced roots Wathe 1.5.6 registers, each expected both as the root Wathe registered
     * ({@code wathe:<name>}) and as a child of the one {@code /wathe} root, in registration order (bytecode order of
     * the registration lambda of {@code Wathe#onInitialize}). {@code UpdateDoorsCommand} ships in the jar but is
     * never registered, so no {@code updateDoors} node exists.
     * Wathe 1.5.6 注册的带命名空间根节点，每个都应既作为 Wathe 注册的根节点（{@code wathe:<name>}）存在，又作为唯一
     * {@code /wathe} 根节点的子节点存在，按注册顺序排列（{@code Wathe#onInitialize} 注册 lambda 的字节码顺序）。
     * {@code UpdateDoorsCommand} 虽在 jar 中但从未被注册，因此不存在 {@code updateDoors} 节点。
     */
    private static final List<String> WATHE_SUBCOMMANDS = List.of(
            "mapVariables", "gameSettings", "config", "giveRoomKey", "start", "stop", "setVisual", "forceRole",
            "setTimer", "setMoney", "mapvote");

    /**
     * The per-map write branches of {@code wathe mapVariables set} that are retired — the Slime world layout made
     * them meaningless — with arguments that parse. They must keep parsing and must change nothing.
     * {@code wathe mapVariables set} 下已退役的每图写入分支——Slime 世界布局使它们失去了意义——及可解析的参数。
     * 它们必须仍能解析，并且不得修改任何内容。
     */
    private static final Map<String, String> RETIRED_MAP_VARIABLE_WRITES = retiredWrites();

    /** One input per representative Wathe command, in the canonical spelling. / 每条代表性 Wathe 命令各一条规范写法的输入。 */
    private static final List<String> WATHE_SAMPLE_INPUTS = List.of(
            "wathe gameSettings help", "wathe gameSettings set roleDividend third_faction 5",
            "wathe gameSettings set roleDividend ghost 3", "wathe mapVariables help",
            "wathe mapVariables set playArea 0 0 0 1 1 1", "wathe mapvote", "wathe stop", "wathe config reload");

    /**
     * Old root literal to the current command it must be, in the order the aliases are added: the 30 colon roots
     * the fused mod published in 2.0.1 with, among them, the two colon roots the team fight branch's builds had
     * ({@code sparkdlc:loadOut}, {@code sparkdlc:teamFight}), the 28 roots of the five former mods (all of them the
     * {@code command} rows of {@code tools/unify/legacy-ids.tsv}), then the three misspelt roots the role-kit commands
     * always had (the {@code command_alias} rows). A current command has up to three old names.
     * 旧根字面量到它必须对应的当前命令，按别名添加顺序排列：融合后的模组在 2.0.1 发布的 30 个冒号根节点，其间夹着团队战分支的构建
     * 用过的两个冒号根节点（{@code sparkdlc:loadOut}、{@code sparkdlc:teamFight}），五个旧模组的 28 个根节点（它们都是
     * {@code tools/unify/legacy-ids.tsv} 的 {@code command} 行），然后是职业套件命令一直保留的三个拼写别名
     * （{@code command_alias} 行）。一条当前命令最多有三个旧名字。
     */
    private static final Map<String, String> OLD_NAMES = oldNames(
            "sparkdlc:addTask", "sparkdlc:addTrait", "sparkdlc:antifastround", "sparkdlc:clearCooldown",
            "sparkdlc:clearTraits", "sparkdlc:completeTask", "sparkdlc:deleteTask", "sparkdlc:detectiveCaseLimit",
            "sparkdlc:disableTrait", "sparkdlc:emergencyMeetingChances", "sparkdlc:enableTrait",
            "sparkdlc:forceAbility", "sparkdlc:forceAccompliceRole", "sparkdlc:forcePromotion",
            "sparkdlc:ghostChance", "sparkdlc:ghostMinRequirement", "sparkdlc:healthMode",
            "sparkdlc:listPlayerTraits", "sparkdlc:listTraits", "sparkdlc:loadOut", "sparkdlc:mapControl",
            "sparkdlc:removeTrait", "sparkdlc:setMana", "sparkdlc:setPlayerAlive", "sparkdlc:setPlayerDead",
            "sparkdlc:setSanity", "sparkdlc:tabletChatInterval", "sparkdlc:teamFight",
            "sparkdlc:thirdFactionMinRequirement", "sparkdlc:traitSlotRollChance",
            "sparkdlc:voteTime", "sparkdlc:witchFactor",
            "sparkfactionapi:addTask", "sparkfactionapi:antifastround", "sparkfactionapi:clearCooldown",
            "sparkfactionapi:completeTask", "sparkfactionapi:deleteTask", "sparkfactionapi:setSanity",
            "sparkstrength:detectiveCaseLimit", "sparkstrength:emergencyMeetingChances",
            "sparkstrength:setPlayerAlive", "sparkstrength:setPlayerDead", "sparkstrength:tabletChatInterval",
            "sparkstrength:voteTime",
            "sparktraits:addTrait", "sparktraits:clearTraits", "sparktraits:disableTrait", "sparktraits:enableTrait",
            "sparktraits:listPlayerTraits", "sparktraits:listTraits", "sparktraits:removeTrait",
            "sparktraits:traitSlotRollChance",
            "sparkwitch:forceAbility", "sparkwitch:forceAccompliceRole", "sparkwitch:forcePromotion",
            "sparkwitch:ghostChance", "sparkwitch:ghostMinRequirement", "sparkwitch:setMana",
            "sparkwitch:thirdFactionMinRequirement", "sparkwitch:witchFactor",
            "sparkStrength:detectiveCaseLimit", "sparkStrength:tabletChatInterval", "sparkstength:voteTime");

    /**
     * Old path of a subcommand that moved inside the tree to the current path it must be (the {@code command_path}
     * rows of {@code tools/unify/legacy-ids.tsv}), in table order: {@code sparkdlc teamFight attackers}, which
     * builds of the team fight branch had from 2026-12-11, moved on 2026-12-13 when the demolition mode got its own
     * command. The old path keeps working as the same command (also through the old root of its parent,
     * {@code sparkdlc:teamFight attackers}), but it is no current command: {@link #CURRENT_COMMANDS} does not list
     * it and tab completion does not offer it. The spawn points of the Rain-Prayer Village mode took the world before
     * the side until 2026-12-15.
     * 在命令树里换了位置的子命令的旧路径到它必须对应的当前路径（{@code tools/unify/legacy-ids.tsv} 的 {@code command_path} 行），
     * 保持表内顺序：团队战分支的构建自 2026-12-11 起提供的 {@code sparkdlc teamFight attackers}，在 2026-12-13 爆破模式有了自己的
     * 命令时移动。旧路径作为同一条命令继续可用（经由其父节点的旧根节点 {@code sparkdlc:teamFight attackers} 也一样），但它不是
     * 当前命令：{@link #CURRENT_COMMANDS} 不列出它，Tab 补全也不提示它。祈雨村模式的出生点在 2026-12-15 之前要在阵营前写明世界。
     */
    private static final Map<String, String> MOVED_PATHS = movedPaths();

    /**
     * Subcommands added after 2.0.1: they were never a colon root, so no old root of them may appear. (One
     * subcommand of {@code demolition} has an old path, which is no root: {@link #MOVED_PATHS}.)
     * 2.0.1 之后新增的子命令：它们从来不是冒号根节点，因此不得出现它们的旧根节点。（{@code demolition} 有一条子命令带有旧路径，
     * 但那不是根节点：见 {@link #MOVED_PATHS}。）
     */
    private static final List<String> COMMANDS_WITHOUT_AN_OLD_NAME = List.of("replay", "slimeMap", "mapVoteNames",
            "map", "demolition");

    /**
     * One input per shape of every current {@code /sparkdlc} command. Selectors only have to parse; nothing here is
     * executed.
     * 每条当前 {@code /sparkdlc} 命令的每种形态各一条输入。选择器只需能解析；这里不执行任何命令。
     */
    private static final List<String> SAMPLE_INPUTS = List.of(
            "sparkdlc clearCooldown", "sparkdlc clearCooldown @a",
            "sparkdlc addTask Sleep", "sparkdlc addTask All @a",
            "sparkdlc deleteTask Eat", "sparkdlc deleteTask Drink @a",
            "sparkdlc completeTask outside", "sparkdlc completeTask Breathe_Air @a",
            "sparkdlc setSanity 50", "sparkdlc setSanity -12.5 @a",
            "sparkdlc antifastround", "sparkdlc antifastround true", "sparkdlc antifastround false 30",
            "sparkdlc mapControl", "sparkdlc mapControl wathe:some_map on", "sparkdlc mapControl some_map off",
            "sparkdlc emergencyMeetingChances 1",
            "sparkdlc voteTime 60",
            "sparkdlc detectiveCaseLimit", "sparkdlc detectiveCaseLimit 2",
            "sparkdlc tabletChatInterval", "sparkdlc tabletChatInterval 1.5",
            "sparkdlc setPlayerAlive @p", "sparkdlc setPlayerDead @p",
            "sparkdlc listTraits",
            "sparkdlc enableTrait anxiety", "sparkdlc disableTrait sparkdlc:anxiety",
            "sparkdlc addTrait anxiety @a", "sparkdlc removeTrait sparktraits:anxiety @a",
            "sparkdlc clearTraits @a", "sparkdlc listPlayerTraits @a",
            "sparkdlc traitSlotRollChance", "sparkdlc traitSlotRollChance 50",
            "sparkdlc setMana 5", "sparkdlc setMana 5 @a",
            "sparkdlc forceAbility bell_echo @a",
            "sparkdlc forcePromotion curser @a",
            "sparkdlc forceAccompliceRole accomplice @a",
            "sparkdlc ghostChance 50", "sparkdlc ghostMinRequirement 4",
            "sparkdlc thirdFactionMinRequirement 4",
            "sparkdlc witchFactor", "sparkdlc witchFactor Rule Divide", "sparkdlc witchFactor Rule MaxCarrier",
            "sparkdlc witchFactor DivideMode 3", "sparkdlc witchFactor MaxCarrierMode unlimited",
            "sparkdlc witchFactor MaxCarrierMode 2",
            "sparkdlc healthMode", "sparkdlc healthMode on", "sparkdlc healthMode off",
            "sparkdlc healthMode reset @a",
            "sparkdlc mapVoteNames", "sparkdlc mapVoteNames on", "sparkdlc mapVoteNames off",
            "sparkdlc mapVoteNames log", "sparkdlc mapVoteNames log 5",
            "sparkdlc map edit",
            "sparkdlc teamFight", "sparkdlc teamFight healthSet chest 150", "sparkdlc teamFight spawnPoint",
            "sparkdlc teamFight spawnPoint 1.5", "sparkdlc teamFight spawnPoint 1.5 64",
            "sparkdlc teamFight spawnPoint 1.5 64 2.5",
            "sparkdlc teamFight spawnPoint list", "sparkdlc teamFight spawnPoint remove 1",
            "sparkdlc teamFight spawnPoint clear", "sparkdlc teamFight teams 2", "sparkdlc teamFight armorSet",
            "sparkdlc teamFight zoneCenter", "sparkdlc teamFight zoneCenter 1.5 2.5",
            "sparkdlc teamFight zoneCenter clear",
            "sparkdlc loadOut",
            "sparkdlc demolition", "sparkdlc demolition spawnPoint", "sparkdlc demolition spawnPoint 1.5",
            "sparkdlc demolition spawnPoint 1.5 64", "sparkdlc demolition spawnPoint 1.5 64 2.5",
            "sparkdlc demolition spawnPoint list", "sparkdlc demolition spawnPoint remove 1",
            "sparkdlc demolition spawnPoint clear", "sparkdlc demolition attackers 1",
            "sparkdlc ward get @a", "sparkdlc ward set @a 100", "sparkdlc ward add @a -5",
            "sparkdlc ward clear @a",
            "sparkdlc vitality get @a", "sparkdlc vitality set @a 300 200", "sparkdlc vitality clear @a",
            "sparkdlc rainVillage", "sparkdlc rainVillage souls 2", "sparkdlc rainVillage souls auto",
            "sparkdlc rainVillage spawnPoint operators", "sparkdlc rainVillage spawnPoint operators 1.5 64 2.5",
            "sparkdlc rainVillage spawnPoint souls", "sparkdlc rainVillage spawnPoint souls remove 1",
            "sparkdlc rainVillage altar 1.5 64 2.5", "sparkdlc rainVillage relic ledger clear",
            "sparkdlc merchant bind @s", "sparkdlc merchant unbind @s", "sparkdlc merchant edit @s");

    /**
     * Current permission node to the subcommands it guards. The nodes and their former names come from the legacy
     * table; which subcommand asks which node is pinned here.
     * 当前权限节点到它所守护子命令的映射。节点及其旧名字来自对照表；哪条子命令询问哪个节点固定在这里。
     */
    private static final Map<String, List<String>> NODE_COMMANDS = Map.of(
            "sparkdlc.command.admin", List.of("clearCooldown", "addTask", "deleteTask",
                    "completeTask", "setSanity", "antifastround",
                    "mapControl", "slimeMap", "healthMode", "mapVoteNames", "teamFight", "demolition", "ward",
                    "vitality", "rainVillage", "merchant"),
            "sparkdlc.command.setmana", List.of("setMana"),
            "sparkdlc.command.forceability", List.of("forceAbility"),
            "sparkdlc.command.forcepromotion", List.of("forcePromotion"),
            "sparkdlc.command.forceaccomplicerole", List.of("forceAccompliceRole"),
            "sparkdlc.command.ghostchance", List.of("ghostChance"),
            "sparkdlc.command.ghostminrequirement", List.of("ghostMinRequirement"),
            "sparkdlc.command.thirdfactionminrequirement", List.of("thirdFactionMinRequirement"),
            "sparkdlc.command.witch_factor", List.of("witchFactor"));
    /** The one renamed node that guards an item instead of a command. / 唯一保护物品而非命令的改名节点。 */
    private static final String ITEM_NODE = "sparkdlc.item.riftgateremover";
    /** Commands that never had a permission node: only the op level decides. / 从来没有权限节点的命令：只由 OP 等级决定。 */
    private static final List<String> COMMANDS_WITHOUT_A_NODE = List.of(
            "emergencyMeetingChances", "voteTime", "detectiveCaseLimit",
            "tabletChatInterval", "setPlayerAlive", "setPlayerDead",
            "enableTrait", "disableTrait", "addTrait", "removeTrait",
            "clearTraits", "listPlayerTraits");

    /**
     * Stand-in for a permission provider such as LuckPerms: answers only for the probe source of this class, from
     * {@link #PROVIDER_ANSWERS}, falling back to {@link #providerDefault}.
     * 代替 LuckPerms 之类的权限提供者：只对本类的探测命令源作答，答案取自 {@link #PROVIDER_ANSWERS}，否则为
     * {@link #providerDefault}。
     */
    private static final String PROBE_NAME = "SparkDlcCommandTest permission probe";
    private static final Map<String, TriState> PROVIDER_ANSWERS = new HashMap<>();
    private static TriState providerDefault = TriState.DEFAULT;
    private static boolean providerRegistered;

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCommandListIsPinned(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        List<String> own = new ArrayList<>();
        // The old path of a moved subcommand is in the tree under the /sparkdlc root too; it is kept apart, because
        // it is no current command. / 已移动子命令的旧路径同样位于 /sparkdlc 根节点之下；它不是当前命令，因此单独存放。
        List<String> ownMoved = new ArrayList<>();
        List<String> all = List.of(dispatcher.getAllUsage(dispatcher.getRoot(), server.getCommandSource(), false));
        for (String command : all) {
            String root = rootOf(command);
            if (root.equals("replay") || root.equals("sparkdlc")) {
                (isMovedPath(command) ? ownMoved : own).add(command);
            }
        }
        if (!own.equals(CURRENT_COMMANDS)) {
            Set<String> missing = new TreeSet<>(CURRENT_COMMANDS);
            own.forEach(missing::remove);
            Set<String> unexpected = new TreeSet<>(own);
            CURRENT_COMMANDS.forEach(unexpected::remove);
            throw new GameTestException("the commands of the mod changed (or their order). Missing: " + missing
                    + "; not pinned: " + unexpected + "; registered: " + own);
        }
        for (String branch : WATHE_DIVIDEND_BRANCHES) {
            if (!all.contains(branch)) {
                throw new GameTestException("missing " + branch);
            }
        }

        // The old spellings: the table names exactly the pinned ones, in order, and each old root offers exactly
        // the usages of the command it stands for.
        // 旧写法：对照表给出的恰好是固定下来的那些名字且顺序一致，每个旧根节点提供的用法恰好是它所代表命令的用法。
        if (!OLD_NAMES.equals(LegacyCommandAliases.names())
                || !List.copyOf(OLD_NAMES.keySet()).equals(List.copyOf(LegacyCommandAliases.names().keySet()))) {
            throw new GameTestException("the command rows of legacy-ids.tsv changed: expected " + OLD_NAMES
                    + ", found " + LegacyCommandAliases.names());
        }
        // The moved subcommands: the table names exactly the pinned ones, in order, and each old path offers exactly
        // the usages of its current path.
        // 已移动的子命令：对照表给出的恰好是固定下来的那些路径且顺序一致，每条旧路径提供的用法恰好是其当前路径的用法。
        if (!MOVED_PATHS.equals(LegacyCommandAliases.moved())
                || !List.copyOf(MOVED_PATHS.keySet()).equals(List.copyOf(LegacyCommandAliases.moved().keySet()))) {
            throw new GameTestException("the command_path rows of legacy-ids.tsv changed: expected " + MOVED_PATHS
                    + ", found " + LegacyCommandAliases.moved());
        }
        List<String> movedUsages = movedUsages();
        if (movedUsages.size() < MOVED_PATHS.size() || !movedUsages.equals(ownMoved)) {
            throw new GameTestException("the old paths of the moved subcommands should offer " + movedUsages
                    + " but offer " + ownMoved);
        }
        for (Map.Entry<String, String> name : OLD_NAMES.entrySet()) {
            // An old root shares the children of its command, the old literal of a moved subcommand included: that
            // one is expected under the old root as well, and again kept apart from the current commands.
            // 旧根节点共用其命令的子节点，包括已移动子命令的旧字面量：旧根节点下同样应当有它，并且同样与当前命令分开存放。
            List<String> expected = respelt(CURRENT_COMMANDS, name.getValue(), name.getKey());
            List<String> expectedMoved = respelt(movedUsages, name.getValue(), name.getKey());
            List<String> offered = new ArrayList<>();
            List<String> offeredMoved = new ArrayList<>();
            for (String command : all) {
                if (rootOf(command).equals(name.getKey())) {
                    String canonical = name.getValue() + command.substring(name.getKey().length());
                    (isMovedPath(canonical) ? offeredMoved : offered).add(command);
                }
            }
            if (expected.isEmpty() || !expected.equals(offered) || !expectedMoved.equals(offeredMoved)) {
                throw new GameTestException(name.getKey() + " should offer " + expected + " and the old paths "
                        + expectedMoved + " but offers " + offered + " and " + offeredMoved);
            }
        }
        for (String command : COMMANDS_WITHOUT_AN_OLD_NAME) {
            if (dispatcher.getRoot().getChild("sparkdlc:" + command) != null) {
                throw new GameTestException("sparkdlc:" + command + " never existed and must not be registered");
            }
        }
        context.complete();
    }

    /**
     * An old spelling must be the same command, not a look-alike: the same executor and requirement objects on the
     * node, the same child nodes, no redirect, and for every input the same parse (same nodes after the command's
     * own literal, same executor, nothing left over). Checked for every alias of the legacy table (the colon roots
     * of 2.0.1 and the roots of the five former mods) and for every colon root Wathe registers against its
     * {@code /wathe} subcommand. The old path of a moved subcommand is checked the same way, typed under its old
     * parent and through that parent's old root, except for the requirement: its literal asks for the whole current
     * path (see {@link #aMovedSubcommandIsUsableWhereItsCurrentPathIs}).
     * 旧写法必须是同一条命令，而不是相似的另一条：节点上是同一个执行器与权限要求对象，子节点相同，没有 redirect，并且每条输入的
     * 解析结果相同（命令自身字面量之后的节点相同、执行器相同、没有剩余输入）。对照表中的每个别名（2.0.1 的冒号根节点与五个旧模组的
     * 根节点）都要检查，Wathe 注册的每个冒号根节点也要与其 {@code /wathe} 子命令对照检查。已移动子命令的旧路径以同样方式检查——
     * 既在旧父节点下输入，也经由该父节点的旧根节点输入——只有权限要求除外：它的字面量询问的是整条当前路径
     * （见 {@link #aMovedSubcommandIsUsableWhereItsCurrentPathIs}）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void everyOldSpellingIsTheSameCommand(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        ServerCommandSource source = server.getCommandSource();
        CommandNode<ServerCommandSource> root = dispatcher.getRoot();

        Map<String, String> spellings = new LinkedHashMap<>(LegacyCommandAliases.names());
        for (String subcommand : WATHE_SUBCOMMANDS) {
            spellings.put("wathe:" + subcommand, "wathe " + subcommand);
        }
        for (Map.Entry<String, String> name : spellings.entrySet()) {
            CommandNode<ServerCommandSource> current = dispatcher.findNode(List.of(name.getValue().split(" ")));
            CommandNode<ServerCommandSource> old = root.getChild(name.getKey());
            if (current == null || old == null) {
                throw new GameTestException("missing command " + (current == null ? name.getValue() : name.getKey()));
            }
            if (old == current || old.getCommand() != current.getCommand()
                    || old.getRequirement() != current.getRequirement() || old.getRedirect() != null
                    || current.getRedirect() != null
                    || !sameNodes(List.copyOf(old.getChildren()), List.copyOf(current.getChildren()))) {
                throw new GameTestException(name.getKey() + " is not the same command as " + name.getValue());
            }
            if (!LegacyCommandAliases.isOldRoot(name.getKey())) {
                throw new GameTestException(name.getKey() + " would be offered by tab completion");
            }
        }
        for (String shown : List.of("sparkdlc", "wathe", "replay", "wathe:", "execute")) {
            if (LegacyCommandAliases.isOldRoot(shown)) {
                throw new GameTestException(shown + " must not be hidden from tab completion");
            }
        }

        Map<String, List<String>> oldNamesOf = oldNamesOf(spellings);
        // A moved subcommand: its old literal is a node of its own with the executor and the very child nodes of
        // the current node, no redirect; the old parent hides it from tab completion and the current parent does
        // not hide the current literal.
        // 已移动的子命令：旧字面量是一个独立的节点，带有当前节点的执行器与同一批子节点，没有 redirect；旧父节点在 Tab 补全中
        // 隐藏它，当前父节点则不隐藏当前字面量。
        for (Map.Entry<String, String> moved : movedSpellings(oldNamesOf).entrySet()) {
            List<String> oldPath = List.of(moved.getKey().split(" "));
            List<String> currentPath = List.of(moved.getValue().split(" "));
            CommandNode<ServerCommandSource> current = dispatcher.findNode(currentPath);
            CommandNode<ServerCommandSource> old = dispatcher.findNode(oldPath);
            if (current == null || old == null) {
                throw new GameTestException("missing command " + (current == null ? moved.getValue() : moved.getKey()));
            }
            if (old == current || old.getCommand() != current.getCommand() || old.getRedirect() != null
                    || current.getRedirect() != null
                    || !sameNodes(List.copyOf(old.getChildren()), List.copyOf(current.getChildren()))) {
                throw new GameTestException(moved.getKey() + " is not the same command as " + moved.getValue());
            }
            CommandNode<ServerCommandSource> oldParent = dispatcher.findNode(oldPath.subList(0, oldPath.size() - 1));
            CommandNode<ServerCommandSource> currentParent =
                    dispatcher.findNode(currentPath.subList(0, currentPath.size() - 1));
            if (!LegacyCommandAliases.movedNamesUnder(root, oldParent).contains(oldPath.getLast())) {
                throw new GameTestException(moved.getKey() + " would be offered by tab completion");
            }
            if (LegacyCommandAliases.movedNamesUnder(root, currentParent).contains(currentPath.getLast())) {
                throw new GameTestException(moved.getValue() + " must not be hidden from tab completion");
            }
        }

        Set<String> sampled = new TreeSet<>();
        List<String> inputs = new ArrayList<>(SAMPLE_INPUTS);
        inputs.addAll(WATHE_SAMPLE_INPUTS);
        RETIRED_MAP_VARIABLE_WRITES.forEach((branch, arguments) ->
                inputs.add("wathe mapVariables set " + branch + " " + arguments));
        for (String input : inputs) {
            List<OldSpelling> oldSpellings = oldSpellingsOf(input, oldNamesOf);
            if (oldSpellings.isEmpty()) {
                continue;
            }
            sampled.add(pathOf(input));
            for (String moved : MOVED_PATHS.values()) {
                if (isUnder(input, moved)) {
                    sampled.add(moved);
                }
            }
            ParseResults<ServerCommandSource> current = parseFully(dispatcher, input, source);
            List<CommandNode<ServerCommandSource>> currentNodes = nodes(current);
            for (OldSpelling oldSpelling : oldSpellings) {
                ParseResults<ServerCommandSource> old = parseFully(dispatcher, oldSpelling.input(), source);
                List<CommandNode<ServerCommandSource>> oldNodes = nodes(old);
                if (old.getContext().getCommand() != current.getContext().getCommand() || !sameNodes(
                        oldNodes.subList(oldSpelling.ownNodes(), oldNodes.size()),
                        currentNodes.subList(oldSpelling.canonicalNodes(), currentNodes.size()))) {
                    throw new GameTestException("'" + input + "' does not parse to the same command as '"
                            + oldSpelling.input() + "'");
                }
            }
        }
        Set<String> aliased = new TreeSet<>(LegacyCommandAliases.names().values());
        aliased.addAll(MOVED_PATHS.values());
        aliased.removeAll(sampled);
        if (!aliased.isEmpty()) {
            throw new GameTestException("every command with an old name needs a sample input; none for " + aliased);
        }
        // Running both steps again adds nothing: they are safe on a dispatcher that was already completed.
        // 两个步骤再运行一次不会新增任何内容：对已经补全的分发器是安全的。
        int rootsBefore = root.getChildren().size();
        if (LegacyCommandAliases.register(dispatcher) != 0 || WatheCommandTree.reshape(dispatcher) != 0
                || root.getChildren().size() != rootsBefore) {
            throw new GameTestException("registering the old spellings a second time changed the tree");
        }
        context.complete();
    }

    /**
     * What a client is sent. An old spelling shares its child nodes with the current one on the server; the tree
     * built for a source and the command tree packet must cope with that, and the tree a client rebuilds from the
     * packet must know both spellings with the same shape, so an old spelling typed in chat is recognised and its
     * arguments are completed. ({@code makeTreeForSource} is private; the server calls it from
     * {@code sendCommandTree}.)
     * 客户端收到的内容。旧写法在服务端与当前写法共用子节点；为命令源构建的命令树和命令树数据包必须能处理这一点，客户端根据数据包
     * 重建的命令树也必须以相同的结构包含两种写法，这样在聊天栏输入旧写法时能被识别并获得参数补全。
     * （{@code makeTreeForSource} 是私有方法；服务器在 {@code sendCommandTree} 中调用它。）
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCommandTreeSentToClientsKnowsEverySpelling(TestContext context)
            throws ReflectiveOperationException {
        MinecraftServer server = context.getWorld().getServer();
        CommandManager commands = server.getCommandManager();
        ServerCommandSource source = server.getCommandSource();
        RootCommandNode<CommandSource> built = new RootCommandNode<>();
        Map<CommandNode<ServerCommandSource>, CommandNode<CommandSource>> builtNodes = new HashMap<>();
        builtNodes.put(commands.getDispatcher().getRoot(), built);
        Method makeTreeForSource = CommandManager.class.getDeclaredMethod("makeTreeForSource", CommandNode.class,
                CommandNode.class, ServerCommandSource.class, Map.class);
        makeTreeForSource.setAccessible(true);
        makeTreeForSource.invoke(commands, commands.getDispatcher().getRoot(), built, source, builtNodes);

        PacketByteBuf buffer = new PacketByteBuf(Unpooled.buffer());
        CommandTreeS2CPacket.CODEC.encode(buffer, new CommandTreeS2CPacket(built));
        RootCommandNode<CommandSource> received = CommandTreeS2CPacket.CODEC.decode(buffer).getCommandTree(
                CommandRegistryAccess.of(server.getRegistryManager(), server.getSaveProperties().getEnabledFeatures()));
        CommandDispatcher<CommandSource> client = new CommandDispatcher<>(received);

        Map<String, String> spellings = new LinkedHashMap<>(LegacyCommandAliases.names());
        for (String subcommand : WATHE_SUBCOMMANDS) {
            spellings.put("wathe:" + subcommand, "wathe " + subcommand);
        }
        for (Map.Entry<String, String> name : spellings.entrySet()) {
            CommandNode<CommandSource> current = client.findNode(List.of(name.getValue().split(" ")));
            CommandNode<CommandSource> old = received.getChild(name.getKey());
            if (current == null || old == null) {
                throw new GameTestException("the client tree lacks " + (current == null ? name.getValue() : name.getKey()));
            }
            if ((old.getCommand() == null) != (current.getCommand() == null)
                    || !List.copyOf(old.getChildren()).equals(List.copyOf(current.getChildren()))) {
                throw new GameTestException("the client sees " + name.getKey() + " with another shape than "
                        + name.getValue());
            }
        }
        Map<String, List<String>> oldNamesOf = oldNamesOf(spellings);
        // A moved subcommand: the client knows the old path with the shape of the current one, and what decides the
        // hiding works on the tree it rebuilt (the packet merges equal nodes, so the hiding goes by the parent).
        // 已移动的子命令：客户端以当前路径的结构认得旧路径，决定隐藏的逻辑在它重建的命令树上同样有效（数据包会合并相等的节点，
        // 因此隐藏按父节点判断）。
        for (Map.Entry<String, String> moved : movedSpellings(oldNamesOf).entrySet()) {
            List<String> oldPath = List.of(moved.getKey().split(" "));
            List<String> currentPath = List.of(moved.getValue().split(" "));
            CommandNode<CommandSource> current = client.findNode(currentPath);
            CommandNode<CommandSource> old = client.findNode(oldPath);
            if (current == null || old == null) {
                throw new GameTestException("the client tree lacks "
                        + (current == null ? moved.getValue() : moved.getKey()));
            }
            if ((old.getCommand() == null) != (current.getCommand() == null)
                    || !List.copyOf(old.getChildren()).equals(List.copyOf(current.getChildren()))) {
                throw new GameTestException("the client sees " + moved.getKey() + " with another shape than "
                        + moved.getValue());
            }
            CommandNode<CommandSource> oldParent = client.findNode(oldPath.subList(0, oldPath.size() - 1));
            CommandNode<CommandSource> currentParent = client.findNode(currentPath.subList(0, currentPath.size() - 1));
            if (!LegacyCommandAliases.movedNamesUnder(received, oldParent).contains(oldPath.getLast())) {
                throw new GameTestException("a client would be offered " + moved.getKey() + " by tab completion");
            }
            if (LegacyCommandAliases.movedNamesUnder(received, currentParent).contains(currentPath.getLast())) {
                throw new GameTestException("a client would not be offered " + moved.getValue()
                        + " by tab completion");
            }
        }
        List<String> inputs = new ArrayList<>(SAMPLE_INPUTS);
        inputs.addAll(WATHE_SAMPLE_INPUTS);
        for (String input : inputs) {
            List<String> typedInputs = new ArrayList<>(List.of(input));
            oldSpellingsOf(input, oldNamesOf).forEach(oldSpelling -> typedInputs.add(oldSpelling.input()));
            for (String typed : typedInputs) {
                ParseResults<CommandSource> parse = client.parse(typed, source);
                if (parse.getReader().canRead() || !parse.getExceptions().isEmpty()
                        || parse.getContext().getCommand() == null) {
                    throw new GameTestException("a client would show '" + typed + "' as an unknown command");
                }
            }
        }
        context.complete();
    }

    /**
     * End to end through {@code CommandManager}, every spelling: a command that is executable by itself (the case a
     * Brigadier redirect cannot serve), a query, and a change made under an old spelling that the canonical one
     * reads back. Each run answers exactly once.
     * 经由 {@code CommandManager} 的端到端执行，每种写法各一遍：本身可执行的命令（Brigadier redirect 无法处理的情形）、一次
     * 查询，以及用旧写法做出、再用规范写法读回的修改。每次执行恰好应答一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOldSpellingRunsTheSameCommand(TestContext context) {
        ServerWorld world = context.getWorld();
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
        float chanceBefore = traits.getTraitSlotRollChance();
        // The tablet commands set every world; each world gets its own values back. / 平板命令会设置所有世界；各世界恢复各自的值。
        Map<ServerWorld, int[]> tabletBefore = new HashMap<>();
        for (ServerWorld each : world.getServer().getWorlds()) {
            TabletWorldComponent tablet = TabletWorldComponent.KEY.get(each);
            tabletBefore.put(each, new int[]{tablet.chatIntervalTicks(), tablet.meetingDurationTicks()});
        }
        int voteSecondsBefore = Math.max(1, TabletWorldComponent.KEY.get(world).meetingDurationTicks() / 20);
        try {
            expectSameSingleAnswer(world, "sparkdlc antifastround",
                    "sparkdlc:antifastround", "sparkfactionapi:antifastround");
            expectSameSingleAnswer(world, "sparkdlc traitSlotRollChance",
                    "sparkdlc:traitSlotRollChance", "sparktraits:traitSlotRollChance");
            expectSameSingleAnswer(world, "sparkdlc detectiveCaseLimit", "sparkdlc:detectiveCaseLimit",
                    "sparkstrength:detectiveCaseLimit", "sparkStrength:detectiveCaseLimit");
            expectSameSingleAnswer(world, "sparkdlc witchFactor", "sparkdlc:witchFactor", "sparkwitch:witchFactor");
            expectSameSingleAnswer(world, "sparkdlc tabletChatInterval",
                    "sparkdlc:tabletChatInterval", "sparkStrength:tabletChatInterval");
            expectSameSingleAnswer(world, "sparkdlc voteTime " + voteSecondsBefore,
                    "sparkdlc:voteTime " + voteSecondsBefore, "sparkstength:voteTime " + voteSecondsBefore);
            expectSameSingleAnswer(world, "sparkdlc healthMode", "sparkdlc:healthMode");
            // Wathe's help prints several lines; both spellings must print the same ones.
            // Wathe 的帮助会输出多行；两种写法输出的内容必须相同。
            List<String> help = run(world, "wathe gameSettings help");
            List<String> oldHelp = run(world, "wathe:gameSettings help");
            if (help.isEmpty() || !help.equals(oldHelp)) {
                throw new GameTestException("wathe gameSettings help answered " + help
                        + " but wathe:gameSettings help answered " + oldHelp);
            }

            List<String> interval = run(world, "sparkStrength:tabletChatInterval 2.5");
            List<String> intervalBack = run(world, "sparkdlc tabletChatInterval");
            if (interval.size() != 1 || !interval.getFirst().contains("2.5") || intervalBack.size() != 1
                    || !intervalBack.getFirst().contains("2.5")) {
                throw new GameTestException("sparkStrength:tabletChatInterval 2.5 answered " + interval
                        + ", then sparkdlc tabletChatInterval answered " + intervalBack);
            }
            for (String old : List.of("sparkdlc:traitSlotRollChance 37", "sparktraits:traitSlotRollChance 41")) {
                String percent = old.substring(old.indexOf(' ') + 1);
                List<String> set = run(world, old);
                List<String> readBack = run(world, "sparkdlc traitSlotRollChance");
                if (set.size() != 1 || !set.getFirst().contains(percent) || readBack.size() != 1
                        || !readBack.getFirst().contains(percent)) {
                    throw new GameTestException(old + " answered " + set
                            + ", then sparkdlc traitSlotRollChance answered " + readBack);
                }
            }
            expectSameSingleAnswer(world, "sparkdlc traitSlotRollChance 12",
                    "sparkdlc:traitSlotRollChance 12", "sparktraits:traitSlotRollChance 12");
        } finally {
            traits.setTraitSlotRollChance(chanceBefore);
            tabletBefore.forEach((each, values) -> {
                TabletWorldComponent.KEY.get(each).setChatIntervalTicks(values[0]);
                TabletWorldComponent.KEY.get(each).setMeetingDurationTicks(values[1]);
            });
        }
        context.complete();
    }

    /**
     * A data-pack function written before the space roots still loads. Minecraft parses every line of a function
     * against the dispatcher with a source of the function permission level that has no world and no server, and
     * drops the whole function when one line does not parse; this test does exactly that parse
     * ({@code CommandFunction.create}, what {@code FunctionLoader} calls) for every sample input under every
     * spelling, the four retired map-variable writes and the old path of a moved subcommand included. A line loads
     * under an old spelling exactly when it loads under the canonical one (a command above the function permission
     * level loads under neither), and the retired writes and the commands of the default level must load.
     * 在空格根节点出现之前编写的数据包函数仍能加载。Minecraft 用一个具有函数权限等级、没有世界也没有服务器的命令源，针对分发器解析
     * 函数的每一行，只要有一行无法解析就丢弃整个函数；本测试对每条示例输入的每种写法（包括四个已退役的地图变量写入与已移动子命令的
     * 旧路径）执行的正是这一解析（{@code CommandFunction.create}，即 {@code FunctionLoader} 调用的方法）。一行在旧写法下能加载，
     * 当且仅当它在规范写法下能加载（高于函数权限等级的命令在两种写法下都不能加载）；已退役的写入与默认等级的命令必须能加载。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void oldSpellingsLoadInADataPackFunction(TestContext context) {
        CommandDispatcher<ServerCommandSource> dispatcher =
                context.getWorld().getServer().getCommandManager().getDispatcher();
        ServerCommandSource functionSource = new ServerCommandSource(CommandOutput.DUMMY, Vec3d.ZERO, Vec2f.ZERO,
                null, 2, "", ScreenTexts.EMPTY, null, null);
        Map<String, String> spellings = new LinkedHashMap<>(LegacyCommandAliases.names());
        for (String subcommand : WATHE_SUBCOMMANDS) {
            spellings.put("wathe:" + subcommand, "wathe " + subcommand);
        }
        Map<String, List<String>> oldNamesOf = oldNamesOf(spellings);
        List<String> mustLoad = new ArrayList<>(List.of("sparkdlc setMana 5 @a", "sparkdlc addTrait anxiety @a",
                "sparkdlc voteTime 60", "sparkdlc clearCooldown @a", "sparkdlc mapControl some_map off",
                "wathe mapvote", "wathe stop", "wathe gameSettings set roleDividend ghost 3",
                // A moved subcommand: its old path is expanded from the first line; after `execute run` every
                // spelling is named, since nothing expands those.
                // 已移动的子命令：它的旧路径由第一行展开；`execute run` 之后的每种写法都逐一列出，因为那里不会自动展开。
                "sparkdlc demolition attackers 1", "execute run sparkdlc demolition attackers 1",
                "execute run sparkdlc teamFight attackers 1", "execute run sparkdlc:teamFight attackers 1"));
        RETIRED_MAP_VARIABLE_WRITES.forEach((branch, arguments) ->
                mustLoad.add("wathe mapVariables set " + branch + " " + arguments));
        List<String> inputs = new ArrayList<>(SAMPLE_INPUTS);
        inputs.addAll(WATHE_SAMPLE_INPUTS);
        inputs.addAll(mustLoad);
        List<String> loaded = new ArrayList<>();
        int oldLines = 0;
        for (String input : inputs) {
            String canonicalFailure = functionFailure(dispatcher, functionSource, List.of(input));
            if (canonicalFailure != null && mustLoad.contains(input)) {
                throw new GameTestException("a function with the line '" + input + "' would be dropped: "
                        + canonicalFailure);
            }
            if (canonicalFailure == null) {
                loaded.add(input);
            }
            for (OldSpelling oldSpelling : oldSpellingsOf(input, oldNamesOf)) {
                String line = oldSpelling.input();
                String failure = functionFailure(dispatcher, functionSource, List.of(line));
                if ((failure == null) != (canonicalFailure == null)) {
                    throw new GameTestException("in a function '" + input + "' "
                            + (canonicalFailure == null ? "loads" : "fails (" + canonicalFailure + ")") + " but '"
                            + line + "' " + (failure == null ? "loads" : "fails (" + failure + ")"));
                }
                if (failure == null) {
                    loaded.add(line);
                    oldLines++;
                }
            }
        }
        if (oldLines < mustLoad.size()) {
            throw new GameTestException("too few old spellings were loaded to prove anything: " + loaded);
        }
        // And all of them as one function, the way a pack ships them. / 再把它们作为一个函数整体解析，与数据包中的形态一致。
        String failure = functionFailure(dispatcher, functionSource, loaded);
        if (failure != null) {
            throw new GameTestException("the lines load one by one but not as one function: " + failure);
        }
        context.complete();
    }

    /**
     * {@code /reload} builds a new command dispatcher: Minecraft constructs a fresh {@code DataPackContents}, whose
     * constructor creates the command manager (every registration callback runs again) before any function is
     * parsed against it. This test constructs one the same way — without applying it to the server — and expects
     * the new dispatcher to be complete: every old spelling an alias of its canonical command (the old path of a
     * moved subcommand too), every Wathe command under both roots as shared nodes, and the retired writes retired.
     * {@code /reload} 会构建新的命令分发器：Minecraft 构造一个新的 {@code DataPackContents}，其构造器创建命令管理器
     * （所有注册回调再次运行），之后才针对它解析函数。本测试以同样的方式构造一个——不把它应用到服务器——并要求新的分发器是完整的：
     * 每种旧写法都是其规范命令的别名（已移动子命令的旧路径也是），每条 Wathe 命令都以共用节点的形式位于两个根节点之下，
     * 已退役的写入处于退役状态。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aReloadBuildsEverySpellingAgain(TestContext context) throws ReflectiveOperationException {
        MinecraftServer server = context.getWorld().getServer();
        Constructor<DataPackContents> constructor = DataPackContents.class.getDeclaredConstructor(
                DynamicRegistryManager.Immutable.class, FeatureSet.class,
                CommandManager.RegistrationEnvironment.class, int.class);
        constructor.setAccessible(true);
        DataPackContents reloaded = constructor.newInstance(server.getRegistryManager(),
                server.getSaveProperties().getEnabledFeatures(), CommandManager.RegistrationEnvironment.DEDICATED,
                server.getFunctionPermissionLevel());
        CommandDispatcher<ServerCommandSource> dispatcher = reloaded.getCommandManager().getDispatcher();
        if (dispatcher == server.getCommandManager().getDispatcher()) {
            throw new GameTestException("the reload must have built a dispatcher of its own");
        }
        Map<String, String> spellings = new LinkedHashMap<>(LegacyCommandAliases.names());
        for (String subcommand : WATHE_SUBCOMMANDS) {
            spellings.put("wathe:" + subcommand, "wathe " + subcommand);
        }
        for (Map.Entry<String, String> name : spellings.entrySet()) {
            CommandNode<ServerCommandSource> current = dispatcher.findNode(List.of(name.getValue().split(" ")));
            CommandNode<ServerCommandSource> old = dispatcher.getRoot().getChild(name.getKey());
            if (current == null || old == null || old.getCommand() != current.getCommand()
                    || old.getRequirement() != current.getRequirement()
                    || !sameNodes(List.copyOf(old.getChildren()), List.copyOf(current.getChildren()))) {
                throw new GameTestException("after a reload " + name.getKey() + " is not the same command as "
                        + name.getValue());
            }
        }
        for (Map.Entry<String, String> moved : movedSpellings(oldNamesOf(spellings)).entrySet()) {
            CommandNode<ServerCommandSource> current = dispatcher.findNode(List.of(moved.getValue().split(" ")));
            CommandNode<ServerCommandSource> old = dispatcher.findNode(List.of(moved.getKey().split(" ")));
            if (current == null || old == null || old == current || old.getCommand() != current.getCommand()
                    || !sameNodes(List.copyOf(old.getChildren()), List.copyOf(current.getChildren()))) {
                throw new GameTestException("after a reload " + moved.getKey() + " is not the same command as "
                        + moved.getValue());
            }
        }
        ServerCommandSource source = server.getCommandSource();
        for (Map.Entry<String, String> write : RETIRED_MAP_VARIABLE_WRITES.entrySet()) {
            for (String spelling : List.of("wathe mapVariables", "wathe:mapVariables")) {
                ParseResults<ServerCommandSource> parse = parseFully(dispatcher,
                        spelling + " set " + write.getKey() + " " + write.getValue(), source);
                if (parse.getContext().getCommand() != WatheCommandTree.RETIRED_WRITE) {
                    throw new GameTestException("after a reload " + spelling + " set " + write.getKey()
                            + " can write again");
                }
            }
        }
        context.complete();
    }

    /**
     * {@code /sparkdlc slimeMap save} captures the dimension of a registered map and nothing else. The shared
     * vanilla dimensions are refused with the reason — named through a registered map or taken from where the
     * source stands — and nothing is registered or queued for them; an id that is no map is an unknown map.
     * {@code /sparkdlc slimeMap save} 只捕获已注册地图的维度。原版公共维度会被拒绝并说明原因——无论是通过已注册地图指定，
     * 还是取自命令源所在的世界——并且不会为它们登记或排队任何内容；不是地图的 id 则是未知地图。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void slimeMapSaveRefusesWhatIsNotAMap(TestContext context) {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        MapRegistry registry = MapRegistry.getInstance();
        Map<Identifier, MapRegistryEntry> previous = new HashMap<>(registry.getMaps());
        Identifier netherMap = Identifier.of("sparkdlc_gametest", "nether_as_map");
        try {
            registry.register(netherMap, new MapRegistryEntry(World.NETHER.getValue(), "Nether", Optional.empty(),
                    new MapEnhancementsConfiguration(List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
                            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                            Optional.empty(), Optional.empty()), 1, 16));
            Map<String, RegistryKey<World>> refused = new LinkedHashMap<>();
            refused.put("sparkdlc slimeMap save", SlimeMaps.logicalKey(world));
            refused.put("sparkdlc slimeMap save " + netherMap, World.NETHER);
            for (Map.Entry<String, RegistryKey<World>> command : refused.entrySet()) {
                RegistryKey<World> key = command.getValue();
                if (!key.equals(World.OVERWORLD) && !key.equals(World.NETHER) && !key.equals(World.END)) {
                    throw new GameTestException("the fixture expects the test world to be a vanilla dimension: " + key);
                }
                SlimeMaps.Status before = SlimeMaps.status(server, key);
                List<String> answers = run(world, command.getKey());
                if (answers.size() != 1 || !answers.getFirst().contains(key.getValue().toString())
                        || !answers.getFirst().contains("/sparkdlc slimeMap save <map>")) {
                    throw new GameTestException("'" + command.getKey() + "' answered " + answers);
                }
                if (!java.util.Objects.equals(before, SlimeMaps.status(server, key))
                        || SlimeMaps.templateCaptureInFlight(server, key.getValue())) {
                    throw new GameTestException("'" + command.getKey() + "' registered or queued " + key.getValue());
                }
            }
            Identifier unknown = Identifier.of("sparkdlc_gametest", "no_such_map");
            List<String> answers = run(world, "sparkdlc slimeMap save " + unknown);
            if (answers.isEmpty() || !answers.getFirst().contains(unknown.toString())
                    || SlimeMaps.status(server, RegistryKey.of(RegistryKeys.WORLD, unknown)) != null) {
                throw new GameTestException("saving an unknown map answered " + answers);
            }
        } finally {
            registry.clear();
            previous.forEach(registry::register);
        }
        context.complete();
    }

    /**
     * The literals that only group other commands are not offered to a source that can use nothing below them:
     * {@code /sparkdlc map} and {@code /wathe} ask "may this source use at least one child", so a plain player's
     * command tree has neither, an operator's has both, and a single granted Wathe node is enough for {@code /wathe}.
     * The {@code /sparkdlc} root itself stays open (it holds commands everyone may use).
     * 仅用于给其他命令分组的字面量不会提示给在其下什么都不能用的命令源：{@code /sparkdlc map} 与 {@code /wathe} 询问的是
     * “该命令源是否至少能使用一个子节点”，因此普通玩家的命令树里两者都没有，管理员的命令树里两者都有，而只要被授予一个 Wathe 节点
     * 就足以看到 {@code /wathe}。{@code /sparkdlc} 根节点本身保持开放（其下有所有人都能使用的命令）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void groupLiteralsAreUsableOnlyWithAUsableChild(TestContext context) {
        ServerWorld world = context.getWorld();
        CommandNode<ServerCommandSource> root = world.getServer().getCommandManager().getDispatcher().getRoot();
        CommandNode<ServerCommandSource> sparkdlc = root.getChild("sparkdlc");
        CommandNode<ServerCommandSource> map = child(sparkdlc, "map");
        CommandNode<ServerCommandSource> wathe = root.getChild("wathe");
        if (sparkdlc == null || map == null || wathe == null) {
            throw new GameTestException("missing /sparkdlc, /sparkdlc map or /wathe");
        }
        if (map.getCommand() != null || wathe.getCommand() != null) {
            throw new GameTestException("a group literal must not be executable itself");
        }
        registerProvider();
        try {
            expect(new Check("sparkdlc", level -> sparkdlc.canUse(probe(world, level))), 0, true,
                    "the root holds commands everyone may use");
            for (CommandNode<ServerCommandSource> group : List.of(map, wathe)) {
                Check check = new Check(group.getName(), level -> group.canUse(probe(world, level)));
                expect(check, 0, false, "a plain player can use nothing below it");
                expect(check, 2, true, "an operator can use its children");
                for (int level : new int[]{0, 2, 4}) {
                    ServerCommandSource source = probe(world, level);
                    boolean anyChild = group.getChildren().stream().anyMatch(node -> node.canUse(source));
                    if (group.canUse(source) != anyChild) {
                        throw new GameTestException(group.getName() + " at op level " + level
                                + " does not follow its children");
                    }
                }
            }
            PROVIDER_ANSWERS.put("wathe.command.mapvote", TriState.TRUE);
            expect(new Check("wathe", level -> wathe.canUse(probe(world, level))), 0, true,
                    "one granted Wathe node opens the group");
            expect(new Check("map", level -> map.canUse(probe(world, level))), 0, false,
                    "a Wathe node opens nothing under /sparkdlc map");
        } finally {
            PROVIDER_ANSWERS.clear();
        }
        context.complete();
    }

    /**
     * {@code /replay} and {@code /sparkdlc replay} are the same command, not a look-alike: the same executor and
     * requirement objects on the node, the same child nodes, and the same parse for every input. The packet the
     * client receives copes with the shared node, and the rebuilt client tree knows both names with the same shape.
     * {@code /replay} 与 {@code /sparkdlc replay} 是同一条命令，而不是相似的另一条：节点上是同一个执行器与权限要求对象，
     * 子节点相同，并且每条输入的解析结果相同。客户端收到的命令树数据包能处理共享节点，重建出的客户端命令树以相同结构包含两个名字。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void replayIsTheSameCommandUnderBothNames(TestContext context) throws ReflectiveOperationException {
        MinecraftServer server = context.getWorld().getServer();
        CommandManager commands = server.getCommandManager();
        CommandDispatcher<ServerCommandSource> dispatcher = commands.getDispatcher();
        CommandNode<ServerCommandSource> sparkdlc = dispatcher.getRoot().getChild("sparkdlc");
        CommandNode<ServerCommandSource> subcommand = sparkdlc == null ? null : sparkdlc.getChild("replay");
        CommandNode<ServerCommandSource> root = dispatcher.getRoot().getChild("replay");
        if (subcommand == null || root == null) {
            throw new GameTestException("missing one of the replay entries: subcommand " + subcommand
                    + ", root " + root);
        }
        if (root.getCommand() != subcommand.getCommand() || root.getRequirement() != subcommand.getRequirement()
                || root.getRedirect() != null
                || !sameNodes(List.copyOf(root.getChildren()), List.copyOf(subcommand.getChildren()))) {
            throw new GameTestException("/replay is not the same command as /sparkdlc replay");
        }

        // What a client is sent: the tree built for a player and the command tree packet must cope with the shared
        // nodes, and the tree a client rebuilds from the packet must know both names with the same shape. The tree is
        // filtered by what the source may use, and /replay requires a player, so the source here is a mock player at
        // operator level — the server console would see neither replay entry at all.
        // 客户端收到的内容：为玩家构建的命令树和命令树数据包必须能处理共享节点；客户端根据数据包重建的命令树必须以相同结构
        // 包含两个名字。命令树按命令源可用的内容过滤，而 /replay 仅限玩家，因此这里的命令源是 OP 级别的模拟玩家——
        // 服务器控制台根本看不到任何 replay 入口。
        var player = net.fabricmc.fabric.api.entity.FakePlayer.get(context.getWorld(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "CommandTreeProbe"));
        ServerCommandSource source = player.getCommandSource().withLevel(4);
        RootCommandNode<CommandSource> built = new RootCommandNode<>();
        Map<CommandNode<ServerCommandSource>, CommandNode<CommandSource>> builtNodes = new HashMap<>();
        builtNodes.put(dispatcher.getRoot(), built);
        Method makeTreeForSource = CommandManager.class.getDeclaredMethod("makeTreeForSource", CommandNode.class,
                CommandNode.class, ServerCommandSource.class, Map.class);
        makeTreeForSource.setAccessible(true);
        makeTreeForSource.invoke(commands, dispatcher.getRoot(), built, source, builtNodes);

        PacketByteBuf buffer = new PacketByteBuf(Unpooled.buffer());
        CommandTreeS2CPacket.CODEC.encode(buffer, new CommandTreeS2CPacket(built));
        RootCommandNode<CommandSource> received = CommandTreeS2CPacket.CODEC.decode(buffer).getCommandTree(
                CommandRegistryAccess.of(server.getRegistryManager(), server.getSaveProperties().getEnabledFeatures()));
        CommandNode<CommandSource> clientRoot = received.getChild("replay");
        CommandNode<CommandSource> clientSparkdlc = received.getChild("sparkdlc");
        CommandNode<CommandSource> clientSubcommand = clientSparkdlc == null ? null : clientSparkdlc.getChild("replay");
        if (clientRoot == null || clientSubcommand == null
                || (clientRoot.getCommand() == null) != (clientSubcommand.getCommand() == null)
                || !List.copyOf(clientRoot.getChildren()).equals(List.copyOf(clientSubcommand.getChildren()))) {
            throw new GameTestException("the client sees /replay and /sparkdlc replay with different shapes");
        }
        CommandDispatcher<CommandSource> client = new CommandDispatcher<>(received);
        for (String input : List.of("sparkdlc clearCooldown @a", "sparkdlc addTask Sleep", "replay",
                "replay chat", "sparkdlc replay", "sparkdlc replay chat",
                "sparkdlc enableTrait anxiety", "sparkdlc setMana 5 @a")) {
            ParseResults<CommandSource> parse = client.parse(input, source);
            if (parse.getReader().canRead() || !parse.getExceptions().isEmpty()
                    || parse.getContext().getCommand() == null) {
                throw new GameTestException("a client would show '" + input + "' as an unknown command");
            }
        }
        context.complete();
    }

    /**
     * Wathe's commands hang under the one {@code /wathe} root and keep the root Wathe registered: every subcommand
     * is there with its own permission requirement and executable shape, the mod's two dividend branches sit in the
     * settings tree, every variable of {@code mapVariables set} is still a branch, and both spellings parse.
     * Wathe 的命令挂在唯一的 {@code /wathe} 根节点下，同时保留 Wathe 注册的根节点：每条子命令都带着自己的权限要求与可执行形态存在，
     * 本模组的两个除数分支位于设置树中，{@code mapVariables set} 的每个变量仍是一个分支，两种写法都能解析。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void watheCommandsAreUnderTheWatheRoot(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        CommandNode<ServerCommandSource> wathe = dispatcher.getRoot().getChild("wathe");
        if (wathe == null) {
            throw new GameTestException("the /wathe root is missing");
        }
        List<String> children = new ArrayList<>();
        for (CommandNode<ServerCommandSource> child : wathe.getChildren()) {
            children.add(child.getName());
        }
        if (!children.equals(WATHE_SUBCOMMANDS)) {
            throw new GameTestException("the /wathe subcommands changed: expected " + WATHE_SUBCOMMANDS
                    + ", found " + children);
        }
        List<String> colonRoots = new ArrayList<>();
        for (CommandNode<ServerCommandSource> node : dispatcher.getRoot().getChildren()) {
            if (node.getName().startsWith("wathe:")) {
                colonRoots.add(node.getName().substring("wathe:".length()));
            }
        }
        if (!colonRoots.equals(WATHE_SUBCOMMANDS)) {
            throw new GameTestException("the wathe: roots changed: expected " + WATHE_SUBCOMMANDS
                    + ", found " + colonRoots);
        }
        for (CommandNode<ServerCommandSource> child : wathe.getChildren()) {
            if (child.getChildren().isEmpty() && child.getCommand() == null) {
                throw new GameTestException("wathe " + child.getName() + " has no shape");
            }
        }

        CommandNode<ServerCommandSource> set = child(child(wathe, "mapVariables"), "set");
        if (set == null) {
            throw new GameTestException("wathe mapVariables has no set branch");
        }
        List<String> variables = new ArrayList<>(RETIRED_MAP_VARIABLE_WRITES.keySet());
        variables.addAll(List.of("spawnPosition", "playArea", "gameModeAndMapEffect"));
        for (String variable : variables) {
            if (set.getChild(variable) == null) {
                throw new GameTestException("wathe mapVariables set " + variable + " should still exist");
            }
        }

        CommandNode<ServerCommandSource> roleDividend = child(child(child(wathe, "gameSettings"), "set"),
                "roleDividend");
        if (roleDividend == null || roleDividend.getChild("third_faction") == null
                || roleDividend.getChild("ghost") == null) {
            throw new GameTestException("the dividend branches of wathe gameSettings set roleDividend are missing");
        }

        // Both spellings must parse: one playable input per representative command.
        // 两种写法都必须能解析：每条代表性命令各一条可执行输入。
        ServerCommandSource source = server.getCommandSource();
        for (String input : WATHE_SAMPLE_INPUTS) {
            parseFully(dispatcher, input, source);
            parseFully(dispatcher, "wathe:" + input.substring("wathe ".length()), source);
        }
        context.complete();
    }

    /**
     * The four retired writes of {@code mapVariables set} still parse under both spellings — the literal and the
     * argument nodes Wathe built are the ones in the tree — but their executor is the retired one: running them
     * leaves every map variable of every world as it was, reports no success and says where the setting is edited
     * now. A write that is not retired keeps Wathe's executor.
     * {@code mapVariables set} 的四个已退役写入在两种写法下仍能解析——树中仍是 Wathe 构建的字面量与参数节点——但执行器已换成退役
     * 执行器：执行它们后每个世界的每个地图变量都保持原样，不报告成功，并说明该设置现在在哪里编辑。未退役的写入保留 Wathe 的执行器。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRetiredMapVariableWritesParseAndChangeNothing(TestContext context) throws CommandSyntaxException {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        if (!List.copyOf(RETIRED_MAP_VARIABLE_WRITES.keySet()).equals(WatheCommandTree.STALE_MAP_VARIABLE_WRITES)) {
            throw new GameTestException("the retired writes changed: " + WatheCommandTree.STALE_MAP_VARIABLE_WRITES);
        }
        CommandNode<ServerCommandSource> set = dispatcher.findNode(List.of("wathe", "mapVariables", "set"));
        if (set == null || set != dispatcher.findNode(List.of("wathe:mapVariables", "set"))) {
            throw new GameTestException("both spellings must share the one mapVariables set node");
        }
        for (String branch : RETIRED_MAP_VARIABLE_WRITES.keySet()) {
            CommandNode<ServerCommandSource> node = set.getChild(branch);
            int executable = 0;
            while (node != null) {
                if (node.getCommand() != null) {
                    executable++;
                    if (node.getCommand() != WatheCommandTree.RETIRED_WRITE) {
                        throw new GameTestException("mapVariables set " + branch + " can still write");
                    }
                }
                CommandNode<ServerCommandSource> next = node.getChildren().stream().findFirst().orElse(null);
                if (next != null && !(next instanceof ArgumentCommandNode<?, ?>)) {
                    throw new GameTestException("mapVariables set " + branch + " lost an argument node");
                }
                node = next;
            }
            if (executable != 1) {
                throw new GameTestException("mapVariables set " + branch + " should end in one executable node");
            }
        }
        ParseResults<ServerCommandSource> kept = parseFully(dispatcher, "wathe mapVariables set playArea 0 0 0 1 1 1",
                server.getCommandSource());
        if (kept.getContext().getCommand() == WatheCommandTree.RETIRED_WRITE) {
            throw new GameTestException("mapVariables set playArea must stay writable");
        }

        Map<ServerWorld, NbtCompound> before = mapVariables(server);
        for (Map.Entry<String, String> write : RETIRED_MAP_VARIABLE_WRITES.entrySet()) {
            for (String spelling : List.of("wathe mapVariables", "wathe:mapVariables")) {
                String command = spelling + " set " + write.getKey() + " " + write.getValue();
                List<String> answers = new ArrayList<>();
                // Straight through the dispatcher: the lobby map reset's own guard on typed commands is not part of
                // what is asked here. / 直接经由分发器执行：大厅地图重置对输入命令的守卫不属于这里要验证的内容。
                int result = dispatcher.execute(command, source(world, 4, "SparkDlcCommandTest", answers));
                if (result != 0 || answers.size() != 1 || !answers.getFirst().contains("/sparkdlc map edit")) {
                    throw new GameTestException("'" + command + "' returned " + result + " and answered " + answers);
                }
                if (!before.equals(mapVariables(server))) {
                    throw new GameTestException("'" + command + "' changed a map variable");
                }
            }
        }
        context.complete();
    }

    /**
     * End to end through {@code CommandManager}: a subcommand that is executable by itself, a query, and a change
     * made through the tree that a second query reads back. Each run answers exactly once.
     * 经由 {@code CommandManager} 的端到端执行：本身可执行的子命令、一次查询，以及通过命令树做出、再由第二次查询读回的修改。
     * 每次执行恰好应答一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theNewCommandsRunEndToEnd(TestContext context) {
        ServerWorld world = context.getWorld();
        TraitWorldComponent traits = TraitWorldComponent.KEY.get(world);
        float chanceBefore = traits.getTraitSlotRollChance();
        // The tablet commands set every world; each world gets its own values back. / 平板命令会设置所有世界；各世界恢复各自的值。
        Map<ServerWorld, int[]> tabletBefore = new HashMap<>();
        for (ServerWorld each : world.getServer().getWorlds()) {
            TabletWorldComponent tablet = TabletWorldComponent.KEY.get(each);
            tabletBefore.put(each, new int[]{tablet.chatIntervalTicks(), tablet.meetingDurationTicks()});
        }
        try {
            expectSingleAnswer(world, "sparkdlc antifastround");
            expectSingleAnswer(world, "sparkdlc traitSlotRollChance");
            expectSingleAnswer(world, "sparkdlc detectiveCaseLimit");
            expectSingleAnswer(world, "sparkdlc witchFactor");

            List<String> interval = run(world, "sparkdlc tabletChatInterval 2.5");
            List<String> intervalBack = run(world, "sparkdlc tabletChatInterval");
            if (interval.size() != 1 || !interval.getFirst().contains("2.5") || intervalBack.size() != 1
                    || !intervalBack.getFirst().contains("2.5")) {
                throw new GameTestException("sparkdlc tabletChatInterval 2.5 answered " + interval
                        + ", then sparkdlc tabletChatInterval answered " + intervalBack);
            }

            List<String> set = run(world, "sparkdlc traitSlotRollChance 37");
            List<String> readBack = run(world, "sparkdlc traitSlotRollChance");
            if (set.size() != 1 || !set.getFirst().contains("37") || readBack.size() != 1
                    || !readBack.getFirst().contains("37")) {
                throw new GameTestException("sparkdlc traitSlotRollChance 37 answered " + set
                        + ", then sparkdlc traitSlotRollChance answered " + readBack);
            }
        } finally {
            traits.setTraitSlotRollChance(chanceBefore);
            tabletBefore.forEach((each, values) -> {
                TabletWorldComponent.KEY.get(each).setChatIntervalTicks(values[0]);
                TabletWorldComponent.KEY.get(each).setMeetingDurationTicks(values[1]);
            });
        }
        context.complete();
    }

    /** The lobby and each match have separate world components. / 大厅和比赛副本各有独立的世界组件。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void ghostSettingsFollowPlayersIntoTheNextMatch(TestContext context) throws CommandSyntaxException {
        MinecraftServer server = context.getWorld().getServer();
        ServerWorld lobby = server.getOverworld();
        ServerWorld arena = server.getWorld(World.NETHER);
        if (arena == null) {
            throw new GameTestException("missing second world for the Wraith settings test");
        }
        // Wathe requires a player command source and rejects FakePlayer. / Wathe 要求玩家执行且不接受 FakePlayer。
        ServerPlayerEntity player = new ServerPlayerEntity(server, lobby,
                new GameProfile(UUID.randomUUID(), "GhostProbe"), SyncedClientOptions.createDefault());
        ServerCommandSource admin = server.getCommandSource().withEntity(player).withLevel(4).withSilent();
        var dispatcher = server.getCommandManager().getDispatcher();
        WitchWorldComponent settings = WitchWorldComponent.KEY.get(lobby);
        WraithSettings before = settings.getWraithSettings();
        WraithRoundComponent round = WraithRoundComponent.KEY.get(arena);
        NbtCompound roundBefore = new NbtCompound();
        round.writeToNbt(roundBefore, server.getRegistryManager());
        try {
            context.assertTrue(dispatcher.execute("sparkdlc ghostChance 0", admin) == 1
                    && settings.getWraithSettings().chance() == 0, "lobby did not save ghostChance 0");
            WraithConversion.beginRound(arena, 20);
            WraithRoundSettingsSnapshot first = round.getSettingsSnapshot();
            int chance = first.chance();
            context.assertTrue(chance == 0 && !WraithRules.passesChance(0.0D, chance),
                    "lobby set ghostChance 0 but the match rolled at " + chance + "%");

            ServerCommandSource inMatch = admin.withWorld(arena);
            dispatcher.execute("sparkdlc ghostChance 100", inMatch);
            dispatcher.execute("sparkdlc ghostMinRequirement 12", inMatch);
            dispatcher.execute("wathe gameSettings set roleDividend ghost 4", inMatch);
            context.assertTrue(settings.getWraithSettings().equals(new WraithSettings(100, 12, 4)),
                    "commands in a match did not update the lobby settings");
            context.assertTrue(first.equals(round.getSettingsSnapshot()), "changed the running match");
            WraithConversion.beginRound(arena, 20);
            context.assertTrue(round.getSettingsSnapshot().equals(new WraithRoundSettingsSnapshot(20, 100, 12, 4))
                    && round.getCap() == 5, "next match used " + round.getSettingsSnapshot());
        } finally {
            settings.setWraithChance(before.chance());
            settings.setWraithMinimum(before.minimum());
            settings.setWraithDividend(before.dividend());
            round.readFromNbt(roundBefore, server.getRegistryManager());
        }
        context.complete();
    }

    /**
     * A trait, skill or role id typed in a former namespace gives the same result as the current id; an unknown old
     * id is reported, not guessed; suggestions offer current ids only.
     * 以旧命名空间输入的词条、技能或职业 id 与当前 id 结果相同；未知的旧 id 会报错而不是被猜测；补全只提供当前 id。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void typedOldIdsResolveToCurrentIds(TestContext context) throws CommandSyntaxException {
        ServerWorld world = context.getWorld();
        MinecraftServer server = world.getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        ServerCommandSource source = server.getCommandSource();

        int traits = 0;
        for (Map.Entry<String, String> trait : LegacyIds.renamed("trait").entrySet()) {
            Identifier current = Identifier.of(trait.getValue());
            if (TraitRegistry.contains(current)) {
                expectResolved(LegacyCommandIds.trait(Identifier.of(trait.getKey())), current);
                traits++;
            }
        }
        int skills = 0;
        for (Map.Entry<String, String> skill : LegacyIds.renamed("skill").entrySet()) {
            Identifier current = Identifier.of(skill.getValue());
            if (WitchSkillRegistry.get(current) != null) {
                expectResolved(LegacyCommandIds.skill(Identifier.of(skill.getKey())), current);
                skills++;
            }
        }
        if (traits < 40 || skills < 15) {
            throw new GameTestException("expected the traits and skills that existed before the rename, found "
                    + traits + " traits and " + skills + " skills with an old id");
        }

        // Saved state: the trait toggle stores the id it was given. / 持久化状态：词条开关保存的是传入的 id。
        Identifier anxiety = Identifier.of("sparkdlc", "anxiety");
        TraitWorldComponent worldTraits = TraitWorldComponent.KEY.get(world);
        boolean enabledBefore = worldTraits.isTraitEnabled(anxiety);
        try {
            run(world, "sparkdlc disableTrait sparktraits:anxiety");
            if (worldTraits.isTraitEnabled(anxiety)) {
                throw new GameTestException("sparkdlc disableTrait sparktraits:anxiety did not disable " + anxiety);
            }
            run(world, "sparkdlc enableTrait sparktraits:anxiety");
            if (!worldTraits.isTraitEnabled(anxiety)) {
                throw new GameTestException("sparkdlc enableTrait sparktraits:anxiety did not enable " + anxiety);
            }
            run(world, "sparkdlc disableTrait anxiety");
            if (worldTraits.isTraitEnabled(anxiety)) {
                throw new GameTestException("sparkdlc disableTrait anxiety did not disable " + anxiety);
            }
        } finally {
            worldTraits.setTraitEnabled(anxiety, enabledBefore);
        }

        // With nobody online a command whose id resolved stops at the player selector; an unknown id stops earlier.
        // 没有玩家在线时，id 解析成功的命令会停在玩家选择器；未知 id 则更早失败。
        for (String command : List.of(
                "sparkdlc addTrait sparktraits:anxiety @a",
                "sparkdlc removeTrait sparktraits:anxiety @a",
                "sparkdlc removeTrait sparkdlc:anxiety @a",
                "sparkdlc forceAbility sparkwitch:bell_echo @a",
                "sparkdlc forceAbility bell_echo @a",
                "sparkdlc forcePromotion sparkwitch:curser @a",
                "sparkdlc forcePromotion sparkwitch:wind_spirit @a",
                "sparkdlc forcePromotion sparkdlc:vendetta @a",
                "sparkdlc forceAccompliceRole sparkwitch:accomplice @a",
                "sparkdlc forceAccompliceRole accomplice @a")) {
            CommandSyntaxException failure = failureOf(dispatcher, command, source);
            if (failure == null || failure.getType() != EntityArgumentType.PLAYER_NOT_FOUND_EXCEPTION) {
                throw new GameTestException("'" + command + "' should resolve its id and stop at the empty player"
                        + " selector, but: " + (failure == null ? "it ran" : failure.getMessage()));
            }
        }
        for (String command : List.of(
                "sparkdlc addTrait sparktraits:no_such_trait @a",
                "sparkdlc addTrait sparktraits:wraith @a",
                "sparkdlc enableTrait sparkwitch:anxiety",
                "sparkdlc forceAbility sparktraits:bell_echo @a",
                "sparkdlc forcePromotion sparkwitch:no_such_role @a",
                "sparkdlc forceAccompliceRole sparktraits:accomplice @a")) {
            CommandSyntaxException failure = failureOf(dispatcher, command, source);
            if (failure == null || failure.getType() == EntityArgumentType.PLAYER_NOT_FOUND_EXCEPTION) {
                throw new GameTestException("'" + command + "' names no current id and must be rejected as unknown");
            }
        }

        for (String command : List.of("sparkdlc enableTrait ", "sparkdlc addTrait ", "sparkdlc forceAbility ",
                "sparkdlc forcePromotion ", "sparkdlc forceAccompliceRole ", "sparkdlc addTask ")) {
            List<String> suggestions = suggestions(dispatcher, command, source);
            if (suggestions.isEmpty()) {
                throw new GameTestException("'" + command + "' offers no suggestions");
            }
            for (String suggestion : suggestions) {
                int colon = suggestion.indexOf(':');
                if (colon > 0 && LegacyIds.isLegacyNamespace(suggestion.substring(0, colon))) {
                    throw new GameTestException("'" + command + "' suggests the old id " + suggestion);
                }
            }
        }
        context.complete();
    }

    /**
     * Every sample input parses through the real dispatcher: the pinned tree shape accepts exactly the inputs the
     * pin list promises, selector arguments included. Nothing is executed, so no player has to be online.
     * 每条示例输入都能通过真实的分发器解析：固定的树形恰好接受 pin 列表承诺的输入，包括选择器参数。
     * 这里不执行任何命令，因此无需玩家在线。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePinnedSampleInputsParse(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        CommandDispatcher<ServerCommandSource> dispatcher = server.getCommandManager().getDispatcher();
        ServerCommandSource source = server.getCommandSource();
        for (String input : SAMPLE_INPUTS) {
            ParseResults<ServerCommandSource> parse = dispatcher.parse(input, source);
            if (parse.getContext().getCommand() == null || !parse.getExceptions().isEmpty()
                    || parse.getReader().canRead()) {
                throw new GameTestException("'" + input + "' does not parse fully: exceptions "
                        + parse.getExceptions() + ", remainder '"
                        + parse.getReader().getString().substring(parse.getReader().getCursor()) + "'");
            }
        }
        context.complete();
    }

    /**
     * The map editor entry {@code /sparkdlc map edit} asks the administrator node with its legacy fallback chain,
     * like every other administrator command: an operator passes, a plain user is refused, and a permission
     * provider's answer on the current or the former node decides in between. The bare {@code map} literal only
     * groups (it asks whether any child is usable), so the check targets the executable {@code edit} leaf.
     * 地图编辑器入口 {@code /sparkdlc map edit} 与其他管理员命令一样，要求管理员节点及其旧名回退链：
     * 管理员通过，普通用户被拒绝，权限提供者对当前或旧节点的回答决定中间情形。裸 {@code map} 字面量只用于分组
     * （它询问是否有可用的子节点），因此检查针对可执行的 {@code edit} 叶子。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMapEditEntryIsAdminGuarded(TestContext context) {
        ServerWorld world = context.getWorld();
        CommandNode<ServerCommandSource> sparkdlc = world.getServer().getCommandManager().getDispatcher()
                .getRoot().getChild("sparkdlc");
        CommandNode<ServerCommandSource> edit = child(child(sparkdlc, "map"), "edit");
        if (edit == null) {
            throw new GameTestException("missing /sparkdlc map edit");
        }
        if (edit.getCommand() == null) {
            throw new GameTestException("/sparkdlc map edit has no executor");
        }
        registerProvider();
        String node = "sparkdlc.command.admin";
        String formerNode = LegacyPermissions.legacyNodes(node).getFirst();
        Check check = new Check("map edit", level -> edit.canUse(probe(world, level)));
        try {
            expect(check, 0, false, "no provider answer, not an operator");
            expect(check, 2, true, "no provider answer, operator");
            PROVIDER_ANSWERS.put(formerNode, TriState.TRUE);
            expect(check, 0, true, "former node " + formerNode + " granted");
            PROVIDER_ANSWERS.put(formerNode, TriState.FALSE);
            expect(check, 4, false, "former node " + formerNode + " denied to an operator");
            PROVIDER_ANSWERS.put(node, TriState.TRUE);
            expect(check, 0, true, "current node granted, former node denied");
            PROVIDER_ANSWERS.put(node, TriState.FALSE);
            PROVIDER_ANSWERS.put(formerNode, TriState.TRUE);
            expect(check, 4, false, "current node denied, former node granted");
        } finally {
            PROVIDER_ANSWERS.clear();
        }
        context.complete();
    }

    /**
     * The old path of a moved subcommand is usable exactly where its current path is. Its literal sits under
     * another parent than the current node, so the requirement object of that node would not do (the current
     * {@code attackers} literal has none of its own: the administrator requirement is on {@code demolition}); the
     * old literal asks every node of the current path instead. For every spelling of the old path, at every op
     * level and whatever a permission provider answers on the administrator node or its former name: the node is
     * usable exactly when every node of the current path is, and an input parses exactly when its current spelling
     * does. Every moved subcommand is an administrator tool, so a plain player is refused and an explicit deny
     * stops an operator.
     * 已移动子命令的旧路径恰好在其当前路径可用的地方可用。它的字面量所在的父节点与当前节点的父节点不同，因此不能只带当前节点的
     * 权限要求对象（当前的 {@code attackers} 字面量自身没有权限要求：管理员要求在 {@code demolition} 上）；旧字面量询问的是当前路径上的
     * 每个节点。对旧路径的每种写法、每个 OP 等级，以及权限提供者对管理员节点或其旧名字的任何回答：该节点恰好在当前路径的每个节点
     * 都可用时可用，一条输入恰好在其当前写法能解析时能解析。已移动的子命令都是管理工具，因此普通玩家被拒绝，明确的拒绝也能
     * 拦住管理员。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMovedSubcommandIsUsableWhereItsCurrentPathIs(TestContext context) {
        ServerWorld world = context.getWorld();
        CommandDispatcher<ServerCommandSource> dispatcher = world.getServer().getCommandManager().getDispatcher();
        String node = "sparkdlc.command.admin";
        String formerNode = LegacyPermissions.legacyNodes(node).getFirst();
        List<Map<String, TriState>> providerAnswers = List.of(Map.of(), Map.of(node, TriState.TRUE),
                Map.of(node, TriState.FALSE), Map.of(formerNode, TriState.TRUE), Map.of(formerNode, TriState.FALSE));
        Map<String, String> movedSpellings = movedSpellings(oldNamesOf(LegacyCommandAliases.names()));
        registerProvider();
        try {
            for (Map.Entry<String, String> moved : movedSpellings.entrySet()) {
                List<String> currentPath = List.of(moved.getValue().split(" "));
                CommandNode<ServerCommandSource> old = dispatcher.findNode(List.of(moved.getKey().split(" ")));
                if (old == null || dispatcher.findNode(currentPath) == null) {
                    throw new GameTestException("missing command " + (old == null ? moved.getKey() : moved.getValue()));
                }
                List<String> inputs = new ArrayList<>();
                for (String input : SAMPLE_INPUTS) {
                    if (isUnder(input, moved.getValue())) {
                        inputs.add(input);
                    }
                }
                if (inputs.isEmpty()) {
                    throw new GameTestException("no sample input for " + moved.getValue());
                }
                for (Map<String, TriState> answers : providerAnswers) {
                    PROVIDER_ANSWERS.clear();
                    PROVIDER_ANSWERS.putAll(answers);
                    for (int level : new int[]{0, 2, 4}) {
                        ServerCommandSource source = probe(world, level);
                        String situation = " at op level " + level + " with the provider answering " + answers;
                        boolean currentUsable = true;
                        for (int length = 1; length <= currentPath.size(); length++) {
                            currentUsable &= dispatcher.findNode(currentPath.subList(0, length)).canUse(source);
                        }
                        if (old.canUse(source) != currentUsable) {
                            throw new GameTestException(moved.getKey() + " is " + (currentUsable ? "refused" : "usable")
                                    + " although " + moved.getValue() + " is " + (currentUsable ? "usable" : "refused")
                                    + situation);
                        }
                        for (String input : inputs) {
                            String oldInput = moved.getKey() + input.substring(moved.getValue().length());
                            if (parses(dispatcher, oldInput, source) != parses(dispatcher, input, source)) {
                                throw new GameTestException("'" + oldInput + "' and '" + input
                                        + "' are not usable alike" + situation);
                            }
                        }
                    }
                }
                PROVIDER_ANSWERS.clear();
                Check check = new Check(moved.getKey(), level -> old.canUse(probe(world, level)));
                expect(check, 0, false, "no provider answer, not an operator");
                expect(check, 2, true, "no provider answer, operator");
                PROVIDER_ANSWERS.put(node, TriState.FALSE);
                expect(check, 4, false, "administrator node denied to an operator");
                PROVIDER_ANSWERS.put(node, TriState.TRUE);
                expect(check, 0, true, "administrator node granted");
                for (String input : inputs) {
                    String oldInput = moved.getKey() + input.substring(moved.getValue().length());
                    PROVIDER_ANSWERS.clear();
                    if (parses(dispatcher, oldInput, probe(world, 0))
                            || !parses(dispatcher, oldInput, probe(world, 2))) {
                        throw new GameTestException("'" + oldInput + "' must be refused to a plain player and usable"
                                + " by an operator");
                    }
                }
            }
        } finally {
            PROVIDER_ANSWERS.clear();
        }
        context.complete();
    }

    /**
     * A permission provider is simulated through fabric-permissions-api's own event. For every renamed node, on the
     * subcommand that asks it: the current node decides when set, otherwise the former node, otherwise the op
     * level; an explicit deny on the former node also stops an operator. Commands that never had a node still
     * ignore every provider.
     * 通过 fabric-permissions-api 自身的事件模拟权限提供者。对每个改名的节点、在询问它的子命令上：当前节点已设置时由它决定，
     * 否则由旧节点决定，再否则由 OP 等级决定；旧节点上的明确拒绝同样能拦住管理员。从来没有节点的命令仍然不理会任何权限提供者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void formerPermissionNodesAreStillHonoured(TestContext context) {
        ServerWorld world = context.getWorld();
        CommandDispatcher<ServerCommandSource> dispatcher = world.getServer().getCommandManager().getDispatcher();
        CommandNode<ServerCommandSource> sparkdlc = dispatcher.getRoot().getChild("sparkdlc");
        if (sparkdlc == null) {
            throw new GameTestException("the /sparkdlc root is missing");
        }
        registerProvider();
        Set<String> renamedNodes = new TreeSet<>(LegacyIds.renamed("permission").values());
        Set<String> pinnedNodes = new TreeSet<>(NODE_COMMANDS.keySet());
        pinnedNodes.add(ITEM_NODE);
        if (!renamedNodes.equals(pinnedNodes)) {
            throw new GameTestException("the permission rows of legacy-ids.tsv changed: " + renamedNodes);
        }
        try {
            for (String node : renamedNodes) {
                List<String> formerNodes = LegacyPermissions.legacyNodes(node);
                if (formerNodes.size() != 1) {
                    throw new GameTestException(node + " should have one former name, has " + formerNodes);
                }
                String formerNode = formerNodes.getFirst();
                List<Check> checks = new ArrayList<>();
                checks.add(new Check(node, level -> LegacyPermissions.check(probe(world, level), node, 2)));
                for (String command : NODE_COMMANDS.getOrDefault(node, List.of())) {
                    CommandNode<ServerCommandSource> subcommand = sparkdlc.getChild(command);
                    if (subcommand == null) {
                        throw new GameTestException("missing /sparkdlc " + command);
                    }
                    checks.add(new Check(command, level -> subcommand.canUse(probe(world, level))));
                }
                for (Check check : checks) {
                    expect(check, 0, false, "no provider answer, not an operator");
                    expect(check, 2, true, "no provider answer, operator");
                    PROVIDER_ANSWERS.put(formerNode, TriState.TRUE);
                    expect(check, 0, true, "former node " + formerNode + " granted");
                    PROVIDER_ANSWERS.put(formerNode, TriState.FALSE);
                    expect(check, 4, false, "former node " + formerNode + " denied to an operator");
                    PROVIDER_ANSWERS.put(node, TriState.TRUE);
                    expect(check, 0, true, "current node granted, former node denied");
                    PROVIDER_ANSWERS.put(node, TriState.FALSE);
                    PROVIDER_ANSWERS.put(formerNode, TriState.TRUE);
                    expect(check, 4, false, "current node denied, former node granted");
                    PROVIDER_ANSWERS.clear();
                }
            }
            for (String command : COMMANDS_WITHOUT_A_NODE) {
                CommandNode<ServerCommandSource> subcommand = sparkdlc.getChild(command);
                if (subcommand == null) {
                    throw new GameTestException("missing /sparkdlc " + command);
                }
                Check check = new Check(command, level -> subcommand.canUse(probe(world, level)));
                providerDefault = TriState.TRUE;
                expect(check, 0, false, "a provider that grants everything, not an operator");
                providerDefault = TriState.FALSE;
                expect(check, 2, true, "a provider that denies everything, operator");
                providerDefault = TriState.DEFAULT;
            }
        } finally {
            PROVIDER_ANSWERS.clear();
            providerDefault = TriState.DEFAULT;
        }
        context.complete();
    }

    private record Check(String what, IntPredicate allowedAtLevel) {
    }

    private static void expect(Check check, int level, boolean allowed, String situation) {
        if (check.allowedAtLevel().test(level) != allowed) {
            throw new GameTestException(check.what() + " must be " + (allowed ? "allowed" : "refused") + " at op level "
                    + level + ": " + situation);
        }
    }

    private static void registerProvider() {
        if (!providerRegistered) {
            providerRegistered = true;
            PermissionCheckEvent.EVENT.register((source, permission) ->
                    source instanceof ServerCommandSource server && PROBE_NAME.equals(server.getName())
                            ? PROVIDER_ANSWERS.getOrDefault(permission, providerDefault)
                            : TriState.DEFAULT);
        }
    }

    private static ServerCommandSource probe(ServerWorld world, int level) {
        return source(world, level, PROBE_NAME, new ArrayList<>());
    }

    /** A command source that records what it is told instead of broadcasting it. / 记录收到的消息而不广播的命令源。 */
    private static ServerCommandSource source(ServerWorld world, int level, String name, List<String> answers) {
        CommandOutput output = new CommandOutput() {
            @Override
            public void sendMessage(Text message) {
                answers.add(message.getString());
            }

            @Override
            public boolean shouldReceiveFeedback() {
                return true;
            }

            @Override
            public boolean shouldTrackOutput() {
                return true;
            }

            @Override
            public boolean shouldBroadcastConsoleToOps() {
                return false;
            }
        };
        return new ServerCommandSource(output, Vec3d.ZERO, Vec2f.ZERO, world, level, name, Text.literal(name),
                world.getServer(), null);
    }

    /** Runs a command the way the server does and returns everything it answered. / 按服务器的方式执行命令，返回它的全部应答。 */
    private static List<String> run(ServerWorld world, String command) {
        List<String> answers = new ArrayList<>();
        world.getServer().getCommandManager()
                .executeWithPrefix(source(world, 4, "SparkDlcCommandTest", answers), command);
        return answers;
    }

    private static void expectSingleAnswer(ServerWorld world, String command) {
        List<String> answers = run(world, command);
        if (answers.size() != 1 || answers.getFirst().isBlank()) {
            throw new GameTestException("'" + command + "' answered " + answers);
        }
    }

    private static void expectResolved(Identifier resolved, Identifier current) {
        if (!current.equals(resolved)) {
            throw new GameTestException("an old id resolved to " + resolved + " instead of " + current);
        }
    }

    private static CommandNode<ServerCommandSource> child(CommandNode<ServerCommandSource> parent, String name) {
        return parent == null ? null : parent.getChild(name);
    }

    private static CommandSyntaxException failureOf(CommandDispatcher<ServerCommandSource> dispatcher, String command,
            ServerCommandSource source) {
        try {
            dispatcher.execute(command, source);
            return null;
        } catch (CommandSyntaxException failure) {
            return failure;
        }
    }

    private static List<String> suggestions(CommandDispatcher<ServerCommandSource> dispatcher, String input,
            ServerCommandSource source) {
        List<String> texts = new ArrayList<>();
        for (Suggestion suggestion : dispatcher.getCompletionSuggestions(dispatcher.parse(input, source)).join()
                .getList()) {
            texts.add(suggestion.getText());
        }
        return texts;
    }

    /** Element-wise identity: the very same node objects in the same order. / 逐个比较引用：同一批节点对象且顺序相同。 */
    private static boolean sameNodes(List<CommandNode<ServerCommandSource>> left,
            List<CommandNode<ServerCommandSource>> right) {
        if (left.size() != right.size()) {
            return false;
        }
        for (int index = 0; index < left.size(); index++) {
            if (left.get(index) != right.get(index)) {
                return false;
            }
        }
        return true;
    }

    private static String rootOf(String command) {
        int space = command.indexOf(' ');
        return space < 0 ? command : command.substring(0, space);
    }

    /** The command of an input: its first two literals ({@code "sparkdlc setMana"}). / 输入所属的命令：其前两个字面量。 */
    private static String pathOf(String input) {
        int first = input.indexOf(' ');
        if (first < 0) {
            return input;
        }
        int second = input.indexOf(' ', first + 1);
        return second < 0 ? input : input.substring(0, second);
    }

    /** Current command to its old root literals, in alias order. / 当前命令到它的旧根字面量，按别名顺序。 */
    private static Map<String, List<String>> oldNamesOf(Map<String, String> spellings) {
        Map<String, List<String>> oldNamesOf = new LinkedHashMap<>();
        spellings.forEach((old, current) -> oldNamesOf.computeIfAbsent(current, path -> new ArrayList<>()).add(old));
        return oldNamesOf;
    }

    /** Whether {@code command} is at {@code path} or below it. / {@code command} 是否位于 {@code path} 处或其下。 */
    private static boolean isUnder(String command, String path) {
        return command.equals(path) || command.startsWith(path + " ");
    }

    /** Whether {@code command} is spelt with the old path of a moved subcommand. / {@code command} 是否以已移动子命令的旧路径书写。 */
    private static boolean isMovedPath(String command) {
        for (String old : MOVED_PATHS.keySet()) {
            if (isUnder(command, old)) {
                return true;
            }
        }
        return false;
    }

    /**
     * The commands at or below {@code path}, spelt with {@code spelling} instead.
     * {@code path} 处及其下的命令，改用 {@code spelling} 书写。
     */
    private static List<String> respelt(List<String> commands, String path, String spelling) {
        List<String> respelt = new ArrayList<>();
        for (String command : commands) {
            if (isUnder(command, path)) {
                respelt.add(spelling + command.substring(path.length()));
            }
        }
        return respelt;
    }

    /**
     * The usages the old paths of the moved subcommands must offer: those of their current paths, respelt.
     * 已移动子命令的旧路径必须提供的用法：其当前路径的用法，改用旧路径书写。
     */
    private static List<String> movedUsages() {
        List<String> usages = new ArrayList<>();
        MOVED_PATHS.forEach((old, current) -> usages.addAll(respelt(CURRENT_COMMANDS, current, old)));
        return usages;
    }

    /**
     * Every spelling of the old path of each moved subcommand to its current path: the old path itself, then the
     * same path typed through each old root of the command it begins with ({@code sparkdlc teamFight attackers}
     * and {@code sparkdlc:teamFight attackers}).
     * 每条已移动子命令旧路径的每种写法到其当前路径：旧路径本身，然后是经由其开头那条命令的每个旧根节点输入的同一路径
     * （{@code sparkdlc teamFight attackers} 与 {@code sparkdlc:teamFight attackers}）。
     */
    private static Map<String, String> movedSpellings(Map<String, List<String>> oldNamesOf) {
        Map<String, String> spellings = new LinkedHashMap<>();
        MOVED_PATHS.forEach((old, current) -> {
            spellings.put(old, current);
            String command = pathOf(old);
            for (String oldRoot : oldNamesOf.getOrDefault(command, List.of())) {
                spellings.put(oldRoot + old.substring(command.length()), current);
            }
        });
        return spellings;
    }

    /**
     * An old spelling of a canonical input, and how many leading nodes of its parse and of the canonical parse
     * spell the command; the nodes after them must be the very same.
     * 规范输入的一种旧写法，以及它的解析与规范解析中各有多少个开头节点用于书写命令；其后的节点必须完全相同。
     */
    private record OldSpelling(String input, int ownNodes, int canonicalNodes) {
    }

    /**
     * Every old spelling of a canonical input: under each old root of its command, and, for a moved subcommand,
     * under each spelling of its old path.
     * 规范输入的每种旧写法：其命令的每个旧根节点之下，以及（对已移动的子命令）其旧路径的每种写法之下。
     */
    private static List<OldSpelling> oldSpellingsOf(String input, Map<String, List<String>> oldNamesOf) {
        List<OldSpelling> spellings = new ArrayList<>();
        String path = pathOf(input);
        for (String oldRoot : oldNamesOf.getOrDefault(path, List.of())) {
            spellings.add(new OldSpelling(oldRoot + input.substring(path.length()), 1, 2));
        }
        movedSpellings(oldNamesOf).forEach((old, current) -> {
            if (isUnder(input, current)) {
                spellings.add(new OldSpelling(old + input.substring(current.length()), old.split(" ").length,
                        current.split(" ").length));
            }
        });
        return spellings;
    }

    private static Map<String, String> oldNames(String... oldNames) {
        Map<String, String> names = new LinkedHashMap<>();
        for (String oldName : oldNames) {
            names.put(oldName, "sparkdlc " + oldName.substring(oldName.indexOf(':') + 1));
        }
        return names;
    }

    private static Map<String, String> movedPaths() {
        Map<String, String> paths = new LinkedHashMap<>();
        paths.put("sparkdlc teamFight attackers", "sparkdlc demolition attackers");
        for (String phase : List.of("surface", "underworld")) {
            for (String side : List.of("operators", "souls")) {
                paths.put("sparkdlc rainVillage spawnPoint " + phase + " " + side,
                        "sparkdlc rainVillage spawnPoint " + side);
            }
        }
        return paths;
    }

    private static Map<String, String> retiredWrites() {
        Map<String, String> writes = new LinkedHashMap<>();
        writes.put("readyArea", "0 0 0 1 1 1");
        writes.put("playAreaOffset", "1 2 3");
        writes.put("resetTemplateArea", "0 0 0 1 1 1");
        writes.put("resetPasteOffset", "1 2 3");
        return writes;
    }

    /** The map variables of every world, as saved. / 每个世界的地图变量（按保存形式）。 */
    private static Map<ServerWorld, NbtCompound> mapVariables(MinecraftServer server) {
        Map<ServerWorld, NbtCompound> variables = new HashMap<>();
        for (ServerWorld each : server.getWorlds()) {
            NbtCompound saved = new NbtCompound();
            MapVariablesWorldComponent.KEY.get(each).writeToNbt(saved, server.getRegistryManager());
            variables.put(each, saved);
        }
        return variables;
    }

    /**
     * Why Minecraft would drop a function made of {@code lines}, or null when it loads.
     * Minecraft 会丢弃由 {@code lines} 构成的函数的原因；能加载时为 null。
     */
    private static String functionFailure(CommandDispatcher<ServerCommandSource> dispatcher,
            ServerCommandSource functionSource, List<String> lines) {
        try {
            CommandFunction.create(Identifier.of("sparkdlc_gametest", "old_spellings"), dispatcher, functionSource,
                    lines);
            return null;
        } catch (IllegalArgumentException unparsed) {
            return String.valueOf(unparsed.getMessage());
        }
    }

    /**
     * Whether all of {@code input} is an executable command for {@code source}.
     * 对 {@code source} 而言，{@code input} 整体是否为一条可执行的命令。
     */
    private static boolean parses(CommandDispatcher<ServerCommandSource> dispatcher, String input,
            ServerCommandSource source) {
        ParseResults<ServerCommandSource> parse = dispatcher.parse(input, source);
        return parse.getContext().getCommand() != null && parse.getExceptions().isEmpty()
                && !parse.getReader().canRead();
    }

    /** Parses {@code input} and insists that all of it is an executable command. / 解析 {@code input}，并要求其整体是一条可执行的命令。 */
    private static ParseResults<ServerCommandSource> parseFully(CommandDispatcher<ServerCommandSource> dispatcher,
            String input, ServerCommandSource source) {
        ParseResults<ServerCommandSource> parse = dispatcher.parse(input, source);
        if (parse.getContext().getCommand() == null || !parse.getExceptions().isEmpty()
                || parse.getReader().canRead()) {
            throw new GameTestException("'" + input + "' does not parse fully: exceptions "
                    + parse.getExceptions() + ", remainder '"
                    + parse.getReader().getString().substring(parse.getReader().getCursor()) + "'");
        }
        return parse;
    }

    /** The nodes of a parse, in input order. / 一次解析经过的节点，按输入顺序。 */
    private static List<CommandNode<ServerCommandSource>> nodes(ParseResults<ServerCommandSource> parse) {
        List<CommandNode<ServerCommandSource>> nodes = new ArrayList<>();
        parse.getContext().getNodes().forEach(node -> nodes.add(node.getNode()));
        return nodes;
    }

    /** Every spelling answers once, and all of them the same. / 每种写法都恰好应答一次，并且应答相同。 */
    private static void expectSameSingleAnswer(ServerWorld world, String current, String... oldSpellings) {
        List<String> expected = run(world, current);
        if (expected.size() != 1 || expected.getFirst().isBlank()) {
            throw new GameTestException("'" + current + "' answered " + expected);
        }
        for (String old : oldSpellings) {
            List<String> answers = run(world, old);
            if (!expected.equals(answers)) {
                throw new GameTestException("'" + old + "' answered " + answers + " but '" + current + "' answered "
                        + expected);
            }
        }
    }
}
