package dev.caecorthus.sparkdlc.role.neutral.furandoru;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.FactionInstinctPolicy;
import dev.caecorthus.sparkdlc.faction.vision.FactionInstinctRules;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.crowbar.CrowbarRules;
import dev.caecorthus.sparkdlc.item.crowbar.DestructionCrowbarItem;
import dev.caecorthus.sparkdlc.item.gun.DestructionDerringer;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.knight.duel.KnightDuelSeal;
import dev.caecorthus.sparkdlc.sound.EventSoundGroup;
import dev.caecorthus.sparkdlc.sound.EventSoundVolumeRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandFinalMomentService;
import dev.caecorthus.sparkdlc.trait.civilian.laststand.LastStandTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.CanSeeMoney;
import dev.doctor4t.wathe.api.event.CheckWinCondition;
import dev.doctor4t.wathe.api.event.DoorInteraction;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.block.SmallDoorBlock;
import dev.doctor4t.wathe.block.VentHatchBlock;
import dev.doctor4t.wathe.block_entity.DoorBlockEntity;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheBlocks;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.item.CrowbarItem;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Devil's Sister (恶魔之妹, owner 2026-12-09) on real server players in a faked running round: the role and its
 * pure rules, her win (alone, at the clock's end, several sisters) and every win she blocks, passive 2 (once; not with
 * two sides or only neutrals left), both counted by the round and never by the game mode (a living player held in
 * spectator mode still counts), her coins, her shop, the starter Destruction Crowbar, her sight, and the crowbar
 * itself used by players of other roles (items are never bound to a role) on a room door, a vent hatch and a window,
 * with its own 10 s while Wathe's crowbar keeps its 30 s. Last Stand's Final Moment comes before all of her rules
 * (owner 2026-12-09): it starts beside her, decides alone while one of its Loose Ends lives, its clock's end is her
 * clock's end, and her passive 2 waits for it.
 * 恶魔之妹（所有者 2026-12-09），在伪造的进行中对局里对真实服务端玩家测试：职业及其纯规则、她的胜利（独自、倒计时结束、多名恶魔之妹）
 * 与她阻断的每种胜利、被动 2（只一次；剩两方或只剩中立时不触发），二者都只看对局、不看游戏模式（被留在旁观模式的存活玩家照样计入），
 * 金币、商店、开局的破坏撬棍、视野，以及由其他职业的玩家使用破坏撬棍（物品永不绑定身份）撬房门、通风口与窗户：它有自己的 10 秒，而
 * Wathe 撬棍保持 30 秒。背水一战的终局时刻先于她的一切规则（所有者 2026-12-09）：它照样在她身边开始，其亡命徒存活期间由它独自裁定，
 * 它的倒计时结束就是她的倒计时结束，她的被动 2 要等它。
 */
public final class FurandoruGameTest implements FabricGameTest {
    /**
     * Its own batch, so these tests do not change the layout of the default batches.
     * 独立批次，使这些测试不改变默认批次的布局。
     */
    private static final String BATCH = "furandoru";

    private static final int QUIET = 2 | 16;

