package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.AntiFastRoundComponent;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.prophet.ProphetDeathCauseGroup;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArtItem;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostClock;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent.Counter;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent.TargetMood;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffect;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffectS2CPayload;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffigyEntity;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostMood;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmS2CPayload;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostTargets;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostTrueDamage;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostVictimComponent;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.Registries;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 布袋鬼 the Sack Ghost (owner 2026-12-09, StarRailExpress crossover killer), its foundation: the registration (a
 * Wathe-native killer drawn from 24 players, mutually exclusive with the Specter and the Bell Ringer, its eight ghost-art items, the effigy entity, the three death
 * reasons), every number of {@code SackGhostRules} as a pure rule, the three components (sync round trip, counters,
 * the realm timer, marks, the bounded target line, what is saved, the clears on role assignment and reset), the two
 * S2C payloads' wire format, who the role's powers and the arts can touch (an art never reads its holder's role), the
 * one mood drain (real SAN removed, never below 0, nothing from a fake-mood target or the Savior), the clock, and the
 * two forced-cooldown stores. The behaviour of the role and the arts is tested by the streams that write it.
 * 布袋鬼（所有者 2026-12-09，StarRailExpress 联动杀手）的地基：注册（24 人起才抽取、与幽魂和敲钟人互斥的 Wathe 原生杀手、八件诡物物品、草人实体、
 * 三个死因）、作为纯规则的 {@code SackGhostRules} 的每个数值、三个组件（同步往返、计数、里世界计时、标记、有上限的目标行、保存内容、
 * 身份分配与重置时的清空）、两个 S2C 数据包的线路格式、职业能力与诡物能作用于谁（诡物从不读取持有者的职业）、唯一的心情值削减
 * （返回实际削掉的 SAN、绝不低于 0、对伪装情绪目标与救世主无效）、时钟以及两个强制冷却存储。职业与诡物的行为由编写它们的工作线测试。
 */
public final class SackGhostGameTest implements FabricGameTest {
    private static final float EPSILON = 1.0E-3F;

    // ---- Registration / 注册 ----

    /**
     * A Wathe-native killer with fake mood, drawn from 24 players and never with a Specter or a Bell Ringer; the items,
     * the entity and the death reasons exist under their published ids.
     * 伪装情绪的 Wathe 原生杀手，24 人起才抽取且绝不与幽魂或敲钟人同局；物品、实体与死因都以其公开 id 存在。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRoleItsItemsAndItsEntityAreRegistered(TestContext context) {
        ServerWorld world = context.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        Role role = SparkDlcRoles.sackGhost();
        check(SackGhostRules.ROLE_ID.equals(role.identifier()) && "sparkdlc:sack_ghost".equals(role.identifier().toString())
                        && SparkDlcRoles.SACK_GHOST_ID.equals(role.identifier()), "the role id is sparkdlc:sack_ghost");
        check(WatheRoles.ROLES.contains(role) && !WatheRoles.SPECIAL_ROLES.contains(role), "an ordinary Wathe role");
        check(FactionIds.KILLER.equals(SparkFactionApi.resolveBaseFaction(role)) && role.canUseKiller()
                && !role.isInnocent() && !role.isNeutral(), "a killer");
        check(role.color() == 0x4B0082 && role.getMoodType() == Role.MoodType.FAKE && role.getMaxSprintTime() == -1
                && role.canSeeTime(), "StarRailExpress's colour, fake mood, unlimited sprint, sees the time");
        // Drawn only from 24 players (owner 2026-12-12). / 24 人起才抽取（所有者 2026-12-12）。
        for (int players : new int[]{1, 6, 12, 23}) {
            check(!role.shouldAppear(new RoleSelectionContext(world, game, List.of(), players, 2, 1, 1)),
                    "not drawn with " + players + " players");
        }
        for (int players : new int[]{24, 64}) {
            check(role.shouldAppear(new RoleSelectionContext(world, game, List.of(), players, 2, 1, 1)),
                    "drawn with " + players + " players");
        }
        check(SackGhostRules.MIN_PLAYERS == 24 && SackGhostRules.canRandomSackGhostAppear(24, false, false)
                        && !SackGhostRules.canRandomSackGhostAppear(23, false, false)
                        && !SackGhostRules.canRandomSackGhostAppear(24, true, false)
                        && !SackGhostRules.canRandomSackGhostAppear(24, false, true),
                "the draw rule: 24 players and no Specter or Bell Ringer already in the round");
        // Mutually exclusive with the Specter and the Bell Ringer, both ways; those two stay compatible.
        // 与幽魂、敲钟人双向互斥；那两者彼此仍可同局。
        Role specter = SparkDlcRoles.specter();
        Role bellRinger = SparkDlcRoles.bellRinger();
        check(role.excludes(specter) && specter.excludes(role) && role.excludes(bellRinger) && bellRinger.excludes(role),
                "the Sack Ghost excludes the Specter and the Bell Ringer, both ways");
        check(!specter.excludes(bellRinger) && !bellRinger.excludes(specter),
                "the Specter and the Bell Ringer can still be dealt together");
        check(specter.shouldAppear(new RoleSelectionContext(world, game, List.of(), 24, 2, 1, 1))
                        && bellRinger.shouldAppear(new RoleSelectionContext(world, game, List.of(), 24, 2, 1, 1)),
                "with no Sack Ghost in the round the Specter and the Bell Ringer are drawn as before");
        check(SackGhostRules.isSackGhost(role) && !SackGhostRules.isSackGhost(WatheRoles.KILLER)
                && !SackGhostRules.isSackGhost(SparkDlcRoles.remilia()) && !SackGhostRules.isSackGhost(null),
                "the rule class knows its own role alone");

        check(GhostArt.values().length == 8, "eight ghost arts");
        for (GhostArt art : GhostArt.values()) {
            check(("sparkdlc:ghost_art_" + art.id()).equals(art.itemId().toString())
                            && Registries.ITEM.get(art.itemId()) == SparkDlcItems.ghostArt(art)
                            && SparkDlcItems.ghostArt(art) instanceof GhostArtItem item && item.art() == art
                            && SparkDlcItems.ghostArt(art).getMaxCount() == 1,
                    art + " is its own unstackable item");
            check(ForcedCooldowns.itemNominalTicks(SparkDlcItems.ghostArt(art)).orElse(-1)
                    == (art == GhostArt.SHROUD ? 600 : 500), art + " has its nominal cooldown");
        }
        check(Registries.ENTITY_TYPE.get(SackGhostRules.EFFIGY_ENTITY_ID) == SparkDlcEntities.sackGhostEffigy()
                && "sparkdlc:sack_ghost_effigy".equals(SackGhostRules.EFFIGY_ENTITY_ID.toString()), "the effigy type");
        SackGhostEffigyEntity effigy = new SackGhostEffigyEntity(SparkDlcEntities.sackGhostEffigy(), world);
        UUID owner = UUID.nameUUIDFromBytes("effigy-owner".getBytes(StandardCharsets.UTF_8));
        effigy.setOwner(owner, "Owner");
        DamageSource generic = world.getDamageSources().generic();
        check(owner.equals(effigy.ownerUuid()) && "Owner".equals(effigy.ownerName()) && !effigy.shouldSave()
                        && effigy.isInvulnerableTo(generic) && !effigy.damage(generic, 100.0F) && !effigy.isPushable(),
                "the effigy carries its owner, takes no damage and is never saved");
        effigy.discard();

        check("sparkdlc:soul_devour".equals(SparkDlcDeathReasons.SOUL_DEVOUR.toString())
                && "sparkdlc:sack_ghost_parasite".equals(SparkDlcDeathReasons.SACK_GHOST_PARASITE.toString())
                && "sparkdlc:sack_ghost_condemned".equals(SparkDlcDeathReasons.SACK_GHOST_CONDEMNED.toString()),
                "the three death reasons");
        for (var reason : List.of(SparkDlcDeathReasons.SOUL_DEVOUR, SparkDlcDeathReasons.SACK_GHOST_PARASITE,
                SparkDlcDeathReasons.SACK_GHOST_CONDEMNED)) {
            check(ProphetDeathCauseGroup.classify(reason) == ProphetDeathCauseGroup.SUPERNATURAL,
                    reason + " is a supernatural death for the Prophet");
        }
        check(SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.SACK_GHOST_CONDEMNED)
                        && !SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.SOUL_DEVOUR)
                        && !SparkTraitsApi.isTerminalDeathReason(SparkDlcDeathReasons.SACK_GHOST_PARASITE),
                "only the realm's verdict is trait-terminal");
        check(SackGhostTrueDamage.pierces(SaviorRules.PISTOL_DEATH_REASON)
                        && SackGhostTrueDamage.pierces(SaviorRules.LIGHTSABER_DEATH_REASON)
                        && !SackGhostTrueDamage.pierces(GameConstants.DeathReasons.KNIFE)
                        && !SackGhostTrueDamage.pierces(GameConstants.DeathReasons.GUN)
                        && !SackGhostTrueDamage.pierces(null),
                "true damage is the Savior's two weapons (and the Ceremonial Sword), never a knife or a gun");
        context.complete();
    }

    // ---- Pure rules / 纯规则 ----

    /**
     * Stage thresholds, the stage a fear earns, the erosion, the drain, the draw and the realm numbers.
     * 阶段门槛、恐惧对应的阶段、侵蚀、削减、抽取与里世界的数值。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRulesAreTheSpecsNumbers(TestContext context) {
        check(SackGhostRules.stageThreshold(2, 1) == 180 && SackGhostRules.stageThreshold(3, 1) == 440
                && SackGhostRules.stageThreshold(4, 1) == 800, "the floors 180 / 440 / 800 with few players");
        check(SackGhostRules.stageThreshold(2, 12) == 192 && SackGhostRules.stageThreshold(3, 12) == 440
                && SackGhostRules.stageThreshold(4, 12) == 800, "12 players: 192 / 440 / 800");
        check(SackGhostRules.stageThreshold(2, 20) == 320 && SackGhostRules.stageThreshold(3, 20) == 720
                && SackGhostRules.stageThreshold(4, 20) == 1280, "20 players: 320 / 720 / 1280");
        check(SackGhostRules.stageThreshold(4, 500) == 64 * 128 && SackGhostRules.stageThreshold(2, -3) == 180
                && SackGhostRules.stageThreshold(1, 20) == 0 && SackGhostRules.stageThreshold(5, 20) == 0,
                "the player count is clamped to 1..128; other stages need nothing");
        check(SackGhostRules.stageForFear(0.0, 20) == 1 && SackGhostRules.stageForFear(319.9, 20) == 1
                        && SackGhostRules.stageForFear(320.0, 20) == 2 && SackGhostRules.stageForFear(719.9, 20) == 2
                        && SackGhostRules.stageForFear(720.0, 20) == 3 && SackGhostRules.stageForFear(1280.0, 20) == 4
                        && SackGhostRules.stageForFear(1.0E9, 20) == 4 && SackGhostRules.stageForFear(Double.NaN, 20) == 1
                        && SackGhostRules.stageForFear(-5.0, 20) == 1,
                "a threshold is inclusive; NaN and negative fear are stage 1");
        check(near(SackGhostRules.stageProgress(1, 160.0, 20), 0.5F) && SackGhostRules.stageProgress(4, 0.0, 20) == 1.0F
                && near(SackGhostRules.stageProgress(2, 520.0, 20), 0.5F), "progress toward the next stage");

        check(SackGhostRules.erosionRange(1) == 30.0 && SackGhostRules.erosionRange(2) == 40.0
                && SackGhostRules.erosionRange(3) == 50.0 && SackGhostRules.erosionRange(4) == 50.0
                && SackGhostRules.erosionBaseMood(1) == 0.00032 && SackGhostRules.erosionBaseMood(4) == 0.00092,
                "the erosion table");
        check(SackGhostRules.erosionProximity(0.0, 30.0, false) == 1.0
                        && near((float) SackGhostRules.erosionProximity(15.0, 30.0, false), (float) Math.pow(0.5, 1.5))
                        && SackGhostRules.erosionProximity(30.0, 30.0, false) == 0.0
                        && SackGhostRules.erosionProximity(200.0, 50.0, true) == 0.5
                        && SackGhostRules.erosionProximity(0.0, 50.0, true) == 1.0,
                "proximity is (1 - d / range) ^ 1.5, floored at 0.5 in the realm");
        check(SackGhostRules.erosionGaze(true) == 1.8 && SackGhostRules.erosionGaze(false) == 1.0, "the gaze is x1.8");
        check(near(SackGhostRules.erosionSanPoints(1, 0.0, false, false), 0.032F * 1.3F)
                        && near(SackGhostRules.erosionSanPoints(1, 0.0, true, false), 0.032F * 1.3F * 1.8F)
                        && SackGhostRules.erosionSanPoints(1, 30.0, true, false) == 0.0F
                        && SackGhostRules.erosionSanPoints(1, 99.0, true, false) == 0.0F
                        && near(SackGhostRules.erosionSanPoints(4, 999.0, false, true), 0.092F * 1.3F * 0.5F),
                "one erosion tick: base x 100 x 1.3 x proximity x gaze, world-wide in the realm");

        check(near(SackGhostRules.requestedMoodLoss(10.0F, false), 0.13F)
                        && near(SackGhostRules.requestedMoodLoss(10.0F, true), 0.1625F)
                        && near(SackGhostRules.moodAfterDrain(1.0F, 10.0F, false), 0.87F)
                        && SackGhostRules.moodAfterDrain(0.05F, 50.0F, true) == 0.0F,
                "a drain is points x 1.3 (x 1.25 in the realm) / 100 and never goes below 0");
        check(near(SackGhostRules.actualSanLoss(1.0F, 0.87F), 13.0F) && SackGhostRules.actualSanLoss(0.2F, 0.5F) == 0.0F
                        && near(SackGhostRules.actualSanLoss(0.2F, -0.5F), 20.0F)
                        && SackGhostRules.actualSanLoss(Float.NaN, 0.0F) == 0.0F,
                "only real loss above 0 counts");
        check(SackGhostRules.canDevour(0.15F) && SackGhostRules.canDevour(0.0F) && !SackGhostRules.canDevour(0.16F)
                && !SackGhostRules.canDevour(Float.NaN) && SackGhostRules.isEmptyMood(0.0F)
                && !SackGhostRules.isEmptyMood(0.01F), "the devour needs 15 SAN or less; a mark needs 0");
        check(SackGhostRules.sanOf(1.0F) == 100 && SackGhostRules.sanOf(0.15F) == 15 && SackGhostRules.sanOf(0.151F) == 16
                && SackGhostRules.sanOf(-0.4F) == 0 && SackGhostRules.sanOf(0.0F) == 0, "SAN as the HUD shows it");

        check(SackGhostRules.drawCooldownSeconds(1) == 49 && SackGhostRules.drawCooldownSeconds(12) == 38
                        && SackGhostRules.drawCooldownSeconds(30) == 20 && SackGhostRules.drawCooldownSeconds(64) == 20
                        && SackGhostRules.drawCooldownTicks(12) == 760
                        && SackGhostRules.DRAW_COOLDOWN_NOMINAL_TICKS == 600,
                "the draw cooldown is max(20, 50 - N) seconds");
        check(SackGhostRules.drawPool(1, false).equals(List.of(GhostArt.VEIL, GhostArt.PUSH, GhostArt.SHROUD))
                        && SackGhostRules.drawPool(1, true).equals(List.of(GhostArt.VEIL, GhostArt.PUSH))
                        && SackGhostRules.drawPool(2, true).equals(
                                List.of(GhostArt.VEIL, GhostArt.PUSH, GhostArt.EFFIGY, GhostArt.ECHO))
                        && SackGhostRules.drawPool(3, false).size() == 7 && SackGhostRules.drawPool(4, false).size() == 8
                        && SackGhostRules.drawPool(4, true).size() == 7 && SackGhostRules.drawPool(0, false).isEmpty(),
                "the draw pool grows by stage and holds Shroud once per round");
        check(GhostArt.VEIL.baseSan() == 32 && GhostArt.PUSH.baseSan() == 20 && GhostArt.SHROUD.baseSan() == 0
                        && GhostArt.EFFIGY.baseSan() == 35 && GhostArt.ECHO.baseSan() == 24 && GhostArt.WAIL.baseSan() == 8
                        && GhostArt.PARASITE.baseSan() == 5 && GhostArt.SEIZE.baseSan() == 30
                        && GhostArt.EFFIGY.stage() == 2 && GhostArt.WAIL.stage() == 3 && GhostArt.SEIZE.stage() == 4
                        && GhostArt.PARASITE.singleTarget() && GhostArt.SEIZE.singleTarget()
                        && !GhostArt.VEIL.singleTarget() && !GhostArt.WAIL.singleTarget(),
                "each art's stage, base SAN and targeting");
        check(SackGhostRules.canReceiveArts(0, 1) && SackGhostRules.canReceiveArts(3, 1)
                && !SackGhostRules.canReceiveArts(4, 1) && !SackGhostRules.canReceiveArts(3, 2)
                && !SackGhostRules.canReceiveArts(0, 0), "at most four arts");
        check(SackGhostRules.consumesOnCast(GhostArt.VEIL, false, true)
                        && !SackGhostRules.consumesOnCast(GhostArt.VEIL, false, false)
                        && !SackGhostRules.consumesOnCast(GhostArt.VEIL, true, true)
                        && !SackGhostRules.consumesOnCast(GhostArt.SHROUD, false, true),
                "a cast consumes on the roll, never in the realm, never the Shroud");
        check(SackGhostRules.artCooldownTicks(GhostArt.SEIZE) == 500 && SackGhostRules.artCooldownTicks(GhostArt.SHROUD) == 600
                && SackGhostRules.SHROUD_DURATION_TICKS == 300 && SackGhostRules.ECHO_WINDOW_TICKS == 160,
                "art cooldowns and windows");
        check(SackGhostRules.wailSlowAmplifier(0) == 0 && SackGhostRules.wailSlowAmplifier(39) == 0
                && SackGhostRules.wailSlowAmplifier(40) == 1 && SackGhostRules.wailSlowAmplifier(80) == 2
                && SackGhostRules.wailSlowAmplifier(1000) == 2, "the Wail's slow grows to II");

        check(SackGhostRules.realmDurationTicks(3) == 600 && SackGhostRules.realmDurationTicks(4) == 800
                        && !SackGhostRules.realmUnlocked(2) && SackGhostRules.realmUnlocked(3)
                        && SackGhostRules.REALM_COOLDOWN_TICKS == 2400 && SackGhostRules.ESCAPE_COOLDOWN_TICKS == 3000
                        && SackGhostRules.ESCAPE_DURATION_TICKS == 240,
                "realm 600 / 800 ticks from stage 3, cooldown 2400; substitute death 3000 / 240");
        check(SackGhostRules.realmMeleeSan(3) == 50 && SackGhostRules.realmMeleeSan(4) == 70
                        && SackGhostRules.realmMeleeVirtualDamage(3) == 10 && SackGhostRules.realmMeleeVirtualDamage(4) == 14
                        && SackGhostRules.toVirtualDamage(1) == 1 && SackGhostRules.VIRTUAL_HEALTH == 20
                        && !SackGhostRules.realmMeleeUnlocked(39) && SackGhostRules.realmMeleeUnlocked(40),
                "realm melee 50 / 70 SAN, 10 / 14 of 20 virtual health, locked for 40 ticks");
        check(SackGhostRules.inRealmPressureRange(225.0) && !SackGhostRules.inRealmPressureRange(225.01)
                        && SackGhostRules.gunThreat(true, 100.0, true, true) == 2
                        && SackGhostRules.gunThreat(true, 100.0, true, false) == 1
                        && SackGhostRules.gunThreat(true, 100.0, false, false) == 0
                        && SackGhostRules.gunThreat(true, 225.01, true, true) == 0
                        && SackGhostRules.gunThreat(false, 1.0, true, true) == 0,
                "pressure and gun warning within 15 blocks; a held gun is threat 2, a carried one 1");
        check(SackGhostRules.MELEE_REACH == 3.3 && SackGhostRules.HIT_INTERVAL_TICKS == 20
                && SackGhostRules.DEVOUR_REWARD == 50 && SackGhostRules.MAX_ART_ITEMS == 4
                && SackGhostRules.MAX_MARKS == 128 && SackGhostRules.MAX_TARGET_MOODS == 64, "melee and caps");
        context.complete();
    }

    // ---- Components / 组件 ----

    /**
     * The Sack Ghost's own component: begin, fear and stages, counters, the realm timer, marks, virtual health, the
     * target line, the sync packet, what is saved and the clear.
     * 布袋鬼自己的组件：启动、恐惧与阶段、计数、里世界计时、标记、虚拟血量、目标行、同步包、保存内容与清空。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theGhostComponentKeepsSyncsAndClearsItsState(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("sg_state", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity mirror = stage.join("sg_mirror", WatheRoles.CIVILIAN, 2.0, 0.0);
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            check(!state.started() && state.stage() == 0 && state.addFear(500.0F) == 0 && state.fear() == 0.0F,
                    "a component nobody started counts no fear");

            state.begin(20);
            check(state.started() && state.stage() == 1 && state.population() == 20 && state.fear() == 0.0F
                    && state.drawCooldown() == 600 && state.announcedStage() == 1, "begin: stage 1, 30 s draw cooldown");
            check(state.addFear(319.0F) == 1 && state.addFear(1.0F) == 2 && state.addFear(-5.0F) == 2
                    && state.addFear(Float.NaN) == 2 && near(state.fear(), 320.0F), "320 fear is stage 2 with 20 players");
            check(state.addFear(2000.0F) == 4 && state.stage() == 4 && state.announcedStage() == 1,
                    "fear can skip stages; announcing is the ticker's");
            state.setStage(2);
            check(state.addFear(0.5F) == 4, "the stage follows the fear again on the next gain");

            state.set(Counter.HIT_COOLDOWN, 2);
            check(!state.tickDown(Counter.HIT_COOLDOWN) && state.hitCooldown() == 1
                            && state.tickDown(Counter.HIT_COOLDOWN) && state.hitCooldown() == 0
                            && !state.tickDown(Counter.HIT_COOLDOWN),
                    "a counter answers true on the tick it reaches 0, once");
            state.setEscapeCooldown(3000);
            state.setEscapeRemaining(240);
            state.setShroudRemaining(300);
            state.setEchoRemaining(160);
            state.setRealmCooldown(-7);
            check(state.escapeCooldown() == 3000 && state.escapeRemaining() == 240 && state.shroudRemaining() == 300
                    && state.echoRemaining() == 160 && state.realmCooldown() == 0, "named counters, floored at 0");

            check(!state.realmOpen() && !SackGhostRealmService.isOpen(ghost) && !state.advanceRealm(), "no realm yet");
            state.openRealm(3);
            check(state.realmOpen() && SackGhostRealmService.isOpen(ghost) && state.realmDuration() == 3
                    && state.realmRemaining() == 3 && state.realmElapsed() == 0, "an open realm");
            check(!state.advanceRealm() && !state.advanceRealm() && state.realmElapsed() == 2 && state.advanceRealm()
                    && !state.realmOpen() && state.realmElapsed() == 3, "the realm timer ends on its last tick");
            state.openRealm(800);
            state.advanceRealm();

            UUID a = UUID.nameUUIDFromBytes("a".getBytes(StandardCharsets.UTF_8));
            check(state.mark(a) && !state.mark(a) && state.isMarked(a) && state.markCount() == 1, "a mark, once");
            for (int i = 0; i < 200; i++) {
                state.mark(UUID.nameUUIDFromBytes(("m" + i).getBytes(StandardCharsets.UTF_8)));
            }
            check(state.markCount() == 128 && state.marks().size() == 128 && state.marks().iterator().next().equals(a),
                    "at most 128 marks, in marking order");
            check(state.unmark(a) && state.markCount() == 127, "a mark can be lifted");
            check(state.virtualHealth(a) == 20 && state.damageVirtualHealth(a, 14) == 6
                    && state.damageVirtualHealth(a, 14) == 0 && state.virtualHealth(a) == 0, "virtual health 20, no regen");

            Map<Integer, TargetMood> moods = new LinkedHashMap<>();
            for (int i = 0; i < 100; i++) {
                moods.put(1000 + i, i % 2 == 0 ? new TargetMood(i, 0) : new TargetMood(-1, i));
            }
            state.setTargetMoods(moods);
            check(state.targetMoods().size() == 64 && state.targetMood(1000).san() == 0
                            && state.targetMood(1002).hasRealMood() && !state.targetMood(1001).hasRealMood()
                            && state.targetMood(1001).virtualHealth() == 1 && state.targetMood(1063).virtualHealth() == 20
                            && state.targetMood(1064) == null,
                    "the target line holds 64 enemies; virtual health is capped at 20");
            state.setThreat(2, true);
            state.setShroudDrawn(true);
            state.setClockPaused(true);
            state.setBody(77, new Vec3d(1.0, 2.0, 3.0), 90.0F);
            state.setEcho(new Vec3d(4.0, 5.0, 6.0), stage.world.getRegistryKey(), true);

            SackGhostComponent copy = SackGhostComponent.KEY.get(mirror);
            RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), stage.world.getRegistryManager());
            state.writeSyncPacket(buf, ghost);
            copy.applySyncPacket(buf);
            check(buf.readableBytes() == 0, "the sync packet is read to its end");
            check(copy.stage() == 4 && near(copy.fear(), state.fear()) && copy.population() == 20
                            && copy.drawCooldown() == 600 && copy.escapeCooldown() == 3000 && copy.escapeRemaining() == 240
                            && copy.shroudRemaining() == 300 && copy.echoRemaining() == 160 && copy.realmRemaining() == 799
                            && copy.realmDuration() == 800 && copy.realmElapsed() == 1 && copy.threat() == 2
                            && copy.bodyThreat() && copy.shroudDrawn() && copy.clockPaused() && copy.markCount() == 127
                            && copy.targetMoods().equals(state.targetMoods()),
                    "the owner's client receives every synced field");
            check(copy.marks().isEmpty() && copy.bodyEntityId() == -1 && copy.echoOrigin() == null,
                    "marks, the body and the echo origin stay on the server");
            copy.clientTick();
            check(copy.drawCooldown() == 600 && copy.realmElapsed() == 1, "a paused clock stops the client's countdown");
            state.setClockPaused(false);
            RegistryByteBuf second = new RegistryByteBuf(Unpooled.buffer(), stage.world.getRegistryManager());
            state.writeSyncPacket(second, ghost);
            copy.applySyncPacket(second);
            copy.clientTick();
            check(copy.drawCooldown() == 599 && copy.realmRemaining() == 798 && copy.realmElapsed() == 2,
                    "the client counts down between two syncs");
            check(state.shouldSyncWith(ghost) && !state.shouldSyncWith(mirror), "synced to its owner only");

            NbtCompound saved = new NbtCompound();
            state.writeToNbt(saved, stage.world.getRegistryManager());
            copy.readFromNbt(saved, stage.world.getRegistryManager());
            check(copy.stage() == 4 && near(copy.fear(), state.fear()) && copy.population() == 20
                            && copy.drawCooldown() == 600 && copy.escapeCooldown() == 3000 && copy.shroudDrawn()
                            && copy.announcedStage() == 4,
                    "a relog keeps the stage, the fear, the population, the cooldowns and the Shroud draw");
            check(!copy.realmOpen() && copy.realmDuration() == 0 && copy.escapeRemaining() == 0
                            && copy.shroudRemaining() == 0 && copy.echoRemaining() == 0 && copy.threat() == 0
                            && copy.targetMoods().isEmpty() && copy.markCount() == 0,
                    "and drops the realm, the shade, the windows, the threat and the target line");
            state.closeRealm();
            check(!state.realmOpen() && state.realmDuration() == 0 && state.realmElapsed() == 0, "a closed realm");

            state.clear();
            copy.clear();
            NbtCompound blank = new NbtCompound();
            state.writeToNbt(blank, stage.world.getRegistryManager());
            check(!state.started() && state.fear() == 0.0F && state.drawCooldown() == 0 && state.markCount() == 0
                            && state.marks().isEmpty() && state.targetMoods().isEmpty() && !state.shroudDrawn()
                            && state.bodyEntityId() == -1 && state.bodyOrigin() == null && state.echoOrigin() == null
                            && state.virtualHealth(a) == 20 && blank.isEmpty(),
                    "clear leaves a component nobody started, which saves nothing");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The form flags (synced to everyone) and the victim's state (synced to the victim), and the clears on role
     * assignment and Wathe's reset.
     * 形态标记（同步给所有人）与受害者状态（同步给受害者），以及身份分配与 Wathe 重置时的清空。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void formsAndVictimStateSyncAndClear(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("sg_form", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity other = stage.join("sg_other", WatheRoles.CIVILIAN, 2.0, 0.0);
            SackGhostFormComponent form = SackGhostFormComponent.KEY.get(ghost);
            check(SackGhostFormComponent.REALM == 1 && SackGhostFormComponent.SHADE == 2 && SackGhostFormComponent.SHROUD == 4,
                    "the published flag values");
            check(!SackGhostForms.has(ghost, SackGhostFormComponent.ALL) && !SackGhostForms.has(null, 1), "no form");
            check(SackGhostForms.set(ghost, SackGhostFormComponent.REALM) && !SackGhostForms.set(ghost, SackGhostFormComponent.REALM)
                            && SackGhostForms.set(ghost, SackGhostFormComponent.SHROUD) && form.flags() == 5
                            && SackGhostForms.has(ghost, SackGhostFormComponent.REALM) && SackGhostForms.intangible(ghost)
                            && !SackGhostForms.has(ghost, SackGhostFormComponent.SHADE),
                    "set answers whether anything changed");
            check(form.shouldSyncWith(ghost) && form.shouldSyncWith(other), "the form is synced to everyone");
            RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), stage.world.getRegistryManager());
            form.writeSyncPacket(buf, other);
            SackGhostFormComponent.KEY.get(other).applySyncPacket(buf);
            check(SackGhostFormComponent.KEY.get(other).flags() == 5 && buf.readableBytes() == 0, "the mask travels whole");
            SackGhostFormComponent.KEY.get(other).clear();

            SackGhostComponent.KEY.get(ghost).setShroudRemaining(120);
            check(SackGhostForms.breakShroud(ghost) && !SackGhostForms.has(ghost, SackGhostFormComponent.SHROUD)
                            && SackGhostComponent.KEY.get(ghost).shroudRemaining() == 0
                            && SackGhostForms.has(ghost, SackGhostFormComponent.REALM) && !SackGhostForms.breakShroud(ghost),
                    "breaking the Shroud drops its flag and its time, once, and nothing else");
            check(SackGhostForms.clear(ghost, SackGhostFormComponent.REALM) && !SackGhostForms.intangible(ghost)
                    && form.flags() == 0, "clear");

            SackGhostVictimComponent victim = SackGhostVictimComponent.KEY.get(other);
            victim.setVeilTicks(2);
            victim.setSuppressTicks(1);
            victim.setParasiteTicks(3);
            victim.setPressured(true);
            victim.setCondemned(true);
            victim.bumpRealmHitFlash();
            check(victim.shouldSyncWith(other) && !victim.shouldSyncWith(ghost), "the victim's state is its own");
            RegistryByteBuf victimBuf = new RegistryByteBuf(Unpooled.buffer(), stage.world.getRegistryManager());
            victim.writeSyncPacket(victimBuf, other);
            SackGhostVictimComponent seen = SackGhostVictimComponent.KEY.get(ghost);
            seen.applySyncPacket(victimBuf);
            check(seen.veilTicks() == 2 && seen.suppressTicks() == 1 && seen.parasiteTicks() == 3 && seen.pressured()
                    && seen.condemned() && seen.realmHitFlash() == 1 && victimBuf.readableBytes() == 0,
                    "every field of the victim's state travels");
            seen.clientTick();
            check(seen.veilTicks() == 1 && seen.suppressTicks() == 0 && seen.parasiteTicks() == 2, "the client counts down");
            check(victim.tickDown() == SackGhostVictimComponent.SUPPRESS_ENDED
                            && victim.tickDown() == SackGhostVictimComponent.VEIL_ENDED
                            && victim.tickDown() == SackGhostVictimComponent.PARASITE_ENDED && victim.tickDown() == 0
                            && victim.active(),
                    "tickDown names what ended on each tick");

            SackGhostComponent.KEY.get(other).begin(12);
            SackGhostForms.set(other, SackGhostFormComponent.SHADE);
            RoleAssigned.EVENT.invoker().assignRole(other, WatheRoles.CIVILIAN);
            check(!victim.active() && !SackGhostComponent.KEY.get(other).started()
                    && SackGhostFormComponent.KEY.get(other).flags() == 0, "a role assignment clears all three");
            seen.setPressured(true);
            SackGhostComponent.KEY.get(ghost).begin(12);
            SackGhostForms.set(ghost, SackGhostFormComponent.SHROUD);
            ResetPlayer.EVENT.invoker().onReset(ghost);
            check(!seen.active() && !SackGhostComponent.KEY.get(ghost).started() && form.flags() == 0,
                    "Wathe's reset clears all three");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Payloads / 数据包 ----

    /**
     * The realm payload and the effect payload: wire round trip, the cancel form, the cap of 8 parameters, and the
     * order of the twelve effects, which is the wire format.
     * 里世界数据包与特效数据包：线路往返、取消形式、8 个参数的上限，以及十二种特效的顺序（即线路格式）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePayloadsRoundTrip(TestContext context) {
        ServerWorld world = context.getWorld();
        check(List.of(SackGhostEffect.values()).equals(List.of(SackGhostEffect.VEIL, SackGhostEffect.PUSH,
                        SackGhostEffect.EFFIGY, SackGhostEffect.ECHO_DEPART, SackGhostEffect.ECHO_RETURN,
                        SackGhostEffect.WAIL, SackGhostEffect.PARASITE, SackGhostEffect.SEIZE, SackGhostEffect.ESCAPE,
                        SackGhostEffect.REALM_DEPART, SackGhostEffect.REALM_RETURN, SackGhostEffect.REALM_HIT))
                        && SackGhostEffect.byOrdinal(11) == SackGhostEffect.REALM_HIT && SackGhostEffect.byOrdinal(12) == null
                        && SackGhostEffect.byOrdinal(-1) == null && "echo_depart".equals(SackGhostEffect.ECHO_DEPART.id()),
                "twelve effects in the published order");

        SackGhostEffectS2CPayload effect = new SackGhostEffectS2CPayload(SackGhostEffect.REALM_HIT,
                new Vec3d(1.5, -2.25, 300.125), 16, new float[]{41.0F, 7.0F, 1.0F});
        RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        SackGhostEffectS2CPayload.CODEC.encode(buf, effect);
        SackGhostEffectS2CPayload read = SackGhostEffectS2CPayload.CODEC.decode(buf);
        check(buf.readableBytes() == 0 && read.equals(effect) && read.effect() == SackGhostEffect.REALM_HIT
                        && read.origin().equals(new Vec3d(1.5, -2.25, 300.125)) && read.duration() == 16
                        && read.params().length == 3 && read.entityId(0) == 41 && read.entityId(1) == 7
                        && read.param(2, 0.0F) == 1.0F && read.entityId(5) == -1 && !read.cancels(),
                "the effect payload round-trips");
        SackGhostEffectS2CPayload wide = new SackGhostEffectS2CPayload(SackGhostEffect.PARASITE, Vec3d.ZERO, -4,
                new float[]{1, 2, 3, 4, 5, 6, 7, 8, 9, 10});
        check(wide.params().length == SackGhostEffectS2CPayload.MAX_PARAMS && wide.cancels() && wide.duration() == 0
                && new SackGhostEffectS2CPayload(SackGhostEffect.VEIL, Vec3d.ZERO, 60, null).params().length == 0,
                "at most 8 parameters; a duration of 0 cancels");
        RegistryByteBuf wideBuf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        SackGhostEffectS2CPayload.CODEC.encode(wideBuf, wide);
        check(SackGhostEffectS2CPayload.CODEC.decode(wideBuf).equals(wide), "the capped payload round-trips");
        check("sparkdlc:sack_ghost_effect".equals(SackGhostEffectS2CPayload.ID.id().toString())
                && "sparkdlc:sack_ghost_realm".equals(SackGhostRealmS2CPayload.ID.id().toString()), "the payload ids");

        SackGhostRealmS2CPayload realm = new SackGhostRealmS2CPayload(123, 580, 800, 4);
        RegistryByteBuf realmBuf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        SackGhostRealmS2CPayload.CODEC.encode(realmBuf, realm);
        check(SackGhostRealmS2CPayload.CODEC.decode(realmBuf).equals(realm) && realmBuf.readableBytes() == 0
                        && realm.open() && !SackGhostRealmS2CPayload.closed(123).open()
                        && SackGhostRealmS2CPayload.closed(123).ownerEntityId() == 123,
                "the realm payload round-trips; remaining 0 closes");
        context.complete();
    }

    // ---- Targets, mood, clock / 目标、心情值、时钟 ----

    /**
     * The role's powers reach whoever is not on the killers' side; an art reaches whoever its holder may affect, and
     * the holder's role is never part of the question.
     * 职业能力作用于不属于杀手一方的人；诡物作用于其持有者可影响的人，持有者的职业从不参与判断。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void targetsNeverReadTheArtHoldersRole(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("sg_ghost", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("sg_civilian", WatheRoles.CIVILIAN, 2.0, 0.0);
            ServerPlayerEntity killer = stage.join("sg_killer", WatheRoles.KILLER, 0.0, 2.0);
            ServerPlayerEntity servant = stage.join("sg_servant", SparkDlcRoles.remiliaServant(), 2.0, 2.0);
            ServerPlayerEntity watcher = stage.join("sg_watcher", WatheRoles.CIVILIAN, -2.0, 0.0);
            GameWorldComponent game = stage.game;

            check(SackGhostTargets.roleEnemy(ghost, civilian, game), "a civilian is the ghost's enemy");
            check(!SackGhostTargets.roleEnemy(ghost, killer, game) && !SackGhostTargets.roleEnemy(ghost, servant, game),
                    "a killer and Remilia's servant are not");
            check(!SackGhostTargets.roleEnemy(ghost, ghost, game) && !SackGhostTargets.roleEnemy(ghost, null, game),
                    "never itself, never nobody");

            // An art in a civilian's hand works on the ghost and on a killer; in the ghost's hand, on a civilian.
            // 平民手里的诡物对布袋鬼与杀手有效；布袋鬼手里的诡物对平民有效。
            for (GhostArt art : GhostArt.values()) {
                check(SackGhostTargets.artTarget(civilian, ghost, game, art)
                                && SackGhostTargets.artTarget(civilian, killer, game, art)
                                && SackGhostTargets.artTarget(ghost, civilian, game, art)
                                && SackGhostTargets.artTarget(killer, civilian, game, art),
                        art + " reaches its target whoever holds it");
                check(!SackGhostTargets.artTarget(civilian, civilian, game, art)
                        && !SackGhostTargets.artTarget(civilian, null, game, art), art + " never targets its holder");
            }
            check(SackGhostTargets.artTarget(civilian, ghost, game) && SackGhostTargets.artActionId(GhostArt.SEIZE)
                            .equals(SackGhostTargets.ART_DIRECT_ACTION_ID)
                            && SackGhostTargets.artActionId(GhostArt.PARASITE).equals(SackGhostTargets.ART_DIRECT_ACTION_ID)
                            && SackGhostTargets.artActionId(GhostArt.WAIL).equals(SackGhostTargets.ART_ACTION_ID)
                            && SparkFactionApi.isDirectPlayerSkill(SackGhostTargets.ART_DIRECT_ACTION_ID)
                            && !SparkFactionApi.isDirectPlayerSkill(SackGhostTargets.ART_ACTION_ID)
                            && !SparkFactionApi.isDirectPlayerSkill(SackGhostTargets.HAUNT_ACTION_ID),
                    "only the two single-target arts are direct skills");

            watcher.changeGameMode(GameMode.SPECTATOR);
            check(!SackGhostTargets.roleEnemy(ghost, watcher, game) && !SackGhostTargets.artTarget(civilian, watcher, game)
                    && !SackGhostTargets.participant(ghost, watcher, game), "a spectator is nobody's target");
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().add(civilian.getUuid());
            check(!GameFunctions.isPlayerPlayingAndAlive(civilian) && !SackGhostTargets.roleEnemy(ghost, civilian, game)
                    && !SackGhostTargets.artTarget(killer, civilian, game), "nor is a dead player");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The drain: the SAN really removed from a real-mood civilian, never below 0, and nothing from a fake-mood
     * target or the Savior.
     * 削减：从有真实心情值的平民身上实际削掉的 SAN，绝不低于 0；对伪装情绪的目标与救世主无效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDrainRemovesRealSanAndStopsAtZero(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("sg_drainer", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("sg_real", WatheRoles.CIVILIAN, 2.0, 0.0);
            ServerPlayerEntity killer = stage.join("sg_fake", WatheRoles.KILLER, 0.0, 2.0);
            ServerPlayerEntity savior = stage.join("sg_savior", SparkDlcRoles.savior(), 2.0, 2.0);
            check(SackGhostMood.hasRealMood(civilian) && !SackGhostMood.hasRealMood(killer)
                    && !SackGhostMood.hasRealMood(savior) && !SackGhostMood.hasRealMood(ghost)
                    && !SackGhostMood.hasRealMood(null), "only the civilian has a mood to drain");

            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(civilian);
            mood.setMood(1.0F);
            float removed = SackGhostMood.drain(ghost, civilian, 10.0F, false);
            check(near(removed, 13.0F) && near(mood.getMood(), 0.87F) && near(SackGhostMood.mood(civilian), 0.87F),
                    "10 points remove 13 SAN: " + removed + ", mood " + mood.getMood());
            removed = SackGhostMood.drain(ghost, civilian, 10.0F, true);
            check(near(removed, 16.25F) && near(mood.getMood(), 0.7075F), "16.25 SAN in the realm: " + removed);
            check(SackGhostMood.drain(ghost, civilian, 0.0F, false) == 0.0F
                    && SackGhostMood.drain(ghost, civilian, -3.0F, false) == 0.0F
                    && SackGhostMood.drain(ghost, civilian, Float.NaN, false) == 0.0F && near(mood.getMood(), 0.7075F),
                    "a request that is not positive removes nothing");
            removed = SackGhostMood.drain(ghost, civilian, 1000.0F, false);
            check(near(removed, 70.75F) && mood.getMood() == 0.0F, "the mood stops at 0: removed " + removed);
            check(SackGhostMood.drain(ghost, civilian, 50.0F, true) == 0.0F && mood.getMood() == 0.0F,
                    "nothing is left to remove");
            mood.setMood(-0.5F);
            check(SackGhostMood.drain(ghost, civilian, 50.0F, false) == 0.0F && near(mood.getMood(), -0.5F),
                    "a mood below 0 is left alone");

            float killerMood = PlayerMoodComponent.KEY.get(killer).getMood();
            float saviorMood = PlayerMoodComponent.KEY.get(savior).getMood();
            check(SackGhostMood.drain(ghost, killer, 50.0F, true) == 0.0F
                            && PlayerMoodComponent.KEY.get(killer).getMood() == killerMood
                            && SackGhostMood.drain(ghost, savior, 50.0F, true) == 0.0F
                            && PlayerMoodComponent.KEY.get(savior).getMood() == saviorMood,
                    "a fake-mood target and the Savior lose nothing");

            // The drain does not ask who holds what: a civilian's art drains the ghost's enemy the same way.
            // 削减不问谁持有什么：平民的诡物以同样的方式削减。
            mood.setMood(0.5F);
            check(near(SackGhostMood.drain(killer, civilian, 20.0F, false), 26.0F) && near(mood.getMood(), 0.24F),
                    "the source's role is not part of the drain");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The clock stands still outside an ACTIVE round; the two forced-cooldown stores belong to a started Sack Ghost
     * and write its counters.
     * 没有 ACTIVE 回合时时钟停走；两个强制冷却存储只属于已启动的布袋鬼，并写入其计数。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theClockAndTheForcedCooldownStores(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity ghost = stage.join("sg_clock", SparkDlcRoles.sackGhost(), 0.0, 0.0);
            ServerPlayerEntity civilian = stage.join("sg_idle", WatheRoles.CIVILIAN, 2.0, 0.0);
            AntiFastRoundComponent safeTime = AntiFastRoundComponent.KEY.get(stage.world.getScoreboard());
            if (!safeTime.hasOpenWindow()) {
                check(!SackGhostClock.paused(ghost), "the clock runs in an ACTIVE round");
            }
            stage.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            check(SackGhostClock.paused(ghost), "the clock stands still outside an ACTIVE round");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            check(slot(ghost, SackGhostRules.DRAW_SKILL_ID) == null && slot(ghost, SackGhostRules.REALM_SKILL_ID) == null,
                    "no slot before the round started the ghost");
            SackGhostComponent state = SackGhostComponent.KEY.get(ghost);
            state.begin(12);
            SackGhostComponent.KEY.get(civilian).begin(12);
            CooldownSlot draw = slot(ghost, SackGhostRules.DRAW_SKILL_ID);
            CooldownSlot realm = slot(ghost, SackGhostRules.REALM_SKILL_ID);
            check(draw != null && draw.remainingTicks() == 760 && draw.nominalTicks().orElse(-1) == 600,
                    "the draw slot: 38 s left with 12 players, a 30 s nominal");
            check(realm != null && realm.remainingTicks() == 0 && realm.nominalTicks().orElse(-1) == 2400,
                    "the realm slot: a 120 s nominal");
            check(slot(civilian, SackGhostRules.DRAW_SKILL_ID) == null && slot(civilian, SackGhostRules.REALM_SKILL_ID) == null,
                    "another role has neither slot, whatever its component says");
            check(ForcedCooldowns.raise(ghost, draw, 2000) && state.drawCooldown() == 2000
                    && ForcedCooldowns.raise(ghost, realm, 900) && state.realmCooldown() == 900,
                    "a forced cooldown writes the counters");
            state.openRealm(600);
            check(slot(ghost, SackGhostRules.REALM_SKILL_ID) == null && slot(ghost, SackGhostRules.DRAW_SKILL_ID) != null,
                    "an open realm is never forced");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Harness / 测试支架 ----

    private static @Nullable CooldownSlot slot(ServerPlayerEntity player, net.minecraft.util.Identifier id) {
        return ForcedCooldowns.slots(player, CooldownKind.ROLE_SKILL).stream()
                .filter(candidate -> id.equals(candidate.id())).findFirst().orElse(null);
    }

    private static boolean near(float actual, float expected) {
        return Math.abs(actual - expected) <= EPSILON;
    }

    /**
     * A faked ACTIVE round with fake connected players, as {@code RemiliaGameTest}'s: everything it changed is put
     * back by {@link #restore}.
     * 伪造的 ACTIVE 回合与伪造的在线玩家，与 {@code RemiliaGameTest} 的相同：它改动的一切都由 {@link #restore} 还原。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        ServerPlayerEntity join(String name, Role role, double east, double south) {
            ServerPlayerEntity player = newPlayer(world, name);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        void restore() {
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                SackGhostComponent.KEY.get(player).clear();
                SackGhostFormComponent.KEY.get(player).clear();
                SackGhostVictimComponent.KEY.get(player).clear();
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
        }
    }

    /** Vanilla's list of online players ({@code PlayerManager#getPlayerList}). / 原版在线玩家列表。 */
    @SuppressWarnings("unchecked")
    private static List<ServerPlayerEntity> playerList(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player list: " + e);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-sack-ghost-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new SilentNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing. / 不发送任何数据包。 */
    private static final class SilentNetworkHandler extends ServerPlayNetworkHandler {
        SilentNetworkHandler(ServerPlayerEntity player) {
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