    // ---- Registration and pure rules / 注册与纯规则 ----

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theRoleAndItsCrowbarAreRegistered(TestContext context) {
        Role role = SparkDlcRoles.furandoru();
        check(FurandoruRules.ROLE_ID.equals(role.identifier()) && FurandoruRules.isFurandoru(role),
                "the role is sparkdlc:furandoru");
        check(role.isNeutral() && !role.canUseKiller() && role.canSeeTime(), "a neutral who sees the round clock");
        check((role.color() & 0xFFFFFF) == FurandoruRules.ROLE_COLOR, "the StarRailExpress colour");

        Item crowbar = SparkDlcItems.destructionCrowbar();
        check(SparkDlcItems.DESTRUCTION_CROWBAR_ID.equals(Registries.ITEM.getId(crowbar))
                && "sparkdlc:destruction_crowbar".equals(Registries.ITEM.getId(crowbar).toString()),
                "the item is sparkdlc:destruction_crowbar");
        check(crowbar instanceof CrowbarItem && crowbar instanceof DestructionCrowbarItem,
                "it is a Wathe CrowbarItem of its own class");
        check(crowbar.getMaxCount() == 1, "one per stack");
        check(CrowbarRules.isCrowbar(crowbar) && CrowbarRules.isCrowbar(WatheItems.CROWBAR)
                && !CrowbarRules.isCrowbar(WatheItems.LOCKPICK) && !CrowbarRules.isCrowbar(ItemStack.EMPTY),
                "both crowbars are crowbars, nothing else is");
        check(CrowbarRules.cooldownTicks(crowbar) == 200 && CrowbarRules.DESTRUCTION_COOLDOWN_TICKS == 200
                && FurandoruRules.CROWBAR_COOLDOWN_TICKS == 200, "its base cooldown is 10 s");
        check(CrowbarRules.cooldownTicks(WatheItems.CROWBAR) == CrowbarRules.COOLDOWN_TICKS
                && CrowbarRules.COOLDOWN_TICKS == 600, "Wathe's crowbar keeps the mod's 30 s");
        check(ForcedCooldowns.itemNominalTicks(crowbar).orElse(-1) == 200, "its nominal cooldown is 10 s");
        check(ForcedCooldowns.itemNominalTicks(WatheItems.CROWBAR).orElse(-1) == 600,
                "Wathe's crowbar keeps its nominal 30 s");
        check(Integer.valueOf(200).equals(GameConstants.ITEM_COOLDOWNS.get(crowbar)),
                "Wathe's cooldown table has its row (CrowbarItem.useOnBlock reads it)");
        check(Integer.valueOf(200).equals(GameConstants.ITEM_COOLDOWNS.get(WatheItems.CROWBAR)),
                "Wathe's own row is untouched");
        check(new ItemStack(crowbar).isIn(TagKey.of(RegistryKeys.ITEM, Identifier.of("sparkdlc", "shield_swap_cooldown"))),
                "it is in the shield swap cooldown tag, like Wathe's crowbar");
        check(KnightDuelSeal.whitelisted(crowbar) && KnightDuelSeal.whitelisted(WatheItems.CROWBAR),
                "a duelist keeps either crowbar");
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void thePureRules(TestContext context) {
        // Passive 2: exactly one side. / 被动 2：恰好一方。
        check(!FurandoruRules.lastStand(0) && FurandoruRules.lastStand(1) && !FurandoruRules.lastStand(2)
                && !FurandoruRules.lastStand(3), "passive 2 needs exactly one side left");
        Identifier witch = Identifier.of("sparkdlc", "some_third_faction");
        Identifier custom = Identifier.of("sparkdlc", "some_custom_faction");
        check(FactionIds.CIVILIAN.equals(FurandoruRules.side(FactionIds.CIVILIAN, false, FactionIds.CIVILIAN))
                && FactionIds.KILLER.equals(FurandoruRules.side(FactionIds.KILLER, false, FactionIds.CIVILIAN)),
                "civilians and killers are sides, by the effective faction");
        check(witch.equals(FurandoruRules.side(witch, true, null)), "a third faction is a side of its own");
        check(FurandoruRules.side(FactionIds.NEUTRAL, false, null) == null
                && FurandoruRules.side(FactionIds.NONE, false, FactionIds.CIVILIAN) == null
                && FurandoruRules.side(null, false, FactionIds.KILLER) == null, "neutrals and the faction-less are no side");
        check(FurandoruRules.side(custom, false, null) == null
                && FactionIds.KILLER.equals(FurandoruRules.side(custom, false, FactionIds.KILLER)),
                "a custom faction dealt in a Wathe bucket counts as that bucket");
        check(FurandoruRules.lastStandClock(6000) == 1800 && FurandoruRules.lastStandClock(1800) == 1800
                && FurandoruRules.lastStandClock(600) == 600, "the clock is cut to 90 s, never raised");
        check(FurandoruRules.LAST_STAND_GLOW_TICKS == 1200, "the glow lasts 60 s");

        // Her win. / 她的胜利。
        check(FurandoruRules.winVerdict(0, 3, false) == FurandoruRules.WinVerdict.SILENT
                && FurandoruRules.winVerdict(0, 0, true) == FurandoruRules.WinVerdict.SILENT, "no sister, no answer");
        check(FurandoruRules.winVerdict(1, 0, false) == FurandoruRules.WinVerdict.WIN, "alone she wins");
        check(FurandoruRules.winVerdict(1, 1, false) == FurandoruRules.WinVerdict.BLOCK, "with anyone else she blocks");
        check(FurandoruRules.winVerdict(2, 0, false) == FurandoruRules.WinVerdict.BLOCK,
                "two sisters alone are not 'the only living player'");
        check(FurandoruRules.winVerdict(1, 5, true) == FurandoruRules.WinVerdict.WIN
                && FurandoruRules.winVerdict(3, 5, true) == FurandoruRules.WinVerdict.WIN,
                "alive when the clock runs out, every sister wins");

        // Last Stand's Final Moment comes first (owner 2026-12-09). / 背水一战的终局时刻优先（所有者 2026-12-09）。
        check(FurandoruRules.finalMomentDecides(true, true), "a running Final Moment with a living Loose End decides");
        check(!FurandoruRules.finalMomentDecides(true, false) && !FurandoruRules.finalMomentDecides(false, true)
                && !FurandoruRules.finalMomentDecides(false, false),
                "not once its Loose Ends are dead, and never without a running Final Moment");
        check(FurandoruRules.clockRanOut(true, false, false) && FurandoruRules.clockRanOut(true, false, true)
                && FurandoruRules.clockRanOut(true, true, false) && FurandoruRules.clockRanOut(true, true, true),
                "Wathe's TIME is the clock running out, whatever else is true");
        check(FurandoruRules.clockRanOut(false, true, true), "a Final Moment at zero is the clock running out too");
        check(!FurandoruRules.clockRanOut(false, true, false), "a Final Moment with time left is not");
        check(!FurandoruRules.clockRanOut(false, false, true) && !FurandoruRules.clockRanOut(false, false, false),
                "outside a Final Moment only Wathe's TIME says so, even with the clock at zero");
        check(FurandoruRules.lastStandMayStart(false, false) && FurandoruRules.lastStandMayStart(false, true)
                        && FurandoruRules.lastStandMayStart(true, false) && !FurandoruRules.lastStandMayStart(true, true),
                "passive 2 waits only while a Final Moment runs and its Loose End lives");

        // Passive 3 and the instinct light. / 被动 3 与直觉亮度。
        check(FurandoruRules.hiddenFromKillerInstinct(FurandoruRules.INSTINCT_SAFE_CLOCK_TICKS)
                && !FurandoruRules.hiddenFromKillerInstinct(FurandoruRules.INSTINCT_SAFE_CLOCK_TICKS - 1),
                "hidden from the killers' instinct from six minutes up");
        Role sister = SparkDlcRoles.furandoru();
        check(FurandoruRules.usesKillerStyleInstinctLight(sister, true, true)
                && !FurandoruRules.usesKillerStyleInstinctLight(sister, false, true)
                && !FurandoruRules.usesKillerStyleInstinctLight(sister, true, false)
                && !FurandoruRules.usesKillerStyleInstinctLight(WatheRoles.CIVILIAN, true, true),
                "the instinct light: a living sister holding the key");
        check(FurandoruRules.KILL_BONUS_COINS == 25 && FurandoruRules.TASK_COINS == 50, "the coin numbers");
        // The owner's prices (2026-12-12: "刀50 德林加300"). / 所有者的价格（2026-12-12：“刀50 德林加300”）。
        check(FurandoruRules.KNIFE_PRICE == 50 && FurandoruRules.DERRINGER_PRICE == 300
                && FurandoruRules.BODY_BAG_PRICE == 100 && FurandoruRules.WIND_CHARGE_PRICE == 50, "the shop prices");
        context.complete();
    }

    /**
     * The clock music (owner 2026-12-12) is a registered sound event with a volume group of its own, by event id and
     * by file; the client plays it once the synced clock-cut flag is set (the client audit decodes the track).
     * 拨快时针音乐（所有者 2026-12-12）是已注册的声音事件，按事件 id 与按文件都有自己的音量分组；同步的拨快标记置位后由客户端播放
     * （客户端审计会解码该音轨）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theClockMusicIsRegisteredWithItsOwnVolumeGroup(TestContext context) {
        Identifier eventId = Identifier.of("sparkdlc", "ambient.furandoru_clock_music");
        check(eventId.equals(SparkDlcSounds.FURANDORU_CLOCK_MUSIC_ID), "the event id is sparkdlc:ambient.furandoru_clock_music");
        SoundEvent registered = Registries.SOUND_EVENT.get(eventId);
        check(registered != null && registered == SparkDlcSounds.FURANDORU_CLOCK_MUSIC, "the sound event is registered");
        check(EventSoundVolumeRules.groupFor(eventId, null) == EventSoundGroup.FURANDORU_CLOCK_MUSIC
                        && EventSoundVolumeRules.groupFor(null, Identifier.of("sparkdlc", "ambient/furandoru_clock_music"))
                        == EventSoundGroup.FURANDORU_CLOCK_MUSIC,
                "the event and its file belong to the clock music's volume group");
        check(EventSoundGroup.fromSerialized("furandoru_clock_music") == EventSoundGroup.FURANDORU_CLOCK_MUSIC
                        && EventSoundVolumeRules.groupFor(SparkDlcSounds.REMILIA_PSYCHO_MUSIC_ID, null)
                        == EventSoundGroup.REMILIA_PSYCHO_MUSIC,
                "saved as furandoru_clock_music; Remilia's music keeps its own group");
        context.complete();
    }

    // ---- Win / 胜利 ----

    /**
     * Through Wathe's real event: a living sister blocks the killers' and the passengers' win; when the clock runs
     * out she wins; alone with only a settlement-excluded Black Raven she wins; once dead she blocks nothing.
     * 经 Wathe 真实事件：存活的恶魔之妹阻断杀手与乘客的胜利；倒计时结束时她获胜；身边只剩结算排除的黑羽鸦时她独自获胜；死后不阻断
     * 任何胜利。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void sheWinsAloneOrAtTheClocksEndAndBlocksEveryOtherWin(TestContext context) {
        try (Table table = new Table(context, "win")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1));
            table.join("raven", SparkDlcRoles.blackRaven(), new BlockPos(7, 2, 1));
            table.begin();

            for (GameFunctions.WinStatus status : new GameFunctions.WinStatus[]{GameFunctions.WinStatus.KILLERS,
                    GameFunctions.WinStatus.PASSENGERS, GameFunctions.WinStatus.NONE}) {
                CheckWinCondition.WinResult blocked = CheckWinCondition.EVENT.invoker()
                        .checkWin(table.world, table.game, status);
                check(blocked != null && blocked.status() == GameFunctions.WinStatus.NONE,
                        "a living sister blocks " + status + ": " + blocked);
            }
            CheckWinCondition.WinResult time = CheckWinCondition.EVENT.invoker()
                    .checkWin(table.world, table.game, GameFunctions.WinStatus.TIME);
            check(time != null && time.status() == GameFunctions.WinStatus.NEUTRAL && time.winner() == sister,
                    "alive when the clock runs out, she wins: " + time);

            table.game.markPlayerDead(civilian.getUuid());
            CheckWinCondition.WinResult killersLeft = CheckWinCondition.EVENT.invoker()
                    .checkWin(table.world, table.game, GameFunctions.WinStatus.KILLERS);
            check(killersLeft != null && killersLeft.status() == GameFunctions.WinStatus.NONE,
                    "the killers who killed every civilian still do not win: " + killersLeft);

            table.game.markPlayerDead(killer.getUuid());
            CheckWinCondition.WinResult alone = CheckWinCondition.EVENT.invoker()
                    .checkWin(table.world, table.game, GameFunctions.WinStatus.NONE);
            check(alone != null && alone.status() == GameFunctions.WinStatus.NEUTRAL && alone.winner() == sister,
                    "the last counted player alive, she wins alone: " + alone);

            ((GameWorldComponentAccessor) table.game).sparkdlc$getDeadPlayers().remove(killer.getUuid());
            table.game.markPlayerDead(sister.getUuid());
            check(FurandoruWinService.checkWin(table.world, table.game, GameFunctions.WinStatus.KILLERS) == null
                    && FurandoruWinService.checkWin(table.world, table.game, GameFunctions.WinStatus.TIME) == null,
                    "a dead sister blocks nothing and wins nothing");
        }
        context.complete();
    }

    /**
     * Two living sisters: alone together they block (neither is the only living player); when the clock runs out
     * both win, one as the winner and the other as her co-winner; when one dies the other wins alone.
     * 两名存活的恶魔之妹：只剩她们两人时互相阻断（谁都不是唯一存活的玩家）；倒计时结束时两人都获胜，一人为胜者、另一人为共同胜者；
     * 其中一人死后另一人独自获胜。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void severalSistersAllWinAtTheClocksEnd(TestContext context) {
        try (Table table = new Table(context, "sisters")) {
            ServerPlayerEntity first = table.join("first", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity second = table.join("second", SparkDlcRoles.furandoru(), new BlockPos(3, 2, 1));
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1));
            table.begin();

            CheckWinCondition.WinResult time = FurandoruWinService.checkWin(table.world, table.game,
                    GameFunctions.WinStatus.TIME);
            check(time != null && time.status() == GameFunctions.WinStatus.NEUTRAL, "the clock's end is their win: " + time);
            List<ServerPlayerEntity> winners = new ArrayList<>();
            winners.add(time.winner());
            winners.addAll(time.coWinners());
            check(winners.size() == 2 && winners.contains(first) && winners.contains(second)
                    && !winners.contains(civilian), "both sisters win, nobody else: " + winners);

            table.game.markPlayerDead(civilian.getUuid());
            CheckWinCondition.WinResult together = FurandoruWinService.checkWin(table.world, table.game,
                    GameFunctions.WinStatus.NONE);
            check(together != null && together.status() == GameFunctions.WinStatus.NONE,
                    "two sisters left alone block each other: " + together);

            table.game.markPlayerDead(second.getUuid());
            CheckWinCondition.WinResult alone = FurandoruWinService.checkWin(table.world, table.game,
                    GameFunctions.WinStatus.NONE);
            check(alone != null && alone.status() == GameFunctions.WinStatus.NEUTRAL && alone.winner() == first
                    && alone.coWinners().isEmpty(), "the last sister wins alone: " + alone);
        }
        context.complete();
    }

    /**
     * Her win is counted by the round, never by the game mode: a player a Taotie swallowed or a Rift Gate holds is
     * alive in the round and in spectator mode. With only such a player left beside her she is not "alone": she blocks
     * every other win instead of winning at once, and still wins when the clock runs out. A sister who is held herself
     * is a living sister and still blocks. Once the held player really dies she wins alone.
     * 她的胜利只看对局、不看游戏模式：被饕餮吞下或被裂隙门留住的玩家在局中活着，却处于旁观模式。身边只剩这样一名玩家时她并不算
     * “独自一人”：她阻断其他一切胜利，而不是立刻获胜，倒计时结束时仍然获胜。自己被留住的恶魔之妹仍是存活的恶魔之妹，照样阻断。
     * 被留住的玩家真正死亡后，她才独自获胜。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aHeldPlayerInSpectatorModeKeepsHerFromWinningAlone(TestContext context) {
        try (Table table = new Table(context, "heldwin")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity held = table.join("held", WatheRoles.CIVILIAN, new BlockPos(3, 2, 1));
            table.begin();
            hold(table, held);

            for (GameFunctions.WinStatus status : new GameFunctions.WinStatus[]{GameFunctions.WinStatus.KILLERS,
                    GameFunctions.WinStatus.PASSENGERS, GameFunctions.WinStatus.NONE}) {
                CheckWinCondition.WinResult own = FurandoruWinService.checkWin(table.world, table.game, status);
                check(own != null && own.status() == GameFunctions.WinStatus.NONE && own.winner() == null,
                        "beside a held living player she blocks " + status + " instead of winning: " + own);
            }
            CheckWinCondition.WinResult event = CheckWinCondition.EVENT.invoker()
                    .checkWin(table.world, table.game, GameFunctions.WinStatus.NONE);
            check(event != null && event.status() == GameFunctions.WinStatus.NONE,
                    "Wathe's whole win check agrees: nobody wins yet: " + event);
            CheckWinCondition.WinResult time = FurandoruWinService.checkWin(table.world, table.game,
                    GameFunctions.WinStatus.TIME);
            check(time != null && time.status() == GameFunctions.WinStatus.NEUTRAL && time.winner() == sister,
                    "the clock's end is still her win: " + time);

            // A held sister is a living sister. / 被留住的恶魔之妹仍是存活的恶魔之妹。
            hold(table, sister);
            CheckWinCondition.WinResult bothHeld = FurandoruWinService.checkWin(table.world, table.game,
                    GameFunctions.WinStatus.KILLERS);
            check(bothHeld != null && bothHeld.status() == GameFunctions.WinStatus.NONE,
                    "a sister who is held herself still blocks: " + bothHeld);
            check(sister.changeGameMode(GameMode.SURVIVAL), "the sister is let out again");

            table.game.markPlayerDead(held.getUuid());
            CheckWinCondition.WinResult alone = FurandoruWinService.checkWin(table.world, table.game,
                    GameFunctions.WinStatus.NONE);
            check(alone != null && alone.status() == GameFunctions.WinStatus.NEUTRAL && alone.winner() == sister,
                    "once the held player is really dead she wins alone: " + alone);
        }
        context.complete();
    }

    // ---- Passive 2 / 被动 2 ----

    /**
     * With civilians and a killer alive nothing happens. When the killer dies, once: the clock is cut to 90 s, she
     * glows for 60 s, the round component is set and every player gets the line. A living neutral does not count.
     * It never happens a second time.
     * 平民与杀手都活着时什么也不发生。杀手死后，只一次：倒计时缩短为 90 秒，她发光 60 秒，回合组件被标记，每名玩家都收到那一行文字。
     * 存活的中立不计入。它绝不会发生第二次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theLastStandHappensOnceWhenOneSideIsLeft(TestContext context) {
        try (Table table = new Table(context, "stand")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1));
            table.join("civilian2", WatheRoles.CIVILIAN, new BlockPos(7, 2, 1));
            table.join("koko", SparkDlcRoles.koko(), new BlockPos(1, 2, 3));
            table.begin();
            FurandoruWorldComponent round = FurandoruWorldComponent.KEY.get(table.world);
            table.clock.setTime(6000);

            FurandoruLastStandService.tick(table.world);
            check(!round.lastStand() && table.clock.getTime() == 6000 && !sister.hasStatusEffect(StatusEffects.GLOWING),
                    "two sides left: nothing happens");

            table.game.markPlayerDead(killer.getUuid());
            FurandoruLastStandService.tick(table.world);
            check(round.lastStand(), "one side left: the round component is set");
            check(table.clock.getTime() == FurandoruRules.LAST_STAND_CLOCK_TICKS,
                    "the clock is cut to 90 s: " + table.clock.getTime());
            StatusEffectInstance glow = sister.getStatusEffect(StatusEffects.GLOWING);
            check(glow != null && glow.getDuration() == FurandoruRules.LAST_STAND_GLOW_TICKS,
                    "she glows for 60 s: " + glow);
            check(!civilian.hasStatusEffect(StatusEffects.GLOWING), "nobody else glows");
            for (ServerPlayerEntity player : table.players) {
                check(table.heard(player, FurandoruRules.LAST_STAND_MESSAGE_KEY) == 1,
                        player.getNameForScoreboard() + " gets the line once");
            }

            // Once a round. / 每局一次。
            table.clock.setTime(6000);
            sister.removeStatusEffect(StatusEffects.GLOWING);
            FurandoruLastStandService.tick(table.world);
            check(table.clock.getTime() == 6000 && !sister.hasStatusEffect(StatusEffects.GLOWING)
                    && table.heard(civilian, FurandoruRules.LAST_STAND_MESSAGE_KEY) == 1, "it never happens twice");
        }
        context.complete();
    }

    /**
     * Not with only neutrals left (Koko, a Murderous Witch), not without a living sister, and a clock already under
     * 90 s is not raised. A third faction is a side: with an Insider and a civilian alive nothing happens, with only
     * Jiahao's side (an Insider and a Sniper) it does.
     * 只剩中立（可可、杀意魔女）时不触发，没有存活的恶魔之妹时不触发，已经不足 90 秒的倒计时不会被调高。第三阵营算一方：内应与平民
     * 都活着时不触发，只剩嘉豪阵营（内应与狙击手）时触发。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theLastStandCountsSidesNotNeutrals(TestContext context) {
        try (Table table = new Table(context, "neutrals")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            table.join("koko", SparkDlcRoles.koko(), new BlockPos(3, 2, 1));
            table.join("witch", SparkDlcRoles.murderousWitch(), new BlockPos(5, 2, 1));
            table.begin();
            table.clock.setTime(6000);
            FurandoruLastStandService.tick(table.world);
            check(!FurandoruWorldComponent.KEY.get(table.world).lastStand() && table.clock.getTime() == 6000
                    && !sister.hasStatusEffect(StatusEffects.GLOWING), "only neutrals left: nothing happens");
        }
        try (Table table = new Table(context, "nosister")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(3, 2, 1));
            table.begin();
            table.game.markPlayerDead(sister.getUuid());
            table.clock.setTime(6000);
            FurandoruLastStandService.tick(table.world);
            check(!FurandoruWorldComponent.KEY.get(table.world).lastStand() && table.clock.getTime() == 6000,
                    "a dead sister triggers nothing");
        }
        try (Table table = new Table(context, "short")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            table.begin();
            table.clock.setTime(600);
            FurandoruLastStandService.tick(table.world);
            check(FurandoruWorldComponent.KEY.get(table.world).lastStand() && sister.hasStatusEffect(StatusEffects.GLOWING),
                    "only killers left: it happens");
            check(table.clock.getTime() == 600, "a clock under 90 s is not raised: " + table.clock.getTime());
        }
        try (Table table = new Table(context, "third")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            table.join("insider", SparkDlcRoles.insider(), new BlockPos(3, 2, 1));
            table.join("sniper", SparkDlcRoles.sniper(), new BlockPos(5, 2, 1));
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(7, 2, 1));
            table.begin();
            table.clock.setTime(6000);
            FurandoruLastStandService.tick(table.world);
            check(!FurandoruWorldComponent.KEY.get(table.world).lastStand() && table.clock.getTime() == 6000,
                    "Jiahao's side and a civilian: two sides, nothing happens");
            table.game.markPlayerDead(civilian.getUuid());
            FurandoruLastStandService.tick(table.world);
            check(FurandoruWorldComponent.KEY.get(table.world).lastStand() && table.clock.getTime() == 1800
                    && sister.hasStatusEffect(StatusEffects.GLOWING), "only Jiahao's side left: it happens");
        }
        context.complete();
    }

    /**
     * Passive 2 counts by the round, never by the game mode: a killer a Taotie swallowed or a Rift Gate holds is alive
     * in the round and in spectator mode, and is still a side. With a civilian alive too there are two sides: the
     * clock is not cut and she wins nothing. When the civilian dies the held killer's side is the one side left: it
     * happens, and she is still not alone.
     * 被动 2 只看对局、不看游戏模式：被饕餮吞下或被裂隙门留住的杀手在局中活着，却处于旁观模式，仍然算一方。平民也活着时就是两方：
     * 倒计时不缩短，她也不获胜。平民死后，场上只剩被留住的杀手这一方：被动触发，而她仍然不算独自一人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aHeldPlayerInSpectatorModeIsStillASide(TestContext context) {
        try (Table table = new Table(context, "held")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1));
            table.begin();
            FurandoruWorldComponent round = FurandoruWorldComponent.KEY.get(table.world);
            table.clock.setTime(6000);
            hold(table, killer);

            FurandoruLastStandService.tick(table.world);
            check(!round.lastStand() && table.clock.getTime() == 6000 && !sister.hasStatusEffect(StatusEffects.GLOWING)
                            && table.heard(civilian, FurandoruRules.LAST_STAND_MESSAGE_KEY) == 0,
                    "a civilian and a held killer are two sides: nothing happens, the clock stays "
                            + table.clock.getTime());
            for (GameFunctions.WinStatus status : new GameFunctions.WinStatus[]{GameFunctions.WinStatus.KILLERS,
                    GameFunctions.WinStatus.PASSENGERS, GameFunctions.WinStatus.NONE}) {
                CheckWinCondition.WinResult own = FurandoruWinService.checkWin(table.world, table.game, status);
                check(own != null && own.status() == GameFunctions.WinStatus.NONE && own.winner() == null,
                        "with both of them alive she blocks " + status + " and wins nothing: " + own);
            }

            // Only the held killer's side is left. / 只剩被留住的杀手这一方。
            table.game.markPlayerDead(civilian.getUuid());
            FurandoruLastStandService.tick(table.world);
            check(round.lastStand() && table.clock.getTime() == FurandoruRules.LAST_STAND_CLOCK_TICKS
                            && sister.hasStatusEffect(StatusEffects.GLOWING),
                    "the held killer's side is the one side left: it happens, the clock is " + table.clock.getTime());
            CheckWinCondition.WinResult notAlone = FurandoruWinService.checkWin(table.world, table.game,
                    GameFunctions.WinStatus.NONE);
            check(notAlone != null && notAlone.status() == GameFunctions.WinStatus.NONE,
                    "and she is not alone while the held killer lives: " + notAlone);
        }
        context.complete();
    }

    // ---- Last Stand's Final Moment comes first / 背水一战的终局时刻优先 ----

    /**
     * Owner 2026-12-09: "背水一战的最终时刻无论如何都是最高优先级". The Final Moment starts from a hook in Wathe's loop
     * ({@code LastStandFinalMomentService.triggerFinalMomentIfEligible}) before any win listener is asked, so her
     * listener, which blocks that very status, never keeps it from starting. For its decision she is an ordinary
     * player of another faction: alone against a civilian whose Last Stand has triggered she is the opponent it
     * needs, and an ordinary civilian alive keeps it from starting with her as without her.
     * 所有者 2026-12-09：“背水一战的最终时刻无论如何都是最高优先级”。终局时刻由 Wathe 循环中的钩子
     * （{@code LastStandFinalMomentService.triggerFinalMomentIfEligible}）在询问任何胜利监听器之前启动，因此她那个会阻断同一状态的
     * 监听器从不妨碍它开始。对它的判定而言，她只是另一个阵营的普通玩家：独自面对一名背水一战已触发的平民时，她就是它所需要的对手；
     * 还有普通平民存活时，有她没她都一样不会开始。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void aLivingSisterDoesNotKeepTheFinalMomentFromStarting(TestContext context) {
        try (Table table = new Table(context, "fmduo")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity stand = table.lastStand("stand", new BlockPos(3, 2, 1));
            table.begin();
            // Wathe's own status with a civilian and no killer alive. / 有平民、没有杀手存活时 Wathe 自己给出的状态。
            GameFunctions.WinStatus status = GameFunctions.WinStatus.PASSENGERS;
            check(blocks(FurandoruWinService.checkWin(table.world, table.game, status)),
                    "before the moment her own listener blocks " + status);
            check(!table.traits.isFinalMomentActive(), "no Final Moment runs yet");

            check(LastStandFinalMomentService.triggerFinalMomentIfEligible(table.world, table.game, status),
                    "a living sister against a Last Stand civilian: the Final Moment starts");
            table.checkFinalMoment(stand);
            check(!SparkTraitsApi.isFinalMomentLooseEnd(sister) && FurandoruRules.isFurandoru(table.game.getRole(sister))
                    && GameFunctions.isPlayerPlayingAndAlive(sister), "she stays a living sister and is no Loose End");
            check(!LastStandFinalMomentService.triggerFinalMomentIfEligible(table.world, table.game, status),
                    "a running moment does not start a second time");
        }
        try (Table table = new Table(context, "fmrule")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            ServerPlayerEntity ordinary = table.join("ordinary", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1));
            ServerPlayerEntity stand = table.lastStand("stand", new BlockPos(7, 2, 1));
            table.begin();
            check(!LastStandFinalMomentService.triggerFinalMomentIfEligible(table.world, table.game,
                    GameFunctions.WinStatus.NONE) && !table.traits.isFinalMomentActive(),
                    "an ordinary civilian alive: no Final Moment, with her as without her");

            table.game.markPlayerDead(ordinary.getUuid());
            table.startFinalMoment(GameFunctions.WinStatus.NONE, stand);
            check(!SparkTraitsApi.isFinalMomentLooseEnd(sister) && !SparkTraitsApi.isFinalMomentLooseEnd(killer),
                    "only the Last Stand civilian becomes its Loose End");
        }
        context.complete();
    }

    /**
     * While a Final Moment runs and its Loose End lives she answers nothing to a win check, whatever the status
     * (before: a block, and her win on {@code TIME}): the Final Moment's own rules decide. Through Wathe's real event
     * the killers and the passengers still do not win, now by the Final Moment's own block, and its hook in Wathe's
     * loop still holds the round's end back.
     * 终局时刻进行中且其亡命徒存活时，无论状态如何她都不对胜利判定作答（此前：阻断，{@code TIME} 时她获胜）：由终局时刻自己的规则
     * 裁定。经 Wathe 真实事件，杀手与乘客仍然不会获胜，只是现在由终局时刻自己阻断，它在 Wathe 循环中的钩子也照样拦住回合结束。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void whileTheFinalMomentsLooseEndLivesSheAnswersNothing(TestContext context) {
        try (Table table = new Table(context, "fmlive")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            ServerPlayerEntity stand = table.lastStand("stand", new BlockPos(5, 2, 1));
            table.begin();
            check(blocks(FurandoruWinService.checkWin(table.world, table.game, GameFunctions.WinStatus.KILLERS))
                    && winsAlone(FurandoruWinService.checkWin(table.world, table.game, GameFunctions.WinStatus.TIME),
                    sister), "without a Final Moment she blocks, and wins when the clock runs out");

            table.startFinalMoment(GameFunctions.WinStatus.NONE, stand);
            for (GameFunctions.WinStatus status : new GameFunctions.WinStatus[]{GameFunctions.WinStatus.KILLERS,
                    GameFunctions.WinStatus.PASSENGERS, GameFunctions.WinStatus.NONE, GameFunctions.WinStatus.TIME}) {
                CheckWinCondition.WinResult own = FurandoruWinService.checkWin(table.world, table.game, status);
                check(own == null, "while the Final Moment's Loose End lives she answers nothing to " + status + ": "
                        + own);
            }
            for (GameFunctions.WinStatus status : new GameFunctions.WinStatus[]{GameFunctions.WinStatus.KILLERS,
                    GameFunctions.WinStatus.PASSENGERS}) {
                CheckWinCondition.WinResult event = CheckWinCondition.EVENT.invoker()
                        .checkWin(table.world, table.game, status);
                check(blocks(event), "the Final Moment's own rules keep " + status + " from winning: " + event);
                check(LastStandFinalMomentService.shouldCancelRoundEndFinalization(table.world, table.game, status),
                        "and its hook in Wathe's loop holds the round's end back on " + status);
            }
        }
        context.complete();
    }

    /**
     * The Final Moment's clock at zero is the clock running out for her. At zero its Loose End drops dead and
     * {@code TIME} is rewritten to {@code KILLERS} (no civilian is left) before any listener is asked
     * ({@code LastStandFinalMomentService.resolveFinalMomentTimeout}); with the moment's flag still set and the clock
     * stuck at zero she wins on that status instead of blocking it every tick, through Wathe's real event too, and
     * nothing holds the round's end back. Outside a Final Moment nothing changes: {@code KILLERS} is blocked, with
     * the clock above zero and at zero alike (only Wathe's {@code TIME} says the clock ran out there).
     * 终局时刻的倒计时归零，对她而言就是倒计时结束。归零时其亡命徒当场暴毙，{@code TIME} 在询问任何监听器之前被改写为
     * {@code KILLERS}（已无平民存活；{@code LastStandFinalMomentService.resolveFinalMomentTimeout}）；终局时刻的标记仍在、倒计时停在零，
     * 她在该状态下获胜，而不是每刻都阻断它，经 Wathe 真实事件也是如此，并且没有任何东西拦住回合结束。终局时刻之外一切照旧：
     * 倒计时无论大于零还是等于零，{@code KILLERS} 都被阻断（那里只有 Wathe 的 {@code TIME} 才表示倒计时结束）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theFinalMomentsClockRunningOutIsHerWin(TestContext context) {
        try (Table table = new Table(context, "fmtime")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            ServerPlayerEntity stand = table.lastStand("stand", new BlockPos(5, 2, 1));
            table.begin();

            // No Final Moment. / 没有终局时刻。
            table.clock.setTime(6000);
            check(blocks(FurandoruWinService.checkWin(table.world, table.game, GameFunctions.WinStatus.KILLERS)),
                    "no Final Moment, the clock above zero: KILLERS is blocked");
            table.clock.setTime(0);
            check(blocks(FurandoruWinService.checkWin(table.world, table.game, GameFunctions.WinStatus.KILLERS)),
                    "no Final Moment, the clock at zero: KILLERS is still blocked, only TIME is her win");

            table.startFinalMoment(GameFunctions.WinStatus.NONE, stand);
            check(table.clock.hasTime(), "the Final Moment sets its own clock: " + table.clock.getTime());
            table.clock.setTime(0);
            check(FurandoruWinService.checkWin(table.world, table.game, GameFunctions.WinStatus.TIME) == null
                    && FurandoruWinService.checkWin(table.world, table.game, GameFunctions.WinStatus.KILLERS) == null,
                    "at zero with its Loose End still alive the Final Moment still decides");

            // What Wathe's loop does at zero, before the listeners. / Wathe 循环在归零时、询问监听器之前所做的事。
            GameFunctions.WinStatus resolved = LastStandFinalMomentService.resolveFinalMomentTimeout(table.world,
                    table.game, GameFunctions.WinStatus.TIME);
            check(table.game.isPlayerDead(stand.getUuid()) && !GameFunctions.isPlayerPlayingAndAlive(stand),
                    "at zero the Final Moment's Loose End drops dead");
            check(GameFunctions.isPlayerPlayingAndAlive(sister) && GameFunctions.isPlayerPlayingAndAlive(killer),
                    "nobody else does");
            check(resolved == GameFunctions.WinStatus.KILLERS,
                    "with no civilian left TIME is rewritten to KILLERS: " + resolved);
            check(table.traits.isFinalMomentActive() && !table.clock.hasTime(),
                    "the moment's flag stays set and the clock stays at zero");

            CheckWinCondition.WinResult own = FurandoruWinService.checkWin(table.world, table.game, resolved);
            check(winsAlone(own, sister), "the Final Moment's clock ran out: she wins on " + resolved
                    + " instead of blocking it: " + own);
            CheckWinCondition.WinResult event = CheckWinCondition.EVENT.invoker()
                    .checkWin(table.world, table.game, resolved);
            check(winsAlone(event, sister), "Wathe's whole win check agrees: " + event);
            check(!LastStandFinalMomentService.shouldCancelRoundEndFinalization(table.world, table.game, resolved)
                    && !LastStandFinalMomentService.shouldCancelRoundEndFinalization(table.world, table.game,
                    GameFunctions.WinStatus.NEUTRAL), "and nothing holds the round's end back");
        }
        context.complete();
    }

    /**
     * Once the Final Moment's Loose End is dead the Final Moment no longer decides ("let the remaining faction
     * resolve normally"), though its flag stays set for the rest of the round: with time left on the clock she blocks
     * every other win beside a living killer, as before, and wins once she is alone.
     * 终局时刻的亡命徒死后，终局时刻不再裁定（“放行剩余阵营的正常结算”），尽管它的标记会保留到本局结束：倒计时还有剩余时，身边有
     * 存活的杀手，她和以前一样阻断其他一切胜利；只剩她一人时她获胜。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void onceTheFinalMomentsLooseEndIsDeadSheDecidesAgain(TestContext context) {
        try (Table table = new Table(context, "fmdead")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            ServerPlayerEntity stand = table.lastStand("stand", new BlockPos(5, 2, 1));
            table.begin();
            table.startFinalMoment(GameFunctions.WinStatus.NONE, stand);

            table.game.markPlayerDead(stand.getUuid());
            check(table.traits.isFinalMomentActive() && table.clock.hasTime()
                            && !GameFunctions.isPlayerPlayingAndAlive(stand),
                    "the Loose End is dead, the moment's flag is still set and its clock still runs: "
                            + table.clock.getTime());
            for (GameFunctions.WinStatus status : new GameFunctions.WinStatus[]{GameFunctions.WinStatus.KILLERS,
                    GameFunctions.WinStatus.PASSENGERS, GameFunctions.WinStatus.NONE}) {
                CheckWinCondition.WinResult own = FurandoruWinService.checkWin(table.world, table.game, status);
                check(blocks(own), "the Loose End dead and a killer alive: she blocks " + status + " again: " + own);
            }
            CheckWinCondition.WinResult event = CheckWinCondition.EVENT.invoker()
                    .checkWin(table.world, table.game, GameFunctions.WinStatus.KILLERS);
            check(blocks(event), "Wathe's whole win check agrees: the killers do not win yet: " + event);

            table.game.markPlayerDead(killer.getUuid());
            for (GameFunctions.WinStatus status : new GameFunctions.WinStatus[]{GameFunctions.WinStatus.KILLERS,
                    GameFunctions.WinStatus.NONE}) {
                CheckWinCondition.WinResult alone = FurandoruWinService.checkWin(table.world, table.game, status);
                check(winsAlone(alone, sister), "the last player alive after the Final Moment, she wins alone on "
                        + status + ": " + alone);
            }
        }
        context.complete();
    }

    /**
     * Passive 2 waits for the Final Moment (it would cut the moment's own three-minute clock to 90 s). With a Final
     * Moment running, its Loose End (a neutral, no side) and a killer alive, the killers are the one side left beside
     * her and still nothing happens: the clock stays, she does not glow, nobody gets the line, the round component
     * stays clear. Once the Loose End is dead (the moment's flag stays set until the round ends) the same tick makes it
     * happen, once.
     * 被动 2 要等终局时刻（否则会把终局时刻自己的三分钟倒计时缩短到 90 秒）。终局时刻进行中，其亡命徒（中立，不算一方）与一名杀手
     * 存活，她身边只剩杀手这一方，仍然什么也不发生：倒计时不变、她不发光、没有人收到那一行文字、回合组件保持未标记。其亡命徒死亡后
     * （终局时刻的标记会一直保留到回合结束），同样的一次 tick 让它发生，且只发生一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theLastStandWaitsWhileTheFinalMomentRuns(TestContext context) {
        try (Table table = new Table(context, "fmstand")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            ServerPlayerEntity stand = table.lastStand("stand", new BlockPos(5, 2, 1));
            table.begin();
            FurandoruWorldComponent round = FurandoruWorldComponent.KEY.get(table.world);
            table.startFinalMoment(GameFunctions.WinStatus.NONE, stand);
            // The Final Moment's three minutes. / 终局时刻的三分钟。
            table.clock.setTime(3600);

            FurandoruLastStandService.tick(table.world);
            check(!round.lastStand(), "during the Final Moment the round component stays clear");
            check(table.clock.getTime() == 3600, "the Final Moment's clock is not cut: " + table.clock.getTime());
            check(!sister.hasStatusEffect(StatusEffects.GLOWING), "she does not glow");
            for (ServerPlayerEntity player : table.players) {
                check(table.heard(player, FurandoruRules.LAST_STAND_MESSAGE_KEY) == 0,
                        player.getNameForScoreboard() + " gets no line");
            }

            // The same table with the Loose End dead; the flag is still set. / 同一桌，只是亡命徒已死；标记仍在。
            table.game.markPlayerDead(stand.getUuid());
            check(table.traits.isFinalMomentActive(), "the moment's flag outlives its Loose End");
            FurandoruLastStandService.tick(table.world);
            check(round.lastStand(), "with the Loose End dead the same tick sets the round component");
            check(table.clock.getTime() == FurandoruRules.LAST_STAND_CLOCK_TICKS,
                    "the clock is cut to 90 s: " + table.clock.getTime());
            StatusEffectInstance glow = sister.getStatusEffect(StatusEffects.GLOWING);
            check(glow != null && glow.getDuration() == FurandoruRules.LAST_STAND_GLOW_TICKS,
                    "she glows for 60 s: " + glow);
            check(!killer.hasStatusEffect(StatusEffects.GLOWING) && !stand.hasStatusEffect(StatusEffects.GLOWING),
                    "nobody else glows");
            for (ServerPlayerEntity player : table.players) {
                check(table.heard(player, FurandoruRules.LAST_STAND_MESSAGE_KEY) == 1,
                        player.getNameForScoreboard() + " gets the line once");
            }

            // Once a round. / 每局一次。
            table.clock.setTime(3600);
            sister.removeStatusEffect(StatusEffects.GLOWING);
            FurandoruLastStandService.tick(table.world);
            check(table.clock.getTime() == 3600 && !sister.hasStatusEffect(StatusEffects.GLOWING)
                    && table.heard(killer, FurandoruRules.LAST_STAND_MESSAGE_KEY) == 1, "it never happens twice");
        }
        context.complete();
    }

    // ---- Coins / 金币 ----

    /**
     * +25 for each kill she makes and nothing for anyone else's kill; +50 per task, not to a civilian; no start
     * balance is written; coins shown while alive and hidden once dead.
     * 她每次击杀 +25，别人的击杀不给她钱；每个任务 +50，不发给平民；不写入开局余额；存活时显示金币、死亡后隐藏。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void herCoinsComeFromKillsAndTasks(TestContext context) {
        try (Table table = new Table(context, "coins")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(3, 2, 1));
            ServerPlayerEntity first = table.join("first", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1));
            ServerPlayerEntity second = table.join("second", WatheRoles.CIVILIAN, new BlockPos(7, 2, 1));
            table.begin();
            PlayerShopComponent purse = PlayerShopComponent.KEY.get(sister);
            purse.setBalance(0);

            GameFunctions.killPlayer(first, true, sister, GameConstants.DeathReasons.KNIFE);
            check(table.game.isPlayerDead(first.getUuid()), "her knife kill lands");
            check(purse.getBalance() == FurandoruRules.KILL_BONUS_COINS, "a kill pays her 25: " + purse.getBalance());

            GameFunctions.killPlayer(second, true, killer, GameConstants.DeathReasons.KNIFE);
            check(table.game.isPlayerDead(second.getUuid()) && purse.getBalance() == FurandoruRules.KILL_BONUS_COINS,
                    "a killer's kill pays her nothing: " + purse.getBalance());

            PlayerShopComponent killerPurse = PlayerShopComponent.KEY.get(killer);
            int killerBefore = killerPurse.getBalance();
            FurandoruEconomyService.onTaskComplete(sister);
            FurandoruEconomyService.onTaskComplete(killer);
            check(purse.getBalance() == FurandoruRules.KILL_BONUS_COINS + FurandoruRules.TASK_COINS,
                    "a task pays her 50: " + purse.getBalance());
            check(killerPurse.getBalance() == killerBefore, "her task rule pays nobody else");

            check(CanSeeMoney.EVENT.invoker().canSee(sister) == CanSeeMoney.Result.ALLOW, "coins shown while alive");
            table.game.markPlayerDead(sister.getUuid());
            check(CanSeeMoney.EVENT.invoker().canSee(sister) == CanSeeMoney.Result.DENY, "hidden once dead");
            int dead = purse.getBalance();
            FurandoruEconomyService.onTaskComplete(sister);
            check(purse.getBalance() == dead, "a dead sister earns nothing");
        }
        context.complete();
    }

    // ---- Shop / 商店 ----

    /**
     * Her rows in order with their prices and real items, the derringer row alone the marked derringer
     * ({@code item.gun.DestructionDerringer}); no row sells a blackout, under any id (owner 2026-12-11: the lights
     * sabotage lives on the killer tablet, no shop sells the old blackout); a civilian's and a killer's shop have none
     * of her rows; buying hands out the item and charges.
     * 她的各行按顺序、带价格与真实物品，其中只有德林加一行是带标记的德林加（{@code item.gun.DestructionDerringer}）；没有任何出售
     * 停电的行，无论用什么 id（所有者 2026-12-11：灯光破坏在杀手平板上，任何商店都不再出售旧停电）；平民与杀手的商店没有她的任何
     * 一行；购买发放物品并扣款。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void herShopSellsHerRowsAtHerPrices(TestContext context) {
        try (Table table = new Table(context, "shop")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(3, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(5, 2, 1));
            table.begin();
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(sister);
            List<String> ids = entries.stream().map(ShopEntry::id).toList();
            List<String> expected = List.of(FurandoruRules.KNIFE_ENTRY_ID, FurandoruRules.BODY_BAG_ENTRY_ID,
                    FurandoruRules.DERRINGER_ENTRY_ID, FurandoruRules.WIND_CHARGE_ENTRY_ID);
            check(ids.equals(expected), "her four rows in order: " + ids);
            check(entries.stream().noneMatch(entry -> entry.stack().isOf(WatheItems.BLACKOUT)),
                    "no row of her shop sells a blackout: " + ids);
            int[] prices = {50, 100, 300, 50};
            Item[] items = {WatheItems.KNIFE, WatheItems.BODY_BAG, WatheItems.DERRINGER, Items.WIND_CHARGE};
            for (int i = 0; i < expected.size(); i++) {
                check(entries.get(i).price() == prices[i], ids.get(i) + " costs " + prices[i] + ", not "
                        + entries.get(i).price());
                check(entries.get(i).stack().isOf(items[i]), ids.get(i) + " shows " + Registries.ITEM.getId(items[i]));
                // The mark is on the stack shown and on the stack a purchase copies, and on no other row.
                // 标记既在展示的物品堆上，也在购买时复制的物品堆上，其他行都没有。
                boolean derringerRow = FurandoruRules.DERRINGER_ENTRY_ID.equals(ids.get(i));
                check(DestructionDerringer.is(entries.get(i).stack()) == derringerRow
                                && DestructionDerringer.is(entries.get(i).getActualStack()) == derringerRow,
                        ids.get(i) + (derringerRow ? " is the marked derringer" : " is not the marked derringer"));
            }

            for (ServerPlayerEntity other : List.of(civilian, killer)) {
                List<String> otherIds = ShopUtils.getShopEntriesForPlayer(other).stream().map(ShopEntry::id).toList();
                check(otherIds.stream().noneMatch(expected::contains),
                        other.getNameForScoreboard() + " has none of her rows: " + otherIds);
            }

            PlayerShopComponent shop = PlayerShopComponent.KEY.get(sister);
            shop.initializeShop(entries);
            shop.setBalance(1000);
            shop.tryBuy(0);
            check(shop.getBalance() == 950 && count(sister, WatheItems.KNIFE) == 1, "a knife for 50: " + shop.getBalance());
            shop.tryBuy(3);
            check(shop.getBalance() == 900 && count(sister, Items.WIND_CHARGE) == 1,
                    "a wind charge for 50: " + shop.getBalance());
        }
        context.complete();
    }

    // ---- Starter crowbar / 开局撬棍 ----

    /**
     * One Destruction Crowbar to a living sister at round start, never a second; a civilian and a dead sister get
     * none; a mid-round assignment gives one once; a holder whose role changes keeps it.
     * 开局给存活的恶魔之妹一根破坏撬棍，绝不第二根；平民与已死亡的恶魔之妹没有；局中分配发一根且只发一次；职业改变的持有者保留它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void theStarterCrowbarComesOnce(TestContext context) {
        try (Table table = new Table(context, "kit")) {
            Role role = SparkDlcRoles.furandoru();
            Item crowbar = SparkDlcItems.destructionCrowbar();
            ServerPlayerEntity sister = table.join("sister", role, new BlockPos(1, 2, 1));
            ServerPlayerEntity dead = table.join("dead", role, new BlockPos(3, 2, 1));
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(5, 2, 1));
            table.game.markPlayerDead(dead.getUuid());

            // As at the real round start: roles final, the round not yet ACTIVE. / 与真实开局相同：身份已定，对局尚未 ACTIVE。
            FurandoruLoadoutService.grantRoundStartCrowbars(table.world, table.game);
            check(count(sister, crowbar) == 1, "a living sister starts with one Destruction Crowbar");
            check(count(dead, crowbar) == 0 && count(civilian, crowbar) == 0, "a dead sister and a civilian get none");
            check(count(sister, WatheItems.CROWBAR) == 0, "it is not Wathe's crowbar");
            FurandoruLoadoutService.grantRoundStartCrowbars(table.world, table.game);
            check(count(sister, crowbar) == 1, "never a second one");

            table.begin();
            ServerPlayerEntity late = table.join("late", WatheRoles.CIVILIAN, new BlockPos(7, 2, 1));
            table.game.addRole(late, role);
            RoleAssigned.EVENT.invoker().assignRole(late, role);
            RoleAssigned.EVENT.invoker().assignRole(late, role);
            check(count(late, crowbar) == 1, "a mid-round sister gets one, once");
            table.game.addRole(late, WatheRoles.CIVILIAN);
            RoleAssigned.EVENT.invoker().assignRole(late, WatheRoles.CIVILIAN);
            check(count(late, crowbar) == 1, "a living holder whose role changes keeps it");
        }
        context.complete();
    }

    // ---- Sight / 视野 ----

    /**
     * Her instinct shows every other player in her green, needing the key; nobody else gets that answer. A blackout
     * does not blind her: Blindness is taken away and Night Vision given; a civilian gets no answer from her rule.
     * 她的直觉把其他每名玩家显示为她的绿色，需要按键；别人得不到这个回答。停电不会让她失明：去掉失明并给予夜视；她的规则不为平民作答。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void sheSeesEveryoneAndThroughABlackout(TestContext context) {
        try (Table table = new Table(context, "sight")) {
            ServerPlayerEntity sister = table.join("sister", SparkDlcRoles.furandoru(), new BlockPos(1, 2, 1));
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(3, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(5, 2, 1));
            table.begin();
            for (ServerPlayerEntity target : List.of(civilian, killer)) {
                FactionInstinctPolicy.InstinctResult seen = FactionInstinctRules.policyResultOrNull(sister, target,
                        table.game);
                check(seen != null && !seen.skip() && seen.requiresKeybind()
                        && seen.color() == FurandoruRules.INSTINCT_COLOR,
                        "her instinct shows " + target.getNameForScoreboard() + " in her green: " + seen);
            }
            check(FactionInstinctRules.policyResultOrNull(sister, sister, table.game) == null, "not herself");
            FactionInstinctPolicy.InstinctResult civilianSees = FactionInstinctRules.policyResultOrNull(civilian,
                    killer, table.game);
            check(civilianSees == null || civilianSees.color() != FurandoruRules.INSTINCT_COLOR,
                    "a civilian has no such instinct: " + civilianSees);

            sister.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 600));
            check(FurandoruSightService.beforeBlackoutEffect(sister, 600) != null
                    && FurandoruSightService.beforeBlackoutEffect(sister, 600).cancelled(),
                    "her rule cancels the blackout's Blindness");
            check(!sister.hasStatusEffect(StatusEffects.BLINDNESS), "the Blindness is taken away");
            StatusEffectInstance vision = sister.getStatusEffect(StatusEffects.NIGHT_VISION);
            check(vision != null && vision.getDuration() == 600, "Night Vision for the blackout: " + vision);
            check(FurandoruSightService.beforeBlackoutEffect(civilian, 600) == null
                    && !civilian.hasStatusEffect(StatusEffects.NIGHT_VISION), "her rule does not answer for a civilian");
        }
        context.complete();
    }

    // ---- The Destruction Crowbar, held by other roles / 由其他职业持有的破坏撬棍 ----

    /**
     * Items are never bound to a role: a civilian pries a locked room door with the Destruction Crowbar. The door
     * tells its listeners {@code USE_CROWBAR} and fails silently (no "needs a key" line), vanilla then runs the pry:
     * the door is blasted and the Destruction Crowbar cools down 10 s, Wathe's crowbar not at all. A killer with
     * Wathe's crowbar at a second door gets Wathe's crowbar's 30 s and no cooldown on the Destruction Crowbar.
     * 物品永不绑定身份：平民用破坏撬棍撬一扇上锁的房门。门向监听器报告 {@code USE_CROWBAR} 并静默失败（没有“需要钥匙”的提示），随后
     * 原版执行撬门：门被撬开，破坏撬棍冷却 10 秒，Wathe 撬棍完全不冷却。杀手用 Wathe 撬棍撬第二扇门，得到 Wathe 撬棍的 30 秒，破坏
     * 撬棍没有冷却。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void anyHolderPriesADoorWithTheTenSecondCooldown(TestContext context) {
        try (Table table = new Table(context, "door")) {
            Item destruction = SparkDlcItems.destructionCrowbar();
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(1, 2, 5));
            BlockPos firstDoor = context.getAbsolutePos(new BlockPos(3, 2, 1));
            BlockPos secondDoor = context.getAbsolutePos(new BlockPos(3, 2, 5));
            placeLockedDoor(table.world, firstDoor);
            placeLockedDoor(table.world, secondDoor);
            table.begin();

            // What the door makes of each hand. / 门如何看待每种手持物。
            civilian.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            check(interactionType(table.world, firstDoor, civilian) == DoorInteraction.DoorInteractionType.INTERACT,
                    "an empty hand at a locked door is a plain interaction");
            civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.LOCKPICK));
            check(interactionType(table.world, firstDoor, civilian) == DoorInteraction.DoorInteractionType.USE_LOCKPICK,
                    "a lockpick stays a lockpick");
            civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.CROWBAR));
            check(interactionType(table.world, firstDoor, civilian) == DoorInteraction.DoorInteractionType.USE_CROWBAR,
                    "Wathe's crowbar is a crowbar to the door");
            civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(destruction));
            check(interactionType(table.world, firstDoor, civilian) == DoorInteraction.DoorInteractionType.USE_CROWBAR,
                    "the Destruction Crowbar is a crowbar to the door");

            // The civilian's real right click. / 平民真实的右键。
            ItemStack held = civilian.getMainHandStack();
            civilian.interactionManager.interactBlock(civilian, table.world, held, Hand.MAIN_HAND, hit(firstDoor));
            check(door(table.world, firstDoor).isBlasted(), "a civilian pries the door with the Destruction Crowbar");
            check(table.heard(civilian, "tip.door.requires_key") == 0, "the locked door fails silently for it");
            check(ExactItemCooldowns.remainingTicks(civilian, destruction) == 200,
                    "it cools down 10 s: " + ExactItemCooldowns.remainingTicks(civilian, destruction));
            check(!civilian.getItemCooldownManager().isCoolingDown(WatheItems.CROWBAR),
                    "Wathe's crowbar is not cooled down by it");
            check(count(civilian, destruction) == 1, "the crowbar is kept");

            // Wathe's crowbar, unchanged. / Wathe 撬棍保持原样。
            killer.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.CROWBAR));
            killer.interactionManager.interactBlock(killer, table.world, killer.getMainHandStack(), Hand.MAIN_HAND,
                    hit(secondDoor));
            check(door(table.world, secondDoor).isBlasted(), "Wathe's crowbar still pries");
            check(table.heard(killer, "tip.door.requires_key") == 0, "silently, as before");
            check(ExactItemCooldowns.remainingTicks(killer, WatheItems.CROWBAR) == CrowbarRules.COOLDOWN_TICKS,
                    "Wathe's crowbar keeps its 30 s: " + ExactItemCooldowns.remainingTicks(killer, WatheItems.CROWBAR));
            check(!killer.getItemCooldownManager().isCoolingDown(destruction),
                    "the Destruction Crowbar is not cooled down by Wathe's");

            // A killer holds the Destruction Crowbar too: the same 10 s. / 杀手拿破坏撬棍也一样：同样的 10 秒。
            placeLockedDoor(table.world, firstDoor);
            killer.setStackInHand(Hand.MAIN_HAND, new ItemStack(destruction));
            killer.interactionManager.interactBlock(killer, table.world, killer.getMainHandStack(), Hand.MAIN_HAND,
                    hit(firstDoor));
            check(door(table.world, firstDoor).isBlasted()
                    && ExactItemCooldowns.remainingTicks(killer, destruction) == 200,
                    "a killer pries with it and waits 10 s: " + ExactItemCooldowns.remainingTicks(killer, destruction));

            // While it cools down it does not pry. / 冷却期间撬不开。
            placeLockedDoor(table.world, secondDoor);
            civilian.interactionManager.interactBlock(civilian, table.world, civilian.getMainHandStack(),
                    Hand.MAIN_HAND, hit(secondDoor));
            check(!door(table.world, secondDoor).isBlasted(), "a cooling crowbar does not pry");
        } finally {
            context.setBlockState(new BlockPos(3, 2, 1), Blocks.AIR);
            context.setBlockState(new BlockPos(3, 3, 1), Blocks.AIR);
            context.setBlockState(new BlockPos(3, 2, 5), Blocks.AIR);
            context.setBlockState(new BlockPos(3, 3, 5), Blocks.AIR);
        }
        context.complete();
    }

    /**
     * A vent hatch: a civilian's Destruction Crowbar pries it open and cools down 10 s, leaving Wathe's crowbar
     * alone (both of Wathe's cooldown writes moved to the crowbar in hand); Wathe's crowbar pries another and keeps
     * its 30 s. A window: mined with the Destruction Crowbar in adventure mode, 10 s again.
     * 通风口：平民的破坏撬棍把它撬开并冷却 10 秒，不影响 Wathe 撬棍（Wathe 的两次冷却写入都移到了手里的那根撬棍上）；Wathe 撬棍撬开
     * 另一个通风口，保持 30 秒。窗户：冒险模式下用破坏撬棍挖掉，同样是 10 秒。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = BATCH)
    public void anyHolderPriesVentsAndWindowsWithTheTenSecondCooldown(TestContext context) {
        BlockPos firstVent = new BlockPos(3, 2, 1);
        BlockPos secondVent = new BlockPos(3, 2, 3);
        BlockPos window = new BlockPos(3, 2, 5);
        try (Table table = new Table(context, "vent")) {
            Item destruction = SparkDlcItems.destructionCrowbar();
            ServerPlayerEntity civilian = table.join("civilian", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            ServerPlayerEntity killer = table.join("killer", WatheRoles.KILLER, new BlockPos(1, 2, 3));
            BlockState hatch = WatheBlocks.STAINLESS_STEEL_VENT_HATCH.getDefaultState();
            table.world.setBlockState(context.getAbsolutePos(firstVent), hatch, QUIET);
            table.world.setBlockState(context.getAbsolutePos(secondVent), hatch, QUIET);
            table.begin();
            boolean openBefore = hatch.get(VentHatchBlock.OPEN);

            civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(destruction));
            BlockPos first = context.getAbsolutePos(firstVent);
            ActionResult pried = table.world.getBlockState(first).onUse(table.world, civilian, hit(first));
            check(pried.isAccepted() && table.world.getBlockState(first).get(VentHatchBlock.OPEN) != openBefore,
                    "a civilian pries the hatch with the Destruction Crowbar: " + pried);
            check(ExactItemCooldowns.remainingTicks(civilian, destruction) == 200,
                    "it cools down 10 s: " + ExactItemCooldowns.remainingTicks(civilian, destruction));
            check(!civilian.getItemCooldownManager().isCoolingDown(WatheItems.CROWBAR),
                    "Wathe's crowbar is not cooled down by it");

            killer.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.CROWBAR));
            BlockPos second = context.getAbsolutePos(secondVent);
            ActionResult watheAction = table.world.getBlockState(second).onUse(table.world, killer, hit(second));
            check(watheAction.isAccepted() && table.world.getBlockState(second).get(VentHatchBlock.OPEN) != openBefore,
                    "Wathe's crowbar still pries a hatch: " + watheAction);
            check(ExactItemCooldowns.remainingTicks(killer, WatheItems.CROWBAR) == CrowbarRules.COOLDOWN_TICKS,
                    "Wathe's crowbar keeps its 30 s: " + ExactItemCooldowns.remainingTicks(killer, WatheItems.CROWBAR));
            check(!killer.getItemCooldownManager().isCoolingDown(destruction),
                    "the Destruction Crowbar is not cooled down by Wathe's");

            // A window, in adventure mode as in every round. / 窗户，与每一局相同的冒险模式。
            context.setBlockState(window, Blocks.GLASS);
            BlockPos glass = context.getAbsolutePos(window);
            killer.changeGameMode(GameMode.ADVENTURE);
            killer.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            check(killer.isBlockBreakingRestricted(table.world, glass, GameMode.ADVENTURE),
                    "a window stays unbreakable by hand");
            killer.setStackInHand(Hand.MAIN_HAND, new ItemStack(destruction));
            check(!killer.isBlockBreakingRestricted(table.world, glass, GameMode.ADVENTURE),
                    "the Destruction Crowbar may mine a window");
            check(killer.interactionManager.tryBreakBlock(glass) && table.world.getBlockState(glass).isAir(),
                    "a killer breaks the window with it");
            check(ExactItemCooldowns.remainingTicks(killer, destruction) == 200,
                    "10 s after a window: " + ExactItemCooldowns.remainingTicks(killer, destruction));
            check(ExactItemCooldowns.remainingTicks(killer, WatheItems.CROWBAR) == CrowbarRules.COOLDOWN_TICKS,
                    "and Wathe's crowbar's cooldown is not rewritten");
            context.setBlockState(window, Blocks.GLASS);
            check(killer.isBlockBreakingRestricted(table.world, glass, GameMode.ADVENTURE),
                    "a window is refused while it cools down");
        } finally {
            context.setBlockState(firstVent, Blocks.AIR);
            context.setBlockState(secondVent, Blocks.AIR);
            context.setBlockState(window, Blocks.AIR);
        }
        context.complete();
    }

    // ---- Harness / 测试支架 ----

    private static void placeLockedDoor(ServerWorld world, BlockPos lower) {
        world.setBlockState(lower.up(), Blocks.AIR.getDefaultState(), QUIET);
        world.setBlockState(lower, Blocks.AIR.getDefaultState(), QUIET);
        BlockState state = WatheBlocks.SMALL_WOOD_DOOR.getDefaultState().with(SmallDoorBlock.FACING, Direction.EAST);
        world.setBlockState(lower, state.with(SmallDoorBlock.HALF, DoubleBlockHalf.LOWER), QUIET);
        world.setBlockState(lower.up(), state.with(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER), QUIET);
        door(world, lower).setKeyName("furandoru-test-room");
    }

    private static DoorBlockEntity door(ServerWorld world, BlockPos lower) {
        if (world.getBlockEntity(lower) instanceof DoorBlockEntity door) {
            return door;
        }
        throw new GameTestException("no door at " + lower);
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3d.ofCenter(pos), Direction.WEST, pos, false);
    }

    /** Wathe's own answer to "what is this player doing to this door". / Wathe 自己对“这名玩家在对这扇门做什么”的回答。 */
    private static DoorInteraction.DoorInteractionType interactionType(ServerWorld world, BlockPos lower,
                                                                       PlayerEntity player) {
        try {
            Method method = SmallDoorBlock.class.getDeclaredMethod("determineInteractionType", PlayerEntity.class,
                    DoorBlockEntity.class);
            method.setAccessible(true);
            return (DoorInteraction.DoorInteractionType) method.invoke(world.getBlockState(lower).getBlock(), player,
                    door(world, lower));
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("SmallDoorBlock.determineInteractionType is gone; update this test: " + failure);
        }
    }

    /**
     * Leaves {@code player} as a Taotie's belly or a Rift Gate does: alive in the round, in spectator game mode.
     * 让 {@code player} 处于被饕餮吞下或被裂隙门留住时的状态：在局中存活，游戏模式为旁观。
     */
    private static void hold(Table table, ServerPlayerEntity player) {
        check(player.changeGameMode(GameMode.SPECTATOR) && player.isSpectator()
                        && GameFunctions.isPlayerPlayingAndAlive(player) && !table.game.isPlayerDead(player.getUuid()),
                player.getNameForScoreboard() + " is alive in the round and in spectator mode");
    }

    /** A block: nobody wins and the round goes on. / 阻断：无人获胜，对局继续。 */
    private static boolean blocks(CheckWinCondition.@Nullable WinResult result) {
        return result != null && result.status() == GameFunctions.WinStatus.NONE && result.winner() == null;
    }

    /** A neutral win of {@code sister} and nobody else. / {@code sister} 一人的中立胜利。 */
    private static boolean winsAlone(CheckWinCondition.@Nullable WinResult result, ServerPlayerEntity sister) {
        return result != null && result.status() == GameFunctions.WinStatus.NEUTRAL && result.winner() == sister
                && result.coWinners().isEmpty();
    }

    private static int count(ServerPlayerEntity player, Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(item)) {
                count += player.getInventory().getStack(slot).getCount();
            }
        }
        return count;
    }

    /**
     * A faked running round of fresh online players (the Lone Walker tests' table). Every player records the
     * translation keys of the lines sent to it. {@link #close} resets every player (Wathe's {@code ResetPlayer}) and
     * takes them out of the round and the world, discards the bodies their deaths left, and puts back the round
     * status, the health-mode switch, the round clock and the Devil's Sister's round component. A table that wrote
     * Last Stand or Final Moment state ({@link #lastStand}, {@link #startFinalMoment}) also clears the world's trait
     * round state (the Final Moment flag, its Loose Ends, the Last Stand record), as the next round's start does.
     * 由新的在线玩家组成的伪造进行中对局（孤行者测试的桌子）。每名玩家都记录发给它的文字的翻译键。{@link #close} 重置每名玩家
     * （Wathe 的 {@code ResetPlayer}），将其移出对局与世界，清除其死亡留下的尸体，并恢复回合状态、血量模式开关、回合计时与恶魔之妹的
     * 回合组件。写入过背水一战或终局时刻状态的桌子（{@link #lastStand}、{@link #startFinalMoment}）还会清除世界的词条回合状态
     * （终局时刻标记、其亡命徒、背水一战记录），与下一局开始时所做的一样。
     */
    private static final class Table implements AutoCloseable {
        final ServerWorld world;
        final GameWorldComponent game;
        final GameTimeComponent clock;
        final TraitWorldComponent traits;
        final List<ServerPlayerEntity> players = new ArrayList<>();
        private final TestContext context;
        private final String name;
        private final HealthModeComponent mode;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final Map<UUID, ServerPlayerEntity> online;
        private final Map<UUID, List<String>> heard = new HashMap<>();
        private boolean traitRoundWritten;

        Table(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            traits = TraitWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            check(!FurandoruWorldComponent.KEY.get(world).lastStand(), "no last stand is left over from another test");
            // Her win and her passive 2 read it. / 她的胜利与被动 2 都会读取它。
            check(!traits.isFinalMomentActive(), "no Final Moment is left over from another test");
        }

        /** A new online survival player with {@code role}, its feet at {@code pos} of the test. / 新的在线生存模式玩家。 */
        ServerPlayerEntity join(String who, Role role, BlockPos pos) {
            UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-furandoru-" + name + "-" + who)
                    .getBytes(StandardCharsets.UTF_8));
            String shown = name + "_" + who;
            List<String> lines = new ArrayList<>();
            heard.put(uuid, lines);
            ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world,
                    new GameProfile(uuid, shown.substring(0, Math.min(16, shown.length()))),
                    SyncedClientOptions.createDefault()) {
                @Override
                public void sendMessage(Text message, boolean overlay) {
                    if (message.getContent() instanceof TranslatableTextContent translatable) {
                        lines.add(translatable.getKey());
                    }
                }
            };
            new DeafNetworkHandler(player);
            player.changeGameMode(GameMode.SURVIVAL);
            player.setPosition(Vec3d.ofBottomCenter(context.getAbsolutePos(pos)));
            world.onPlayerConnected(player);
            online.put(uuid, player);
            game.addRole(player, role);
            players.add(player);
            return player;
        }

        /**
         * A new civilian holding Last Stand whose Last Stand has triggered this round, as the round record says
         * ({@code TraitWorldComponent.markLastStandTriggered}, what the Final Moment reads; the trigger itself, a
         * fake death and a revive over many ticks, is not driven here, as in
         * {@code LastStandFinalMomentShieldGameTest}).
         * 一名持有背水一战且本局背水一战已触发（按回合记录 {@code TraitWorldComponent.markLastStandTriggered}，即终局时刻读取的
         * 记录）的新平民；背水一战本身的触发（跨越多个 tick 的假死与复活）不在此驱动，与
         * {@code LastStandFinalMomentShieldGameTest} 相同。
         */
        ServerPlayerEntity lastStand(String who, BlockPos pos) {
            traitRoundWritten = true;
            ServerPlayerEntity player = join(who, WatheRoles.CIVILIAN, pos);
            TraitPlayerComponent.KEY.get(player).setActiveTraits(List.of(LastStandTrait.ID),
                    TraitAssignmentReason.INTERNAL);
            traits.markLastStandTriggered(player.getUuid());
            return player;
        }

        /**
         * Starts the Final Moment through its real trigger, called as the hook in Wathe's loop calls it before any
         * win listener is asked, and checks that it runs with {@code looseEnds} as its Loose Ends.
         * 经真实触发入口开始终局时刻，调用方式与 Wathe 循环中的钩子在询问任何胜利监听器之前所做的相同，并检查它正在进行、
         * {@code looseEnds} 是它的亡命徒。
         */
        void startFinalMoment(GameFunctions.WinStatus status, ServerPlayerEntity... looseEnds) {
            traitRoundWritten = true;
            check(LastStandFinalMomentService.triggerFinalMomentIfEligible(world, game, status),
                    name + ": the Final Moment starts on " + status);
            checkFinalMoment(looseEnds);
        }

        /** A Final Moment runs and each of {@code looseEnds} is its living Loose End. / 终局时刻进行中，且各人都是其存活的亡命徒。 */
        void checkFinalMoment(ServerPlayerEntity... looseEnds) {
            check(traits.isFinalMomentActive() && SparkTraitsApi.isFinalMomentActive(world),
                    name + ": the Final Moment is active");
            for (ServerPlayerEntity looseEnd : looseEnds) {
                check(game.getRole(looseEnd) == WatheRoles.LOOSE_END && traits.isFinalMomentLooseEnd(looseEnd.getUuid())
                                && LastStandFinalMomentService.isFinalMomentLooseEnd(looseEnd)
                                && SparkTraitsApi.isFinalMomentLooseEnd(looseEnd)
                                && GameFunctions.isPlayerPlayingAndAlive(looseEnd),
                        looseEnd.getNameForScoreboard() + " is a living Final Moment Loose End");
            }
        }

        /** How many times {@code player} was sent a line with this translation key. / 该玩家收到这个翻译键的次数。 */
        int heard(ServerPlayerEntity player, String key) {
            return (int) heard.get(player.getUuid()).stream().filter(key::equals).count();
        }

        void begin() {
            mode.setEnabled(false);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity player : players) {
                check(game.isPlayerDead(player.getUuid()) || GameFunctions.isPlayerPlayingAndAlive(player),
                        player.getNameForScoreboard() + " plays in the faked round");
            }
        }

        @Override
        public void close() {
            for (ServerPlayerEntity player : players) {
                ResetPlayer.EVENT.invoker().onReset(player);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : players) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                BodyHealthComponent.KEY.get(player).restoreAll();
                online.remove(uuid, player);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            Vec3d origin = Vec3d.of(context.getAbsolutePos(BlockPos.ORIGIN));
            world.getEntitiesByClass(PlayerBodyEntity.class, new Box(origin, origin).expand(48.0),
                    corpse -> true).forEach(Entity::discard);
            if (traitRoundWritten || traits.isFinalMomentActive()) {
                // Before the clock is put back, as LastStandFinalMomentShieldGameTest does. / 先于恢复计时，与该测试相同。
                traits.clearRoundState();
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
            FurandoruWorldComponent.KEY.get(world).clear();
        }
    }

    /** The player manager's online players, so lookups by UUID find the table. / 玩家管理器的在线玩家表。 */
    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("the player manager has no player map: " + failure);
        }
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
