package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.client.role.killer.remiliaservant.RemiliaServantInstinctRules;
import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapSecurityMonitorBlockEntity;
import dev.caecorthus.sparkdlc.compat.mapcontent.MapSecurityMonitorViewing;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.component.WraithRoundComponent;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownKind;
import dev.caecorthus.sparkdlc.cooldown.api.CooldownSlot;
import dev.caecorthus.sparkdlc.cooldown.api.ForcedCooldowns;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.item.m67.M67ShopService;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatReviveWorldComponent;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaComponent;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaConversionService;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaDeathCauseService;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules.CorpseClick;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantComponent;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantEnvironment;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantLifeService;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantRules;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantRules.Fear;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanMomentService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanRules;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadRules;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithSettings;
import dev.caecorthus.sparkdlc.role.special.wraith.conversion.WraithConversion;
import dev.caecorthus.sparkdlc.role.special.wraith.runtime.WraithLifecycle;
import dev.caecorthus.sparkdlc.round.revive.RevivalOfferPackets;
import dev.caecorthus.sparkdlc.round.revive.RevivalOffers;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.civilian.impostor.ImpostorTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.caecorthus.sparkdlc.trait.effective.EffectiveWinService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.PsychoType;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.message.MessageType;
import net.minecraft.network.message.SentMessage;
import net.minecraft.network.message.SignedMessage;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.CustomPayloadC2SPacket;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.network.packet.s2c.play.ChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.ProfilelessChatMessageS2CPacket;
import net.minecraft.network.packet.s2c.play.SetCameraEntityS2CPacket;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 蕾米莉亚 Remilia and 大小姐的仆从 Remilia's Servant (owner 2026-12-09, StarRailExpress crossover killers), the server
 * half: their registration (Remilia from 12 players, the servant never dealt), every decision as a pure rule, the
 * death-cause change on a corpse (only what the corpse shows changes; the recorded reason and {@code DeathCause.last}
 * stay) and every other click on a corpse doing nothing, the mark a kill of hers leaves (cooldown at the kill, the rise
 * 30 s later) with its exclusions, the accepted rise (a servant at the body with no coins, one knife and a tablet, 180 s
 * to live), a refusal and an offer that cannot be made, the rise waiting while another revival's question is open, the
 * hold of the marked dead at their corpse until they answer (a monitor view ends at the mark, a client that tracks the
 * corpse late is told the camera again; no player chat, no dead player's voice and no Wraith conversion for them, owner
 * 2026-12-16), the forced-cooldown store, the servant's death when its time is up (once, with its reason, never outside an ACTIVE round
 * and never for another role; a servant held in spectator mode keeps its timer, a dead one loses it), what water and
 * light do, the "cannot use" status locking whoever holds it and nobody else, and StarRailExpress's knife,
 * revolver and grenade shop.
 *
 * <p>The accepted rise is driven as the consent callback drives it: a fake dead player cannot receive the offer screen,
 * so the private answer is reached by reflection (production keeps it private and the rules forbid a test-only
 * accessor), as {@code CatNecromancerGameTest} does. The harness is that test's.</p>
 *
 * 蕾米莉亚与大小姐的仆从（所有者 2026-12-09，StarRailExpress 联动杀手）的服务端部分：注册（蕾米莉亚 12 人起，仆从从不发放）、作为
 * 纯规则的每项判定、对尸体的死因更改（只改尸体显示的死因；记录的死因与 {@code DeathCause.last} 不变）以及其他任何对尸体的点击都不
 * 起作用、她的击杀留下的标记（冷却从击杀开始、30 秒后站起）及其排除项、被接受的站起（在尸体处成为仆从：没有金币、一把刀和一台平板、
 * 存活 180 秒）、拒绝与无法发出的邀请、另一种复活的邀请未答时站起的等待、被标记的死者在答复之前被固定在尸体处（标记会结束监控画面，较晚才追踪到尸体的客户端会再被告知一次视角；
 * 他收不到玩家聊天、听不到死者说话、也不会转化为冤魂，所有者 2026-12-16）、强制冷却存储、仆从时间耗尽时的死亡（只死一次、带其死因，
 * ACTIVE 回合之外与其他职业绝不致死；被留在旁观模式的仆从保留计时，已死亡的仆从失去计时）、
 * 水与光照的效果、“无法使用”状态锁住任何带有它的人而不锁其他人，以及与残月相同、卖刀、左轮与手雷的商店。被接受的站起按确认回调的方式驱动：假死者收不到
 * 确认界面，因此通过反射进入私有的答复方法（生产代码保持其私有，规则又禁止只为测试添加访问器），与 {@code CatNecromancerGameTest}
 * 相同。测试支架沿用该测试。
 */
public final class RemiliaGameTest implements FabricGameTest {
    private static final String CHANGED_KEY = "message.sparkdlc.remilia.death_cause.changed";
    private static final String CONVERTED_KEY = "message.sparkdlc.remilia.converted";
    private static final String MARKED_KEY = "message.sparkdlc.remilia_blood_servant.marked";
    private static final String RISEN_KEY = "message.sparkdlc.remilia_blood_servant.risen";
    private static final String WATER_KEY = "message.sparkdlc.remilia_blood_servant.water";
    private static final String LIGHT_KEY = "message.sparkdlc.remilia_blood_servant.light";

    /** Every death Wathe committed while a {@link Stage} was open. / {@link Stage} 打开期间 Wathe 落定的每一次死亡。 */
    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    // ---- Registration / 注册 ----

    /**
     * Both are Wathe-native killers; Remilia is drawn only from 12 players, the servant never.
     * 两者都是 Wathe 原生杀手；蕾米莉亚 12 人起才抽取，仆从从不抽取。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void bothAreKillersAndOnlyRemiliaIsDealt(TestContext context) {
        ServerWorld world = context.getWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        for (Role role : List.of(SparkDlcRoles.remilia(), SparkDlcRoles.remiliaServant())) {
            check(WatheRoles.ROLES.contains(role) && !WatheRoles.SPECIAL_ROLES.contains(role), "an ordinary Wathe role");
            check(FactionIds.KILLER.equals(SparkFactionApi.resolveBaseFaction(role)) && role.canUseKiller()
                    && !role.isInnocent(), role.identifier() + " is a killer");
        }
        check(RemiliaRules.isRemilia(SparkDlcRoles.remilia()) && !RemiliaRules.isRemilia(SparkDlcRoles.remiliaServant())
                        && RemiliaServantRules.isServant(SparkDlcRoles.remiliaServant())
                        && !RemiliaServantRules.isServant(SparkDlcRoles.remilia())
                        && !RemiliaRules.isRemilia(WatheRoles.KILLER) && !RemiliaServantRules.isServant(null),
                "each rule class knows its own role alone");
        Role remilia = SparkDlcRoles.remilia();
        check(!remilia.shouldAppear(new RoleSelectionContext(world, game, List.of(), 11, 2, 1, 1))
                        && remilia.shouldAppear(new RoleSelectionContext(world, game, List.of(), 12, 2, 1, 1)),
                "Remilia is drawn from 12 players");
        for (int players : new int[]{1, 12, 24, 64}) {
            check(!SparkDlcRoles.remiliaServant().shouldAppear(
                            new RoleSelectionContext(world, game, List.of(), players, 4, 1, 1)),
                    "the servant is never dealt (" + players + " players)");
        }
        context.complete();
    }

    // ---- Pure rules / 纯规则 ----

    /**
     * The decisions of both roles as pure rules: who a corpse click belongs to, the new cause (never the shown one,
     * always one of the list), who a kill converts, whose voice a held player hears (owner 2026-12-16), the cooldown
     * and the rise tick, the servant's expiry, its shop rows, and what water and light do.
     * 两个职业作为纯规则的判定：尸体点击属于谁、新的死因（绝不是正显示的那个，一定出自列表）、击杀转换谁、被固定的玩家听得到谁说话
     * （所有者 2026-12-16）、冷却与站起时刻、仆从的到期、它的商店条目，以及水与光照的效果。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePureRulesKeepOtherRolesOut(TestContext context) {
        check(RemiliaRules.corpseClick(true, true, true, false, false, false, false, false) == CorpseClick.CHANGE,
                "a living Remilia in an ACTIVE round changes the cause");
        check(RemiliaRules.corpseClick(false, true, true, false, false, false, false, false) == CorpseClick.PASS
                        && RemiliaRules.corpseClick(true, false, true, false, false, false, false, false) == CorpseClick.PASS
                        && RemiliaRules.corpseClick(true, true, false, false, false, false, false, false) == CorpseClick.PASS
                        && RemiliaRules.corpseClick(true, true, true, true, false, false, false, false) == CorpseClick.PASS
                        && RemiliaRules.corpseClick(true, true, true, false, true, false, false, false) == CorpseClick.PASS
                        && RemiliaRules.corpseClick(true, true, true, false, false, true, false, false) == CorpseClick.PASS
                        && RemiliaRules.corpseClick(true, true, true, false, false, false, true, false) == CorpseClick.PASS,
                "another role, no round, a dead or locked Remilia and a hidden corpse all pass");
        check(RemiliaRules.corpseClick(true, true, true, false, false, false, false, true) == CorpseClick.FEARED
                        && RemiliaRules.corpseClick(false, true, true, false, false, false, false, true) == CorpseClick.PASS,
                "Fear answers her alone");

        Random random = new Random(20261209L);
        for (Identifier shown : RemiliaRules.DEATH_CAUSES) {
            Set<Identifier> seen = new HashSet<>();
            for (int i = 0; i < 400; i++) {
                seen.add(RemiliaRules.changedDeathCause(shown, random));
            }
            check(!seen.contains(shown) && seen.size() == RemiliaRules.DEATH_CAUSES.size() - 1
                    && RemiliaRules.DEATH_CAUSES.containsAll(seen), "never the shown cause, any other: " + shown + " " + seen);
        }
        Set<Identifier> fromForeign = new HashSet<>();
        for (int i = 0; i < 400; i++) {
            fromForeign.add(RemiliaRules.changedDeathCause(SparkDlcDeathReasons.CAT_KILLER_EXPIRED, random));
        }
        check(fromForeign.equals(new HashSet<>(RemiliaRules.DEATH_CAUSES)), "a cause outside the list becomes any of it");
        check(RemiliaRules.DEATH_CAUSES.contains(GameConstants.DeathReasons.KNIFE)
                        && RemiliaRules.DEATH_CAUSES.contains(GameConstants.DeathReasons.GUN)
                        && !RemiliaRules.DEATH_CAUSES.contains(SparkDlcDeathReasons.REMILIA_SERVANT_EXPIRED),
                "the list is Wathe's ordinary causes");

        check(RemiliaRules.converts(true, true, false, true, true, false), "her kill of a dead victim, ready");
        check(!RemiliaRules.converts(false, true, false, true, true, false)
                        && !RemiliaRules.converts(true, false, false, true, true, false)
                        && !RemiliaRules.converts(true, true, true, true, true, false)
                        && !RemiliaRules.converts(true, true, false, false, true, false)
                        && !RemiliaRules.converts(true, true, false, true, false, false)
                        && !RemiliaRules.converts(true, true, false, true, true, true),
                "no round, another attacker, herself, a saved victim, a cooldown and an owned death each stop it");
        check(!RemiliaRules.ownedElsewhere(false, false, false, false, false, false)
                        && RemiliaRules.ownedElsewhere(true, false, false, false, false, false)
                        && RemiliaRules.ownedElsewhere(false, true, false, false, false, false)
                        && RemiliaRules.ownedElsewhere(false, false, true, false, false, false)
                        && RemiliaRules.ownedElsewhere(false, false, false, true, false, false)
                        && RemiliaRules.ownedElsewhere(false, false, false, false, true, false)
                        && RemiliaRules.ownedElsewhere(false, false, false, false, false, true),
                "a Lone Walker, a queued Refugee, a Cat Killer, a servant, a Loose End and a Last Stand death are owned");
        check(RemiliaRules.heldCannotHear(true, true, true) && RemiliaRules.heldCannotHear(true, false, false),
                "a held player hears neither the spectators' group nor a speaker who is not alive");
        check(!RemiliaRules.heldCannotHear(true, false, true), "a held player still hears the living nearby");
        check(!RemiliaRules.heldCannotHear(false, true, false), "a player who is not held hears the dead");
        check(RemiliaRules.readyTickAfterConversion(100L, 0L) == 100L + RemiliaRules.CONVERT_COOLDOWN_TICKS
                        && RemiliaRules.readyTickAfterConversion(100L, 9000L) == 9000L
                        && RemiliaRules.CONVERT_COOLDOWN_TICKS == 120 * 20,
                "120 s from the kill, never shortening a longer forced one");
        check(RemiliaRules.riseTick(100L) == 100L + 30 * 20, "the rise is 30 s after the kill");

        check(RemiliaServantRules.expireTick(100L) == 100L + 180 * 20, "a servant lives 180 s");
        check(RemiliaServantRules.expires(true, true, true, 500L, 500L)
                        && !RemiliaServantRules.expires(true, true, true, 500L, 499L)
                        && !RemiliaServantRules.expires(true, true, true, 0L, 500L)
                        && !RemiliaServantRules.expires(false, true, true, 500L, 500L)
                        && !RemiliaServantRules.expires(true, false, true, 500L, 500L)
                        && !RemiliaServantRules.expires(true, true, false, 500L, 500L),
                "only a living servant of an ACTIVE round with a timer that ran out");
        check(RemiliaServantRules.sells("knife") && RemiliaServantRules.sells("revolver")
                        && RemiliaServantRules.sells("grenade") && RemiliaServantRules.sells("blackout")
                        && !RemiliaServantRules.sells("psycho_mode") && !RemiliaServantRules.sells("poison_vial")
                        && !RemiliaServantRules.sells("lockpick") && !RemiliaServantRules.sells(StaticRopeRules.SHOP_ENTRY_ID)
                        && !RemiliaServantRules.sells(M67ShopService.ENTRY_ID) && !RemiliaServantRules.sells(null),
                "StarRailExpress's four: the knife, the revolver, the grenade and the blackout");
        check(RemiliaServantRules.isEnvironmentCheckTick(0L) && RemiliaServantRules.isEnvironmentCheckTick(80L)
                && !RemiliaServantRules.isEnvironmentCheckTick(41L), "every 40 ticks");
        check(RemiliaServantRules.fear(true, false) == Fear.WATER && RemiliaServantRules.fear(true, true) == Fear.WATER
                        && RemiliaServantRules.fear(false, true) == Fear.LIGHT
                        && RemiliaServantRules.fear(false, false) == Fear.NONE,
                "water first, then light");
        check(RemiliaServantRules.brightLight(7, 0, 18000L, false) && !RemiliaServantRules.brightLight(6, 0, 18000L, false)
                        && RemiliaServantRules.brightLight(0, 14, 6000L, false)
                        && !RemiliaServantRules.brightLight(0, 13, 6000L, false)
                        && !RemiliaServantRules.brightLight(0, 15, 13000L, false)
                        && !RemiliaServantRules.brightLight(15, 15, 6000L, true),
                "lamp light above 6, daylight above 13 by day, never in a blackout");
        context.complete();
    }

    // ---- Corpse inspection and death cause / 查验尸体与死因 ----

    /** A role change replaces the body's trait line without granting spectator information.
     *  换身份后更新可见的尸体词条，不授予旁观者权限。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void remiliaSeesDeathTraitsLikeTheCoroner(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity viewer = stage.join("ri_viewer", SparkDlcRoles.remilia(), 0.0, 0.0, null);
            UUID dead = UUID.randomUUID();
            List<Identifier> traits = List.of(ImpostorTrait.ID);
            TraitWorldComponent server = new TraitWorldComponent(stage.world);
            TraitWorldComponent client = new TraitWorldComponent(stage.world);
            server.snapshotDeathTraits(dead, traits);
            server.markUniqueTraitUsed(ImpostorTrait.ID);

            for (Role role : List.of(SparkDlcRoles.remilia(), SparkDlcRoles.remiliaServant(),
                    Noellesroles.CORONER, WatheRoles.KILLER)) {
                stage.game.addRole(viewer, role);
                RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), stage.world.getRegistryManager());
                try {
                    server.writeSyncPacket(buf, viewer);
                    client.applySyncPacket(buf);
                } finally {
                    buf.release();
                }
                boolean inspector = role == SparkDlcRoles.remilia() || role == Noellesroles.CORONER;
                check(client.getDeathTraitSnapshot(dead).equals(inspector ? traits : List.of()),
                        "death traits match the current role " + role.identifier());
                check(!client.isUniqueTraitUsed(ImpostorTrait.ID),
                        "no spectator-only trait information for " + role.identifier());
            }
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Remilia's empty-handed click changes what the corpse shows to another cause of the list and tells her; a click
     * within the one-second gap is consumed and changes nothing (a held right click), and after the gap it changes
     * again (no cooldown the player sees). The reason the death was recorded with and the dead player's {@code DeathCause}
     * stay; the corpse and its owner are otherwise untouched.
     * 蕾米莉亚的空手点击把尸体显示的死因换成列表中的另一个，并告诉她；一秒间隔内的点击被消耗但什么都不改（按住右键），过了间隔又能再改（没有玩家看得见的冷却）。死亡被记录时的死因与死者的
     * {@code DeathCause} 不变；尸体及其主人在其他方面不受影响。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void remiliaChangesTheCauseACorpseShows(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity remilia = stage.join("rd_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, heard);
            ServerPlayerEntity killer = stage.join("rd_killer", WatheRoles.KILLER, 0.0, 2.0, null);
            ServerPlayerEntity dead = stage.join("rd_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            GameFunctions.killPlayer(dead, true, killer, GameConstants.DeathReasons.KNIFE);
            PlayerBodyEntity body = stage.bodyOf(dead);
            check(GameConstants.DeathReasons.KNIFE.equals(body.getDeathReason())
                            && GameConstants.DeathReasons.KNIFE.equals(RemiliaDeathCauseService.recordedReason(body)),
                    "an unchanged corpse shows and records the knife");
            DeathCause real = DeathCause.last(dead);
            check(real != null && GameConstants.DeathReasons.KNIFE.equals(real.weapon()) && real.attacker() == killer,
                    "the death is the killer's knife");

            Identifier shown = body.getDeathReason();
            for (int click = 0; click < 12; click++) {
                heard.clear();
                ActionResult result = useEntity(remilia, body, new EntityHitResult(body));
                Identifier after = body.getDeathReason();
                check(result == ActionResult.SUCCESS && !after.equals(shown) && RemiliaRules.DEATH_CAUSES.contains(after),
                        "click " + click + " shows another cause: " + result + " " + shown + " -> " + after);
                check(heard.equals(List.of(CHANGED_KEY)), "and tells her: " + heard);
                shown = after;
                heard.clear();
                check(useEntity(remilia, body, new EntityHitResult(body)) == ActionResult.SUCCESS
                                && shown.equals(body.getDeathReason()) && heard.isEmpty(),
                        "a click inside the gap is hers and changes nothing: " + body.getDeathReason() + " " + heard);
                // The gap is over. / 间隔已过。
                RemiliaComponent.KEY.get(remilia).setDeathCauseReadyTick(0L);
            }
            check(GameConstants.DeathReasons.KNIFE.equals(RemiliaDeathCauseService.recordedReason(body)),
                    "the recorded reason is still the knife: " + RemiliaDeathCauseService.recordedReason(body));
            DeathCause still = DeathCause.last(dead);
            check(still == real && GameConstants.DeathReasons.KNIFE.equals(still.weapon()) && still.attacker() == killer,
                    "the dead player's DeathCause is untouched");
            check(!body.isRemoved() && stage.bodiesOf(dead).size() == 1 && stage.game.isPlayerDead(dead.getUuid())
                            && stage.game.getRole(dead) == WatheRoles.CIVILIAN
                            && dead.getUuid().equals(body.getPlayerUuid()),
                    "the corpse, its owner and the owner's role are as they were");
            check(RemiliaComponent.KEY.get(remilia).convertReadyTick() == 0L
                            && !RemiliaServantComponent.KEY.get(dead).awaitingRise(),
                    "changing a cause converts nobody and costs no cooldown");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A corpse click by any other role changes nothing (Wathe's killer, a Civilian, a servant); Remilia's click with an
     * item in hand, her plain {@code interact} packet, a dead Remilia's click and one outside an ACTIVE round pass too.
     * 其他任何职业点击尸体都不改变任何东西（Wathe 杀手、平民、仆从）；蕾米莉亚手持物品的点击、她的普通 {@code interact} 数据包、已死亡
     * 的蕾米莉亚的点击以及 ACTIVE 回合之外的点击同样放行。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void otherClicksOnACorpseChangeNothing(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity dead = stage.join("ro_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.GUN);
            PlayerBodyEntity body = stage.bodyOf(dead);
            EntityHitResult hit = new EntityHitResult(body);
            int n = 0;
            for (Role other : List.of(WatheRoles.KILLER, WatheRoles.CIVILIAN, SparkDlcRoles.remiliaServant())) {
                List<String> heard = new ArrayList<>();
                ServerPlayerEntity player = stage.join("ro_" + n++, other, -1.0, n, heard);
                check(RemiliaDeathCauseService.tryChange(player, body) == ActionResult.PASS
                                && useEntity(player, body, hit) == ActionResult.PASS && heard.isEmpty()
                                && GameConstants.DeathReasons.GUN.equals(body.getDeathReason()),
                        other.identifier() + "'s click changes nothing: " + heard + " " + body.getDeathReason());
            }
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity remilia = stage.join("ro_remilia", SparkDlcRoles.remilia(), -1.0, -1.0, heard);
            check(useEntity(remilia, body, null) == ActionResult.PASS, "the plain interact packet of her click passes");
            remilia.setStackInHand(Hand.MAIN_HAND, new ItemStack(SparkDlcItems.tVirus()));
            check(useEntity(remilia, body, hit) == ActionResult.PASS,
                    "an item in her hand is left to its own use on the body");
            remilia.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            check(useEntity(remilia, body, hit) == ActionResult.PASS, "nothing outside an ACTIVE round");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            stage.game.markPlayerDead(remilia.getUuid());
            check(useEntity(remilia, body, hit) == ActionResult.PASS, "a dead Remilia changes nothing");
            check(heard.isEmpty() && GameConstants.DeathReasons.GUN.equals(body.getDeathReason())
                            && GameConstants.DeathReasons.GUN.equals(RemiliaDeathCauseService.recordedReason(body)),
                    "the corpse still shows the gun: " + heard + " " + body.getDeathReason());
            stage.alive(remilia);
            check(useEntity(remilia, body, hit) == ActionResult.SUCCESS
                            && !GameConstants.DeathReasons.GUN.equals(body.getDeathReason()),
                    "her empty-handed interactAt click, alive in the round, changes it");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Conversion / 转换 ----

    /**
     * A kill of Remilia's marks the victim: her 120 s start at the kill, the victim rises 30 s later and is told. A
     * second kill inside the cooldown marks nobody; a kill landing after her own death still marks. Another role's
     * kill, and her kill of a Cat Killer, a servant, a Lone Walker or a Loose End, mark nobody and spend nothing.
     * 蕾米莉亚的击杀会标记受害者：她的 120 秒从击杀开始，受害者 30 秒后站起并得到提示。冷却中的第二次击杀不标记任何人；在她自己死后
     * 才落定的击杀仍会标记。其他职业的击杀，以及她对猫娘杀手、仆从、孤行者或亡命徒的击杀，不标记任何人，也不花费任何东西。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillOfHersMarksTheVictimOncePerCooldown(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity remilia = stage.join("rk_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, null);
            ServerPlayerEntity killer = stage.join("rk_killer", WatheRoles.KILLER, -1.0, 2.0, null);
            RemiliaComponent cooldown = RemiliaComponent.KEY.get(remilia);
            long now = stage.world.getTime();

            ServerPlayerEntity others = stage.join("rk_others", WatheRoles.CIVILIAN, 3.0, 0.0, null);
            GameFunctions.killPlayer(others, true, killer, GameConstants.DeathReasons.KNIFE);
            check(!RemiliaServantComponent.KEY.get(others).awaitingRise() && cooldown.convertReadyTick() == 0L
                            && RemiliaComponent.KEY.get(killer).convertReadyTick() == 0L,
                    "Wathe's killer's kill marks nobody and starts no cooldown");

            int n = 0;
            for (Role owned : List.of(SparkDlcRoles.catKiller(), SparkDlcRoles.remiliaServant(),
                    SparkDlcRoles.loneWalker(), WatheRoles.LOOSE_END)) {
                ServerPlayerEntity victim = stage.join("rk_owned" + n++, owned, 3.0, n, null);
                // Forced, so no shield of the victim's own decides this test. / 强制击杀，使受害者自己的护盾不影响本测试。
                GameFunctions.killPlayer(victim, true, remilia, GameConstants.DeathReasons.KNIFE, true);
                check(!GameFunctions.isPlayerPlayingAndAlive(victim), owned.identifier() + " died");
                check(!RemiliaServantComponent.KEY.get(victim).awaitingRise() && cooldown.convertReadyTick() == 0L,
                        "her kill of " + owned.identifier() + " marks nobody and spends nothing");
            }

            ServerPlayerEntity first = stage.join("rk_first", WatheRoles.CIVILIAN, 1.0, 0.0, heard);
            GameFunctions.killPlayer(first, true, remilia, GameConstants.DeathReasons.KNIFE);
            RemiliaServantComponent mark = RemiliaServantComponent.KEY.get(first);
            check(mark.awaitingRise() && mark.riseTick() == now + RemiliaRules.SERVANT_RISE_DELAY_TICKS
                    && mark.expireTick() == 0L, "the victim rises 30 s later: " + mark.riseTick() + " at " + now);
            check(cooldown.convertCooldownRemaining(now) == RemiliaRules.CONVERT_COOLDOWN_TICKS,
                    "her 120 s start at the kill: " + cooldown.convertCooldownRemaining(now));
            check(heard.contains(MARKED_KEY), "the victim is told: " + heard);
            check(stage.game.isPlayerDead(first.getUuid()) && stage.game.getRole(first) == WatheRoles.CIVILIAN
                    && stage.bodiesOf(first).size() == 1, "and is an ordinary dead Civilian until then");

            ServerPlayerEntity second = stage.join("rk_second", WatheRoles.CIVILIAN, 1.0, 2.0, null);
            GameFunctions.killPlayer(second, true, remilia, GameConstants.DeathReasons.KNIFE);
            check(!RemiliaServantComponent.KEY.get(second).awaitingRise()
                            && cooldown.convertCooldownRemaining(now) == RemiliaRules.CONVERT_COOLDOWN_TICKS,
                    "a kill inside the cooldown marks nobody and leaves the cooldown");

            cooldown.clear();
            stage.game.markPlayerDead(remilia.getUuid());
            ServerPlayerEntity late = stage.join("rk_late", WatheRoles.CIVILIAN, 1.0, 4.0, null);
            GameFunctions.killPlayer(late, true, remilia, GameConstants.DeathReasons.GRENADE);
            check(RemiliaServantComponent.KEY.get(late).awaitingRise()
                            && cooldown.convertCooldownRemaining(now) == RemiliaRules.CONVERT_COOLDOWN_TICKS,
                    "a kill of hers that lands after her death still marks");
            check(stage.game.getRole(remilia) == SparkDlcRoles.remilia() && stage.game.getRole(killer) == WatheRoles.KILLER,
                    "nobody's role moved");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Owner 2026-12-16 ("被蕾米莉亚击杀的玩家将无法变成冤魂"): with every death certain to convert, the victim her kill
     * marked is no Wraith when the conversions of that tick run and spends no Wraith slot, so they stay the held dead
     * spectator the servant question is asked of; her kill inside the cooldown marks nobody and still converts.
     * 所有者 2026-12-16（“被蕾米莉亚击杀的玩家将无法变成冤魂”）：在每次死亡必定转化的设置下，被她的击杀标记的受害者在该刻的转化执行
     * 后不是冤魂，也不占用冤魂名额，因此仍是将被询问是否成为仆从的、被固定的死亡旁观者；她冷却期间的击杀不标记任何人，照常转化。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aMarkedVictimNeverBecomesAWraith(TestContext context) {
        Stage stage = new Stage(context);
        WraithRoundComponent quota = WraithRoundComponent.KEY.get(stage.world);
        NbtCompound quotaBefore = new NbtCompound();
        quota.writeToNbt(quotaBefore, stage.world.getRegistryManager());
        List<ServerPlayerEntity> victims = new ArrayList<>();
        try {
            ServerPlayerEntity remilia = stage.join("rw_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, null);
            ServerPlayerEntity marked = stage.join("rw_marked", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            ServerPlayerEntity unmarked = stage.join("rw_unmarked", WatheRoles.CIVILIAN, 1.0, 2.0, null);
            victims.add(marked);
            victims.add(unmarked);
            quota.beginRound(20, new WraithSettings(100, 1, 2));

            GameFunctions.killPlayer(marked, true, remilia, GameConstants.DeathReasons.KNIFE);
            wraithConversions(stage.world);
            check(!WraithPlayerComponent.KEY.get(marked).isActive() && quota.getConsumedCount() == 0,
                    "the marked victim is no Wraith and spent no slot: " + quota.getConsumedCount());
            check(marked.isSpectator() && RemiliaServantComponent.KEY.get(marked).awaitingRise()
                    && RemiliaConversionService.isHeld(marked), "and is still held for the servant question");

            GameFunctions.killPlayer(unmarked, true, remilia, GameConstants.DeathReasons.KNIFE);
            wraithConversions(stage.world);
            check(!RemiliaServantComponent.KEY.get(unmarked).awaitingRise()
                            && WraithPlayerComponent.KEY.get(unmarked).isActive() && quota.getConsumedCount() == 1,
                    "her kill inside the cooldown is an ordinary one and converts: " + quota.getConsumedCount());
        } finally {
            victims.forEach(WraithLifecycle::clearPlayer);
            quota.readFromNbt(quotaBefore, stage.world.getRegistryManager());
            stage.restore();
        }
        context.complete();
    }

    /**
     * The accepted rise: the marked dead stands up at the body as a servant, alive, with no coins, one knife and a
     * tablet, 180 s to live and a shop that sells the knife; the body is gone, both are told, Remilia's cooldown stays
     * spent and nobody else's role moves.
     * 被接受的站起：被标记的死者在尸体处作为仆从站起：存活、没有金币、一把刀和一台平板、存活 180 秒、商店卖刀；尸体消失，双方都得到
     * 提示，蕾米莉亚的冷却照样已花费，其他人的身份不变。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theAcceptedRiseStandsAServantUpAtTheBody(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            List<String> deadHeard = new ArrayList<>();
            ServerPlayerEntity remilia = stage.join("rr_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, heard);
            ServerPlayerEntity dead = stage.join("rr_dead", WatheRoles.CIVILIAN, 2.0, 1.0, deadHeard);
            ServerPlayerEntity bystander = stage.join("rr_by", WatheRoles.CIVILIAN, 0.0, 3.0, null);
            dead.giveItemStack(new ItemStack(WatheItems.LOCKPICK));
            PlayerShopComponent.KEY.get(dead).setBalance(75);
            GameFunctions.killPlayer(dead, true, remilia, GameConstants.DeathReasons.KNIFE);
            PlayerBodyEntity body = stage.bodyOf(dead);
            Vec3d at = body.getPos();
            long now = stage.world.getTime();
            check(RemiliaServantComponent.KEY.get(dead).awaitingRise(), "the kill marked the victim");

            check(answered(dead, true), "the accepted rise succeeds");
            check(GameFunctions.isPlayerPlayingAndAlive(dead) && !dead.isSpectator(), "the dead player lives again");
            check(stage.game.getRole(dead) == SparkDlcRoles.remiliaServant(), "as a servant: " + stage.game.getRole(dead));
            check(dead.getPos().squaredDistanceTo(at) < 1.0E-6, "at the body: " + dead.getPos() + " vs " + at);
            // Besides the two, only what a role assignment gives every killer (the walkie-talkie).
            // 除这两样之外，只有身份分配给每名杀手的东西（对讲机）。
            check(count(dead, WatheItems.KNIFE) == 1 && count(dead, SparkDlcItems.tablet()) == 1
                            && count(dead, WatheItems.LOCKPICK) == 0
                            && filledSlots(dead) == 2 + count(dead, WatheItems.WALKIE_TALKIE),
                    "with one knife and a tablet, and nothing it died with: " + items(dead));
            check(PlayerShopComponent.KEY.get(dead).getBalance() == RemiliaServantRules.RISE_BALANCE
                    && RemiliaServantRules.RISE_BALANCE == 0, "no coins: " + PlayerShopComponent.KEY.get(dead).getBalance());
            RemiliaServantComponent state = RemiliaServantComponent.KEY.get(dead);
            check(!state.awaitingRise() && state.expireTick() == now + RemiliaServantRules.LIFETIME_TICKS,
                    "180 s to live: " + state.expireTick() + " at " + now);
            check(body.isRemoved() && stage.bodiesOf(dead).isEmpty(), "the corpse is gone");
            check(deadHeard.contains(RISEN_KEY) && heard.contains(CONVERTED_KEY),
                    "both are told: " + deadHeard + " " + heard);
            check(RemiliaComponent.KEY.get(remilia).convertCooldownRemaining(now) == RemiliaRules.CONVERT_COOLDOWN_TICKS,
                    "her cooldown is the one the kill started");
            check(ShopUtils.getShopEntriesForPlayer(dead).stream().map(ShopEntry::id).toList()
                            .equals(List.of("knife", "revolver", "grenade", StaticRopeRules.SHOP_ENTRY_ID)),
                    "the risen servant's shop includes the static rope deployer");
            check(stage.game.getRole(remilia) == SparkDlcRoles.remilia() && stage.game.getRole(bystander) == WatheRoles.CIVILIAN
                    && GameFunctions.isPlayerPlayingAndAlive(remilia), "Remilia and a bystander are untouched");
            check(KILLS.stream().filter(kill -> kill.victim() == dead).count() == 1, "the rise kills nobody");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * Owner 2026-12-15: Remilia may roll Conscience, her servant still may not. Holding it, her kill of a killer or of
     * an Impostor marks nobody and spends nothing; her kill of a neutral and of a civilian (which kills her too) still
     * marks, and the servant rises holding Conscience: on the good side, no walkie-talkie, not in the killers' servant
     * colour. Without Conscience she converts a killer and the servant holds none.
     * 所有者 2026-12-15：蕾米莉亚可以抽到善良，她的仆从仍不能。持有善良时，她杀死杀手或内鬼不标记任何人，也不花费任何东西；杀死
     * 中立与好人（后者会让她自己也死）仍会标记，仆从站起时带善良：属于好人、没有对讲机、在杀手本能里不是仆从色。没有善良时，她能转换
     * 杀手，仆从也不带善良。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConscienceRemiliaSparesKillersAndPassesConscienceOn(TestContext context) {
        Trait conscience = TraitRegistry.get(TraitIds.CONSCIENCE);
        check(SparkTraitsApi.canLockTraitForRole(conscience, SparkDlcRoles.remilia())
                        && !SparkTraitsApi.canLockTraitForRole(conscience, SparkDlcRoles.remiliaServant()),
                "Remilia may hold Conscience, the servant cannot roll it");
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity remilia = stage.join("rg_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, null);
            ServerPlayerEntity killer = stage.join("rg_killer", WatheRoles.KILLER, 3.0, 0.0, null);
            RemiliaComponent cooldown = RemiliaComponent.KEY.get(remilia);
            SparkTraitsApi.grantActiveTraitForRuntime(remilia, TraitIds.CONSCIENCE);

            ServerPlayerEntity fellow = stage.join("rg_fellow", WatheRoles.KILLER, 1.0, 0.0, null);
            ServerPlayerEntity impostor = stage.join("rg_impostor", WatheRoles.CIVILIAN, 1.0, 1.0, null);
            SparkTraitsApi.grantActiveTraitForRuntime(impostor, TraitIds.IMPOSTOR);
            for (ServerPlayerEntity spared : List.of(fellow, impostor)) {
                GameFunctions.killPlayer(spared, true, remilia, GameConstants.DeathReasons.KNIFE, true);
                check(stage.game.isPlayerDead(spared.getUuid())
                                && !RemiliaServantComponent.KEY.get(spared).awaitingRise()
                                && cooldown.convertReadyTick() == 0L && GameFunctions.isPlayerPlayingAndAlive(remilia),
                        spared.getGameProfile().getName() + " is killer-side: no mark, nothing spent");
            }

            ServerPlayerEntity neutral = stage.join("rg_neutral", SparkDlcRoles.furandoru(), 1.0, 2.0, null);
            GameFunctions.killPlayer(neutral, true, remilia, GameConstants.DeathReasons.KNIFE, true);
            check(RemiliaServantComponent.KEY.get(neutral).awaitingRise()
                    && GameFunctions.isPlayerPlayingAndAlive(remilia), "a neutral is marked");
            cooldown.clear();

            ServerPlayerEntity civilian = stage.join("rg_civilian", WatheRoles.CIVILIAN, 1.0, 3.0, null);
            GameFunctions.killPlayer(civilian, true, remilia, GameConstants.DeathReasons.KNIFE, true);
            check(stage.game.isPlayerDead(remilia.getUuid())
                            && !SparkTraitsApi.hasActiveTrait(remilia, TraitIds.CONSCIENCE)
                            && RemiliaServantComponent.KEY.get(civilian).awaitingRise(),
                    "a civilian is marked although the kill cost her life");
            check(answered(civilian, true) && stage.game.getRole(civilian) == SparkDlcRoles.remiliaServant()
                            && SparkTraitsApi.hasActiveTrait(civilian, TraitIds.CONSCIENCE)
                            && FactionIds.CIVILIAN.equals(SparkFactionApi.resolveEffectiveFaction(civilian, stage.game)),
                    "the servant rises holding Conscience: " + SparkTraitsApi.getActiveTraitIds(civilian));
            check(count(civilian, WatheItems.WALKIE_TALKIE) == 0 && count(civilian, WatheItems.KNIFE) == 1
                    && count(civilian, SparkDlcItems.tablet()) == 1, "a knife and a tablet, no walkie-talkie: " + items(civilian));
            check(RemiliaServantInstinctRules.killerInstinctColor(killer, civilian, stage.game) == null,
                    "the killers do not see it as their servant");
            boolean killerView = SparkTraitsApi.isEffectiveKiller(stage.game.getRole(civilian), civilian);
            int pink = conscience.color();
            check(RemiliaServantInstinctRules.color(killerView, false, 100.0, pink) == pink,
                    "a Conscience servant keeps the Conscience outline on other players");
            check(RemiliaServantInstinctRules.color(killerView, true, 100.0, pink) == RemiliaRules.ROLE_COLOR,
                    "a Conscience servant recognises Remilia at ten blocks");
            int mark = 0xFF8800;
            check(RemiliaServantInstinctRules.color(killerView, true, 101.0, mark) == mark,
                    "a mark beyond ten blocks does not reveal Remilia");

            ServerPlayerEntity plain = stage.join("rg_plain", SparkDlcRoles.remilia(), -1.0, 2.0, null);
            GameFunctions.killPlayer(killer, true, plain, GameConstants.DeathReasons.KNIFE, true);
            check(answered(killer, true) && stage.game.getRole(killer) == SparkDlcRoles.remiliaServant()
                            && !SparkTraitsApi.hasActiveTrait(killer, TraitIds.CONSCIENCE),
                    "without Conscience a killer is converted and gets none");
            boolean plainView = SparkTraitsApi.isEffectiveKiller(stage.game.getRole(killer), killer);
            check(RemiliaServantInstinctRules.color(plainView, false, 101.0, mark)
                            == RemiliaServantInstinctRules.PASSENGER_COLOR
                            && RemiliaServantInstinctRules.color(plainView, true, 101.0, mark) == RemiliaRules.ROLE_COLOR,
                    "an ordinary servant still recognises only Remilia beyond ten blocks");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The round end settles a servant by the new life: one whom a plain Remilia made of a Conscience killer wins with
     * the killers and not with the passengers, alive and after the servant's own death.
     * 回合结算按新的一条命判定仆从：普通蕾米莉亚用带善良的杀手变成的仆从，无论活着还是再次死亡后，都随杀手而不是随好人获胜。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aServantIsSettledByTheNewLife(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity remilia = stage.join("rs_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, null);
            ServerPlayerEntity victim = stage.join("rs_victim", WatheRoles.KILLER, 1.0, 0.0, null);
            SparkTraitsApi.grantActiveTraitForRuntime(victim, TraitIds.CONSCIENCE);
            GameFunctions.killPlayer(victim, true, remilia, GameConstants.DeathReasons.KNIFE, true);
            check(SparkTraitsApi.getRoundEndTraitIds(stage.world, victim.getUuid()).contains(TraitIds.CONSCIENCE),
                    "until the rise the dead is settled by the life that ended");
            check(answered(victim, true) && stage.game.getRole(victim) == SparkDlcRoles.remiliaServant(), "it rises");
            checkSettledWithTheKillers(stage, victim, "alive");
            GameFunctions.killPlayer(victim, true, null, GameConstants.DeathReasons.KNIFE, true);
            check(stage.game.isPlayerDead(victim.getUuid()), "the servant dies");
            checkSettledWithTheKillers(stage, victim, "dead again");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    private static void checkSettledWithTheKillers(Stage stage, ServerPlayerEntity servant, String when) {
        Role role = stage.game.getRole(servant);
        List<Identifier> traits = SparkTraitsApi.getRoundEndTraitIds(stage.world, servant.getUuid());
        check(EffectiveWinService.didEffectiveTeamWin(GameFunctions.WinStatus.KILLERS, role, traits)
                        && !EffectiveWinService.didEffectiveTeamWin(GameFunctions.WinStatus.PASSENGERS, role, traits),
                when + ": the servant wins with the killers only: " + traits);
    }

    /**
     * No rise without consent: when the rise tick comes, a dead player who cannot be asked just stops waiting, and a
     * refusal does the same. An acceptance that comes when the body is gone, the round is over or the dead is alive
     * again raises nobody. The cooldown stays spent every time.
     * 未经同意不会站起：站起时刻到来时，无法被询问的死者只是不再等待，拒绝也一样。尸体已不在、回合已结束或死者已复活时才到来的接受
     * 不会让任何人站起。每一次冷却都照样已花费。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void refusalsAndStaleAnswersRaiseNobody(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity remilia = stage.join("rf_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, null);
            RemiliaComponent cooldown = RemiliaComponent.KEY.get(remilia);
            long now = stage.world.getTime();

            ServerPlayerEntity unasked = stage.join("rf_unasked", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            GameFunctions.killPlayer(unasked, true, remilia, GameConstants.DeathReasons.KNIFE);
            RemiliaServantComponent pending = RemiliaServantComponent.KEY.get(unasked);
            invoke(RemiliaConversionService.class, "tick", new Class<?>[]{ServerWorld.class}, stage.world);
            check(pending.awaitingRise(), "the 30 s are not over: nothing happens yet");
            pending.setRiseTick(now);
            invoke(RemiliaConversionService.class, "tick", new Class<?>[]{ServerWorld.class}, stage.world);
            check(!pending.awaitingRise() && stage.game.isPlayerDead(unasked.getUuid())
                            && stage.game.getRole(unasked) == WatheRoles.CIVILIAN && stage.bodiesOf(unasked).size() == 1,
                    "a dead player who cannot be asked stops waiting and stays dead");
            check(cooldown.convertCooldownRemaining(now) == RemiliaRules.CONVERT_COOLDOWN_TICKS, "the cooldown stays spent");

            cooldown.clear();
            ServerPlayerEntity refuser = stage.join("rf_refuser", WatheRoles.CIVILIAN, 1.0, 2.0, null);
            GameFunctions.killPlayer(refuser, true, remilia, GameConstants.DeathReasons.KNIFE);
            check(!answered(refuser, false) && stage.game.isPlayerDead(refuser.getUuid())
                            && stage.game.getRole(refuser) == WatheRoles.CIVILIAN && stage.bodiesOf(refuser).size() == 1,
                    "a refusal raises nobody");
            check(cooldown.convertCooldownRemaining(now) == RemiliaRules.CONVERT_COOLDOWN_TICKS, "and refunds nothing");

            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            check(!answered(refuser, true) && stage.game.isPlayerDead(refuser.getUuid()), "no rise outside an ACTIVE round");
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);

            stage.bodyOf(refuser).discard();
            check(!answered(refuser, true) && stage.game.isPlayerDead(refuser.getUuid())
                    && stage.game.getRole(refuser) == WatheRoles.CIVILIAN, "no rise without a body");

            // Inside the 8 x 8 test structure: four blocks south stood one block outside it, and the test server
            // starts at a random place, so about one run in ten the corpse fell into a chunk that was not loaded and
            // could not be found.
            // 站在 8 x 8 的测试结构之内：向南四格会落在结构外一格，而测试服务器的起点是随机的，因此大约十次里有一次尸体落进未加载的
            // 区块而找不到。
            ServerPlayerEntity back = stage.join("rf_back", WatheRoles.CIVILIAN, 2.0, 2.0, null);
            GameFunctions.killPlayer(back, true, null, GameConstants.DeathReasons.GUN);
            stage.alive(back);
            boolean turned = answered(back, true);
            check(!turned && stage.game.getRole(back) == WatheRoles.CIVILIAN && stage.bodiesOf(back).size() == 1,
                    "a player who is alive again is not turned: answered " + turned + ", role "
                            + stage.game.getRole(back).identifier() + ", corpses " + stage.bodiesOf(back).size());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /** Filling the Charon's last place frees the other player's prompt for Remilia. / 卡戎名额满后，另一位死者仍能收到蕾米莉亚的邀请。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void oneSoulPlaceStillAsksBothAndWithdrawsTheUnusedOffer(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity charon = stage.join("rq_charon", SparkDlcRoles.ferryman(), -2.0, 0.0, null);
            ServerPlayerEntity remilia = stage.join("rq_master", SparkDlcRoles.remilia(), -1.0, 0.0, null);
            ServerPlayerEntity marked = stage.join("rq_marked", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            ServerPlayerEntity soul = stage.join("rq_soul", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            GameFunctions.killPlayer(marked, true, remilia, GameConstants.DeathReasons.KNIFE);
            GameFunctions.killPlayer(soul, true, remilia, GameConstants.DeathReasons.KNIFE);
            for (ServerPlayerEntity dead : List.of(marked, soul)) {
                announceOfferChannel(dead);
                FerrymanPlayerComponent.KEY.get(charon).addFerried(dead.getUuid(), stage.bodyOf(dead).getUuid());
            }
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(charon);
            shop.setBalance(FerrymanRules.MOMENT_PRICE);
            shop.tryBuy(ShopUtils.getShopEntriesForPlayer(charon).stream().map(ShopEntry::id).toList()
                    .indexOf(FerrymanRules.MOMENT_SHOP_ENTRY_ID));
            check(RevivalOffers.hasOpenOffer(marked) && RevivalOffers.hasOpenOffer(soul)
                    && shop.getBalance() == FerrymanRules.MOMENT_PRICE, "both souls are asked before payment");
            invoke(RevivalOffers.class, "answer", new Class<?>[]{ServerPlayerEntity.class, UUID.class, boolean.class},
                    soul, offersTo(soul).getFirst().token(), true);
            check(stage.game.getRole(soul) == SparkDlcRoles.lostSoul() && shop.getBalance() == 0
                    && !RevivalOffers.hasOpenOffer(marked) && !offersTo(marked).getLast().open(),
                    "one acceptance fills the quota and closes the other offer");
            RemiliaServantComponent.KEY.get(marked).setRiseTick(stage.world.getTime());
            conversionTick(stage.world);
            check(offersTo(marked).getLast().open() && RevivalOffers.hasOpenOffer(marked),
                    "Remilia can ask the remaining dead player");
            RevivalOffers.cancel(marked, offersTo(marked).getLast().token());
        } finally {
            FerrymanMomentService.end(stage.world);
            stage.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void lastRefusalSettlesTheAcceptedSoulBelowQuota(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity charon = stage.join("rs_charon", SparkDlcRoles.ferryman(), -2.0, 0.0, null);
            ServerPlayerEntity soul = stage.join("rs_soul", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            ServerPlayerEntity refuser = stage.join("rs_refuser", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            for (int i = 3; i < 2 * FerrymanRules.SOUL_PLAYERS_PER_BODY; i++) {
                stage.join("rs_other" + i, WatheRoles.CIVILIAN, 0.0, 2.0, null);
            }
            for (ServerPlayerEntity dead : List.of(soul, refuser)) {
                GameFunctions.killPlayer(dead, true, null, GameConstants.DeathReasons.GUN);
                announceOfferChannel(dead);
                FerrymanPlayerComponent.KEY.get(charon).addFerried(dead.getUuid(), stage.bodyOf(dead).getUuid());
            }
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(charon);
            shop.setBalance(2 * FerrymanRules.MOMENT_PRICE);
            shop.tryBuy(ShopUtils.getShopEntriesForPlayer(charon).stream().map(ShopEntry::id).toList()
                    .indexOf(FerrymanRules.MOMENT_SHOP_ENTRY_ID));
            invoke(RevivalOffers.class, "answer", new Class<?>[]{ServerPlayerEntity.class, UUID.class, boolean.class},
                    soul, offersTo(soul).getFirst().token(), true);
            check(stage.game.isPlayerDead(soul.getUuid()) && RevivalOffers.hasOpenOffer(refuser)
                    && shop.getBalance() == 2 * FerrymanRules.MOMENT_PRICE, "one of two places filled: still waiting");
            invoke(RevivalOffers.class, "answer", new Class<?>[]{ServerPlayerEntity.class, UUID.class, boolean.class},
                    refuser, offersTo(refuser).getFirst().token(), false);
            check(stage.game.getRole(soul) == SparkDlcRoles.lostSoul() && stage.game.isPlayerDead(refuser.getUuid())
                    && shop.getBalance() == FerrymanRules.MOMENT_PRICE,
                    "the last refusal raises only the volunteer and charges once");
        } finally {
            FerrymanMomentService.end(stage.world);
            stage.restore();
        }
        context.complete();
    }

    /**
     * One question at a time: a marked dead player who could rise but holds another revival's open question when the
     * time comes is not asked and does not stop waiting; the rise is put off by 20 ticks, again and again, and that
     * other question is left alone. Once it is closed, the next due tick sends Remilia's own question, and accepting it
     * stands the servant up. One who could not rise anyway (no body) just stops waiting, the other question untouched.
     * The dead here announce the offer channel as a real client does, so {@code RevivalOffers} can ask them.
     * 同一时间只有一份邀请：被标记的死者本可站起，但时刻到来时正持有另一种复活的未答邀请，则既不被询问、也不停止等待；站起被一次
     * 又一次地推迟 20 刻，那份邀请原样不动。它关闭之后，下一个到期的刻发出蕾米莉亚自己的邀请，接受后仆从站起。本来就无法站起（没有
     * 尸体）的死者只是不再等待，另一份邀请不受影响。这里的死者像真实客户端那样声明了邀请通道，因此 {@code RevivalOffers} 能够询问他们。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRiseWaitsWhileAnotherRevivalAsks(TestContext context) {
        Stage stage = new Stage(context);
        List<ServerPlayerEntity> asked = new ArrayList<>();
        try {
            List<String> deadHeard = new ArrayList<>();
            ServerPlayerEntity remilia = stage.join("rq_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, null);
            ServerPlayerEntity dead = stage.join("rq_dead", WatheRoles.CIVILIAN, 1.0, 0.0, deadHeard);
            asked.add(dead);
            RemiliaComponent cooldown = RemiliaComponent.KEY.get(remilia);
            long now = stage.world.getTime();
            GameFunctions.killPlayer(dead, true, remilia, GameConstants.DeathReasons.KNIFE);
            RemiliaServantComponent pending = RemiliaServantComponent.KEY.get(dead);
            check(pending.riseTick() == now + RemiliaRules.SERVANT_RISE_DELAY_TICKS && dead.isSpectator()
                    && stage.bodiesOf(dead).size() == 1, "the kill marked a dead spectator with a body");
            check(RemiliaRules.SERVANT_RISE_RETRY_TICKS == 20, "the retry is one second");

            // Another revival asks first (a T-Virus, a Soul Moment). / 另一种复活先来询问（T病毒、亡魂时刻）。
            announceOfferChannel(dead);
            List<Boolean> otherAnswers = new ArrayList<>();
            UUID other = RevivalOffers.offer(dead, otherAnswers::add);
            check(other != null && RevivalOffers.hasOpenOffer(dead) && offersTo(dead).size() == 1
                    && offersTo(dead).get(0).open() && other.equals(offersTo(dead).get(0).token()),
                    "another revival's question is open: " + other + " " + offersTo(dead));

            conversionTick(stage.world);
            check(pending.riseTick() == now + RemiliaRules.SERVANT_RISE_DELAY_TICKS,
                    "the 30 s are not over: nothing moves: " + pending.riseTick());

            for (int due = 0; due < 2; due++) {
                pending.setRiseTick(now);
                conversionTick(stage.world);
                check(pending.awaitingRise() && pending.riseTick() == now + RemiliaRules.SERVANT_RISE_RETRY_TICKS,
                        "due " + due + ": the rise is put off by 20 ticks, not dropped: " + pending.riseTick() + " at " + now);
                check(RevivalOffers.hasOpenOffer(dead) && otherAnswers.isEmpty() && offersTo(dead).size() == 1,
                        "due " + due + ": the other question stays open and unanswered, and no second one is sent: "
                                + otherAnswers + " " + offersTo(dead));
            }
            conversionTick(stage.world);
            check(pending.riseTick() == now + RemiliaRules.SERVANT_RISE_RETRY_TICKS && offersTo(dead).size() == 1,
                    "nothing happens before the retry is due");
            check(stage.game.isPlayerDead(dead.getUuid()) && stage.game.getRole(dead) == WatheRoles.CIVILIAN
                            && stage.bodiesOf(dead).size() == 1
                            && cooldown.convertCooldownRemaining(now) == RemiliaRules.CONVERT_COOLDOWN_TICKS,
                    "meanwhile the dead stays an ordinary dead Civilian and her cooldown stays spent");

            // The other question is refused: Remilia's own is still to come. / 另一份邀请被拒绝：蕾米莉亚自己的那份仍会到来。
            RevivalOffers.cancel(dead, other);
            check(otherAnswers.equals(List.of(false)) && !RevivalOffers.hasOpenOffer(dead),
                    "the other question is closed as a refusal: " + otherAnswers);
            check(pending.awaitingRise() && pending.riseTick() == now + RemiliaRules.SERVANT_RISE_RETRY_TICKS,
                    "and the wait is still there: " + pending.riseTick());
            conversionTick(stage.world);
            check(pending.awaitingRise() && !RevivalOffers.hasOpenOffer(dead), "not asked before the retry is due");

            pending.setRiseTick(now);
            conversionTick(stage.world);
            check(!pending.awaitingRise() && pending.riseTick() == 0L && RevivalOffers.hasOpenOffer(dead),
                    "the next due tick sends Remilia's own question: " + pending.riseTick() + " " + offersTo(dead));
            List<RevivalOfferPackets.Offer> sent = offersTo(dead);
            RevivalOfferPackets.Offer hers = sent.get(sent.size() - 1);
            check(sent.size() == 3 && hers.open() && !other.equals(hers.token()) && otherAnswers.equals(List.of(false)),
                    "a new question of its own, the other one not answered again: " + sent + " " + otherAnswers);

            // The dead player's "yes", as the reply packet delivers it. / 死者的“是”，与答复数据包送达的方式相同。
            invoke(RevivalOffers.class, "answer", new Class<?>[]{ServerPlayerEntity.class, UUID.class, boolean.class},
                    dead, hers.token(), true);
            check(!RevivalOffers.hasOpenOffer(dead) && GameFunctions.isPlayerPlayingAndAlive(dead)
                            && stage.game.getRole(dead) == SparkDlcRoles.remiliaServant() && deadHeard.contains(RISEN_KEY)
                            && stage.bodiesOf(dead).isEmpty(),
                    "accepting it stands the servant up: " + stage.game.getRole(dead) + " " + deadHeard);
            check(RemiliaServantComponent.KEY.get(dead).expireTick() == now + RemiliaServantRules.LIFETIME_TICKS,
                    "with its 180 s: " + RemiliaServantComponent.KEY.get(dead).expireTick());

            // No body, so no rise to keep: the wait just ends, whatever else is asking.
            // 没有尸体，也就没有需要保住的站起：等待直接结束，不管还有谁在询问。
            cooldown.clear();
            ServerPlayerEntity bodiless = stage.join("rq_bodiless", WatheRoles.CIVILIAN, 1.0, 2.0, null);
            asked.add(bodiless);
            GameFunctions.killPlayer(bodiless, true, remilia, GameConstants.DeathReasons.KNIFE);
            RemiliaServantComponent lost = RemiliaServantComponent.KEY.get(bodiless);
            check(lost.awaitingRise(), "the second kill marked its victim");
            announceOfferChannel(bodiless);
            List<Boolean> keptAnswers = new ArrayList<>();
            UUID kept = RevivalOffers.offer(bodiless, keptAnswers::add);
            check(kept != null && RevivalOffers.hasOpenOffer(bodiless), "another revival's question is open for them too");
            stage.bodyOf(bodiless).discard();
            lost.setRiseTick(now);
            conversionTick(stage.world);
            check(!lost.awaitingRise() && lost.riseTick() == 0L,
                    "one who cannot rise anyway stops waiting: " + lost.riseTick());
            check(RevivalOffers.hasOpenOffer(bodiless) && keptAnswers.isEmpty() && offersTo(bodiless).size() == 1
                            && stage.game.isPlayerDead(bodiless.getUuid()),
                    "and the other question is untouched: " + keptAnswers + " " + offersTo(bodiless));
        } finally {
            // No question outlives the test. / 不让任何邀请留到测试之后。
            for (ServerPlayerEntity player : asked) {
                for (RevivalOfferPackets.Offer offer : List.copyOf(offersTo(player))) {
                    RevivalOffers.cancel(player, offer.token());
                }
            }
            stage.restore();
        }
        context.complete();
    }

    /**
     * The hold (owner 2026-12-12: "视角应该先固定在原地30s，不能用本能看身份也不能移动（类似假死）"): from the mark the dead
     * player is held, their camera on their own corpse and kept there whatever asks for another view, and they stay
     * held while Remilia's question is open; a "no" lets go at once (an ordinary spectator, their own view back). One
     * who cannot be asked when the time comes is let go too, and a death that is not hers holds nobody. While held
     * they are sent no player chat (owner 2026-12-16: "将无法看到聊天框…只有拒绝复活后才能看到聊天框"), only a line without
     * a player sender (the console's {@code /say}); after the "no" they are.
     * 固定（所有者 2026-12-12：“视角应该先固定在原地30s，不能用本能看身份也不能移动（类似假死）”）：从标记起死者被固定，视角锁在自己
     * 的尸体上，无论什么要求换视角都留在那里；蕾米莉亚的邀请未答期间仍被固定；“否”立即解除（成为普通旁观者，拿回自己的视角）。时刻到来
     * 时无法被询问的死者同样被解除，不是她造成的死亡不会固定任何人。被固定期间不会收到玩家聊天（所有者 2026-12-16：“将无法看到聊天框…
     * 只有拒绝复活后才能看到聊天框”），只收到没有玩家发送者的发言（控制台的 {@code /say}）；答“否”之后照常收到。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMarkedDeadAreHeldAtTheirCorpseUntilTheyAnswer(TestContext context) {
        Stage stage = new Stage(context);
        List<ServerPlayerEntity> asked = new ArrayList<>();
        try {
            ServerPlayerEntity remilia = stage.join("rh_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, null);
            ServerPlayerEntity bystander = stage.join("rh_by", WatheRoles.CIVILIAN, 0.0, 3.0, null);
            ServerPlayerEntity dead = stage.join("rh_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            asked.add(dead);
            long now = stage.world.getTime();
            GameFunctions.killPlayer(dead, true, remilia, GameConstants.DeathReasons.KNIFE);
            RemiliaServantComponent state = RemiliaServantComponent.KEY.get(dead);
            PlayerBodyEntity body = stage.bodyOf(dead);
            check(state.awaitingRise() && state.held() && RemiliaConversionService.isHeld(dead),
                    "the mark holds the dead player from the kill on");

            conversionTick(stage.world);
            check(dead.getCameraEntity() == body, "their camera is on their own corpse: " + dead.getCameraEntity());
            dead.setCameraEntity(bystander);
            check(dead.getCameraEntity() == body, "and stays there when another view is asked for");
            dead.setCameraEntity(dead);
            check(dead.getCameraEntity() == body, "leaving the corpse (the sneak key) is not possible either");
            say(bystander, dead);
            check(chatLinesTo(dead) == 0, "a held player is sent no player chat: " + chatLinesTo(dead));
            dead.sendChatMessage(SentMessage.of(SignedMessage.ofUnsigned("restarting")), false,
                    MessageType.params(MessageType.SAY_COMMAND, stage.world.getServer().getCommandSource()));
            check(((ListeningNetworkHandler) dead.networkHandler).consoleLines == 1,
                    "but the console's /say, which has no player sender, still reaches them");

            // Remilia's question goes out and is still open: still held. / 蕾米莉亚的邀请已发出且未答：仍被固定。
            announceOfferChannel(dead);
            state.setRiseTick(now);
            conversionTick(stage.world);
            check(!state.awaitingRise() && RevivalOffers.hasOpenOffer(dead) && state.held()
                            && RemiliaConversionService.isHeld(dead) && dead.getCameraEntity() == body,
                    "held while the question is open: " + offersTo(dead));
            List<RevivalOfferPackets.Offer> sent = offersTo(dead);
            RevivalOfferPackets.Offer hers = sent.get(sent.size() - 1);

            // "No": an ordinary spectator from now on. / “否”：此后就是普通旁观者。
            invoke(RevivalOffers.class, "answer", new Class<?>[]{ServerPlayerEntity.class, UUID.class, boolean.class},
                    dead, hers.token(), false);
            check(!RevivalOffers.hasOpenOffer(dead) && !state.held() && !RemiliaConversionService.isHeld(dead),
                    "a no lets go of them");
            check(dead.getCameraEntity() == dead && stage.game.isPlayerDead(dead.getUuid()) && dead.isSpectator()
                            && stage.game.getRole(dead) == WatheRoles.CIVILIAN,
                    "their own view back, still a dead Civilian spectator: " + dead.getCameraEntity());
            dead.setCameraEntity(bystander);
            check(dead.getCameraEntity() == bystander, "and free to watch anyone");
            say(bystander, dead);
            check(chatLinesTo(dead) == 1, "and is sent player chat again: " + chatLinesTo(dead));
            dead.setCameraEntity(dead);
            conversionTick(stage.world);
            check(dead.getCameraEntity() == dead && !state.held(), "the next tick does not hold them again");

            // One who cannot be asked is let go when the time comes. / 无法被询问的死者在时刻到来时被解除。
            RemiliaComponent.KEY.get(remilia).clear();
            ServerPlayerEntity unasked = stage.join("rh_unasked", WatheRoles.CIVILIAN, 2.0, 2.0, null);
            GameFunctions.killPlayer(unasked, true, remilia, GameConstants.DeathReasons.KNIFE);
            RemiliaServantComponent quiet = RemiliaServantComponent.KEY.get(unasked);
            conversionTick(stage.world);
            check(quiet.held() && unasked.getCameraEntity() == stage.bodyOf(unasked), "the second victim is held too");
            quiet.setRiseTick(now);
            conversionTick(stage.world);
            check(!quiet.awaitingRise() && !quiet.held() && unasked.getCameraEntity() == unasked,
                    "one who cannot be asked is let go: " + unasked.getCameraEntity());

            // A death that is not hers holds nobody. / 不是她造成的死亡不会固定任何人。
            ServerPlayerEntity other = stage.join("rh_other", WatheRoles.CIVILIAN, 2.0, -2.0, null);
            GameFunctions.killPlayer(other, true, bystander, GameConstants.DeathReasons.KNIFE);
            conversionTick(stage.world);
            check(!RemiliaServantComponent.KEY.get(other).held() && !RemiliaConversionService.isHeld(other)
                    && other.getCameraEntity() == other, "another killer's victim is not held");
        } finally {
            for (ServerPlayerEntity player : asked) {
                for (RevivalOfferPackets.Offer offer : List.copyOf(offersTo(player))) {
                    RevivalOffers.cancel(player, offer.token());
                }
            }
            stage.restore();
        }
        context.complete();
    }

    /**
     * The hold's two edges (review 2026-12-12): a victim watching a security monitor when the mark lands leaves the
     * monitor at once, so its delayed camera packet can never show the remote camera over the hold; and a client that
     * only begins tracking the corpse after the server made it the camera (a reconnect: the first packet arrived before
     * the corpse spawned there and was ignored) is told the camera again on the next tick, once, and only for the
     * corpse of a player still held.
     * 固定的两个边界（2026-12-12 审查）：标记落下时正在看监控的受害者立即离开监控，因此其延迟的视角包绝不会在固定之上显示远处的
     * 摄像头；服务端已把尸体设为视角之后客户端才开始追踪尸体（重连：第一个视角包先于尸体在客户端生成而到达，被忽略）时，下一刻再
     * 告知一次视角，只一次，且只针对仍被固定的玩家的尸体。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMarkEndsAMonitorViewAndALateTrackingClientGetsTheCameraAgain(TestContext context) {
        Stage stage = new Stage(context);
        BlockPos monitorPos = context.getAbsolutePos(new BlockPos(1, 2, 7));
        BlockPos cameraPos = context.getAbsolutePos(new BlockPos(3, 2, 7));
        ServerPlayerEntity watcher = null;
        try {
            placeMapBlock(stage.world, monitorPos, "trainmurdermystery:security_monitor");
            placeMapBlock(stage.world, cameraPos, "trainmurdermystery:camera");
            check(stage.world.getBlockEntity(monitorPos) instanceof MapSecurityMonitorBlockEntity,
                    "a security monitor stands there");
            MapSecurityMonitorBlockEntity monitor = (MapSecurityMonitorBlockEntity) stage.world.getBlockEntity(monitorPos);
            monitor.addCameraPosition(cameraPos);

            ServerPlayerEntity remilia = stage.join("rc_remilia", SparkDlcRoles.remilia(), -1.0, 0.0, null);
            ServerPlayerEntity bystander = stage.join("rc_by", WatheRoles.CIVILIAN, 0.0, 3.0, null);
            watcher = stage.join("rc_dead", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            check(MapSecurityMonitorViewing.enter(watcher, monitorPos, monitor)
                    && MapSecurityMonitorViewing.isViewing(watcher), "the victim is watching a monitor");

            // The mark ends the monitor view before the hold begins. / 标记在固定开始之前结束监控画面。
            GameFunctions.killPlayer(watcher, true, remilia, GameConstants.DeathReasons.KNIFE);
            RemiliaServantComponent state = RemiliaServantComponent.KEY.get(watcher);
            check(state.held() && !MapSecurityMonitorViewing.isViewing(watcher),
                    "the marked victim is held and no longer watching the monitor");
            PlayerBodyEntity body = stage.bodyOf(watcher);
            conversionTick(stage.world);
            check(watcher.getCameraEntity() == body && camerasOn(watcher, body) == 1,
                    "the hold puts the camera on the corpse once: " + camerasOn(watcher, body));
            conversionTick(stage.world);
            check(camerasOn(watcher, body) == 1, "an unchanged camera is not sent again");

            // Their client only now tracks the corpse (a reconnect). Fabric's event runs before the spawn packet, so
            // nothing is sent then; the next tick sends the camera again, once.
            // 其客户端此刻才追踪尸体（重连）。Fabric 的事件在生成包之前运行，因此当时不发送；下一刻再发送一次视角，只一次。
            EntityTrackingEvents.START_TRACKING.invoker().onStartTracking(body, watcher);
            check(camerasOn(watcher, body) == 1, "nothing goes out before the corpse's spawn packet");
            conversionTick(stage.world);
            check(watcher.getCameraEntity() == body && camerasOn(watcher, body) == 2,
                    "the next tick tells the client the corpse is the camera again: " + camerasOn(watcher, body));
            conversionTick(stage.world);
            check(camerasOn(watcher, body) == 2, "and only once");

            // Tracking another entity changes nothing. / 追踪别的实体不会改变什么。
            EntityTrackingEvents.START_TRACKING.invoker().onStartTracking(bystander, watcher);
            conversionTick(stage.world);
            check(camerasOn(watcher, body) == 2 && camerasOn(watcher, bystander) == 0,
                    "tracking another entity sends no camera");

            // Let go: tracking the corpse again is nothing to the hold. / 解除固定后：再次追踪尸体与固定无关。
            invoke(RemiliaConversionService.class, "release", new Class<?>[]{ServerPlayerEntity.class}, watcher);
            check(!state.held() && watcher.getCameraEntity() == watcher, "released, their own view back");
            EntityTrackingEvents.START_TRACKING.invoker().onStartTracking(body, watcher);
            conversionTick(stage.world);
            check(camerasOn(watcher, body) == 2, "a released player is not sent the corpse again");
        } finally {
            if (watcher != null) {
                MapSecurityMonitorViewing.release(watcher, true);
            }
            stage.restore();
            for (BlockPos pos : List.of(monitorPos, cameraPos)) {
                stage.world.setBlockState(pos, Blocks.AIR.getDefaultState());
                stage.world.setBlockState(pos.down(), Blocks.AIR.getDefaultState());
            }
        }
        context.complete();
    }

    /**
     * The forced-cooldown store {@code sparkdlc:remilia_convert} is Remilia's slot only, with the 120 s nominal, and a
     * forced cooldown raises her ready tick; a role assignment clears it.
     * 强制冷却存储 {@code sparkdlc:remilia_convert} 只是蕾米莉亚的槽位，标准冷却 120 秒，强制冷却会推后她的就绪刻；身份分配会清空它。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theForcedCooldownStoreIsHersAlone(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity remilia = stage.join("rc_remilia", SparkDlcRoles.remilia(), -2.0, 0.0, null);
            CooldownSlot slot = ForcedCooldowns.slots(remilia, CooldownKind.ROLE_SKILL).stream()
                    .filter(candidate -> RemiliaRules.CONVERT_SKILL_ID.equals(candidate.id())).findFirst()
                    .orElseThrow(() -> new GameTestException("Remilia has the conversion slot"));
            check(slot.nominalTicks().orElse(-1) == RemiliaRules.CONVERT_COOLDOWN_TICKS, "a 120 s nominal");
            int n = 0;
            for (Role other : List.of(WatheRoles.KILLER, WatheRoles.CIVILIAN, SparkDlcRoles.remiliaServant(),
                    SparkDlcRoles.catNecromancer())) {
                ServerPlayerEntity player = stage.join("rc_" + n++, other, 2.0, n, null);
                check(ForcedCooldowns.slots(player, CooldownKind.ROLE_SKILL).stream()
                                .noneMatch(candidate -> RemiliaRules.CONVERT_SKILL_ID.equals(candidate.id())),
                        other.identifier() + " has no such slot");
            }
            check(ForcedCooldowns.raise(remilia, slot, 600), "a forced cooldown writes");
            check(RemiliaComponent.KEY.get(remilia).convertCooldownRemaining(stage.world.getTime()) == 600,
                    "and raises the ready tick");
            ServerPlayerEntity victim = stage.join("rc_victim", WatheRoles.CIVILIAN, 0.0, 3.0, null);
            GameFunctions.killPlayer(victim, true, remilia, GameConstants.DeathReasons.KNIFE);
            check(!RemiliaServantComponent.KEY.get(victim).awaitingRise(), "a forced cooldown stops the conversion");
            RoleAssigned.EVENT.invoker().assignRole(remilia, SparkDlcRoles.remilia());
            check(RemiliaComponent.KEY.get(remilia).convertReadyTick() == 0L, "a role assignment clears the cooldown");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Servant lifetime / 仆从寿命 ----

    /**
     * A living servant without a timer gets its 180 s on the next tick and a role assignment in an ACTIVE round starts
     * them too. When they are over it dies once, of {@code sparkdlc:remilia_servant_expired}, with no killer. Outside
     * an ACTIVE round nobody dies, and another role with the same numbers on its component never does.
     * 没有计时的存活仆从在下一刻获得 180 秒，ACTIVE 回合中的身份分配同样开始计时。时间耗尽时它只死一次，死因
     * {@code sparkdlc:remilia_servant_expired}，没有击杀者。ACTIVE 回合之外没有人死亡，组件上有同样数值的其他职业也绝不会死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aServantDiesOnceWhenItsTimeIsUp(TestContext context) {
        Stage stage = new Stage(context);
        try {
            long now = stage.world.getTime();
            ServerPlayerEntity servant = stage.join("re_servant", SparkDlcRoles.remiliaServant(), 0.0, 0.0, null);
            RemiliaServantComponent state = RemiliaServantComponent.KEY.get(servant);
            check(state.expireTick() == 0L, "a servant made without a role assignment has no timer yet");
            lifeTick(stage.world);
            check(state.expireTick() == now + RemiliaServantRules.LIFETIME_TICKS && GameFunctions.isPlayerPlayingAndAlive(servant),
                    "it gets its 180 s on the next tick: " + state.expireTick());
            lifeTick(stage.world);
            check(GameFunctions.isPlayerPlayingAndAlive(servant) && state.expireTick() == now + RemiliaServantRules.LIFETIME_TICKS,
                    "and lives while they run");

            ServerPlayerEntity assigned = stage.join("re_assigned", SparkDlcRoles.remiliaServant(), 2.0, 0.0, null);
            RemiliaServantComponent.KEY.get(assigned).setRiseTick(now + 5L);
            RoleAssigned.EVENT.invoker().assignRole(assigned, SparkDlcRoles.remiliaServant());
            check(RemiliaServantComponent.KEY.get(assigned).expireTick() == now + RemiliaServantRules.LIFETIME_TICKS
                            && !RemiliaServantComponent.KEY.get(assigned).awaitingRise(),
                    "a role assignment in an ACTIVE round starts the 180 s and ends any wait");

            ServerPlayerEntity civilian = stage.join("re_civ", WatheRoles.CIVILIAN, -2.0, 0.0, null);
            RemiliaServantComponent.KEY.get(civilian).setExpireTick(now);
            ServerPlayerEntity remilia = stage.join("re_remilia", SparkDlcRoles.remilia(), -2.0, 2.0, null);
            RemiliaServantComponent.KEY.get(remilia).setExpireTick(now);

            state.setExpireTick(now);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.STOPPING);
            lifeTick(stage.world);
            stage.game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(GameFunctions.isPlayerPlayingAndAlive(servant), "no expiry outside an ACTIVE round");

            lifeTick(stage.world);
            check(!GameFunctions.isPlayerPlayingAndAlive(servant), "the servant died when its time was up");
            lifeTick(stage.world);
            List<Kill> deaths = KILLS.stream().filter(kill -> kill.victim() == servant).toList();
            check(deaths.size() == 1 && SparkDlcDeathReasons.REMILIA_SERVANT_EXPIRED.equals(deaths.get(0).reason())
                    && deaths.get(0).killer() == null, "once, of the expiry, with no killer: " + deaths);
            check(state.expireTick() == 0L && stage.bodiesOf(servant).size() == 1, "its timer is gone and it left a body");
            check(GameFunctions.isPlayerPlayingAndAlive(civilian) && GameFunctions.isPlayerPlayingAndAlive(remilia)
                            && GameFunctions.isPlayerPlayingAndAlive(assigned),
                    "a Civilian, Remilia and a servant whose time is not up live");

            RoleAssigned.EVENT.invoker().assignRole(assigned, WatheRoles.CIVILIAN);
            check(RemiliaServantComponent.KEY.get(assigned).expireTick() == 0L, "the assignment of another role ends the timer");

            // Even in psycho mode with armour left: the expiry is forced. / 即使处于还有护甲的狂暴中：到期是强制的。
            ServerPlayerEntity armoured = stage.join("re_armoured", SparkDlcRoles.remiliaServant(), 2.0, 2.0, null);
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(armoured);
            check(psycho.startPsycho(PsychoType.PUBLIC) && psycho.getPsychoTicks() > 0, "the psycho mode starts");
            psycho.setArmour(1);
            RemiliaServantComponent.KEY.get(armoured).setExpireTick(now);
            lifeTick(stage.world);
            check(!GameFunctions.isPlayerPlayingAndAlive(armoured), "the expiry is forced");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A servant that is alive in the round but held in spectator mode (a Taotie's belly, a Rift Gate) keeps its timer:
     * nothing is reset and nothing lands while it is held, even past the expiry, and it dies of the expiry on the first
     * tick back. Only a servant that is dead loses its timer, so one brought back by other means lives a fresh 180 s.
     * 在局中活着却被留在旁观模式（饕餮腹中、裂隙门内）的仆从保留计时：被留住期间不重置也不结算，即使已经超时；回来后的第一刻便死于
     * 到期。只有已死亡的仆从才失去计时，因此被其他方式带回来的仆从重新活 180 秒。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHeldServantKeepsItsTimerAndADeadOneLosesIt(TestContext context) {
        Stage stage = new Stage(context);
        try {
            long now = stage.world.getTime();
            ServerPlayerEntity servant = stage.join("rh_servant", SparkDlcRoles.remiliaServant(), 0.0, 0.0, null);
            RemiliaServantComponent state = RemiliaServantComponent.KEY.get(servant);
            long running = now + 100L;
            state.setExpireTick(running);
            check(servant.changeGameMode(GameMode.SPECTATOR) && servant.isSpectator()
                            && GameFunctions.isPlayerPlayingAndAlive(servant) && !stage.game.isPlayerDead(servant.getUuid()),
                    "the held servant is alive in the round and in spectator mode");
            lifeTick(stage.world);
            check(state.expireTick() == running && GameFunctions.isPlayerPlayingAndAlive(servant),
                    "held: the timer is kept, not restarted: " + state.expireTick() + " vs " + running);

            // Its time runs out while it is held. / 被留住期间时间耗尽。
            long overdue = Math.max(1L, now - 40L);
            check(overdue <= now, "the expiry is in the past");
            state.setExpireTick(overdue);
            lifeTick(stage.world);
            lifeTick(stage.world);
            check(state.expireTick() == overdue && GameFunctions.isPlayerPlayingAndAlive(servant)
                            && KILLS.stream().noneMatch(kill -> kill.victim() == servant) && stage.bodiesOf(servant).isEmpty(),
                    "held past the expiry: still alive, the timer untouched: " + state.expireTick() + " " + KILLS);

            check(servant.changeGameMode(GameMode.ADVENTURE) && !servant.isSpectator(), "the servant is let out");
            lifeTick(stage.world);
            List<Kill> deaths = KILLS.stream().filter(kill -> kill.victim() == servant).toList();
            check(!GameFunctions.isPlayerPlayingAndAlive(servant) && deaths.size() == 1
                            && SparkDlcDeathReasons.REMILIA_SERVANT_EXPIRED.equals(deaths.get(0).reason())
                            && deaths.get(0).killer() == null,
                    "an overdue servant dies of the expiry on the first tick back: " + deaths);
            check(state.expireTick() == 0L, "and its timer is gone");

            // A dead servant, spectating as the dead do, loses its timer. / 已死亡的仆从（像死者那样旁观）失去计时。
            ServerPlayerEntity gone = stage.join("rh_gone", SparkDlcRoles.remiliaServant(), 2.0, 0.0, null);
            RemiliaServantComponent goneState = RemiliaServantComponent.KEY.get(gone);
            goneState.setExpireTick(running);
            stage.game.markPlayerDead(gone.getUuid());
            check(gone.changeGameMode(GameMode.SPECTATOR) && !GameFunctions.isPlayerPlayingAndAlive(gone),
                    "the other servant is dead and spectating");
            lifeTick(stage.world);
            check(goneState.expireTick() == 0L, "a dead servant loses its timer: " + goneState.expireTick());
            check(gone.changeGameMode(GameMode.ADVENTURE), "it is brought back by other means");
            stage.alive(gone);
            lifeTick(stage.world);
            check(goneState.expireTick() == now + RemiliaServantRules.LIFETIME_TICKS
                            && GameFunctions.isPlayerPlayingAndAlive(gone),
                    "and lives a fresh 180 s when brought back: " + goneState.expireTick());
            check(KILLS.stream().noneMatch(kill -> kill.victim() == gone), "nothing killed it");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Environment and the use lock / 环境与使用锁 ----

    /**
     * Water gives Slowness II and the "cannot use" status for 60 ticks and tells the servant once; light gives the
     * Slowness alone; nothing gives nothing. A check of a servant standing in water finds the water.
     * 水给予 60 刻的缓慢 II 与“无法使用”状态，并只告诉仆从一次；光照只给缓慢；什么都没有则什么都不给。对站在水中的仆从的一次检查会
     * 发现水。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void waterAndLightSlowAndWaterLocksItems(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity dry = stage.join("rw_dry", SparkDlcRoles.remiliaServant(), 0.0, 0.0, heard);
            apply(dry, Fear.NONE);
            check(!dry.hasStatusEffect(StatusEffects.SLOWNESS) && !TaotieHeadDaze.isDazed(dry) && heard.isEmpty(),
                    "nothing to fear, nothing given");

            apply(dry, Fear.LIGHT);
            StatusEffectInstance slow = dry.getStatusEffect(StatusEffects.SLOWNESS);
            check(slow != null && slow.getAmplifier() == 1 && slow.getDuration() == RemiliaServantRules.ENVIRONMENT_EFFECT_TICKS
                            && RemiliaServantRules.ENVIRONMENT_EFFECT_TICKS == 60,
                    "light: Slowness II for 60 ticks: " + slow);
            check(!TaotieHeadDaze.isDazed(dry), "light locks nothing");
            apply(dry, Fear.LIGHT);
            check(heard.equals(List.of(LIGHT_KEY)), "told once when it begins: " + heard);

            List<String> wetHeard = new ArrayList<>();
            ServerPlayerEntity wet = stage.join("rw_wet", SparkDlcRoles.remiliaServant(), 2.0, 0.0, wetHeard);
            touchingWater(wet, true);
            invoke(RemiliaServantEnvironment.class, "check", new Class<?>[]{ServerWorld.class, ServerPlayerEntity.class},
                    stage.world, wet);
            StatusEffectInstance wetSlow = wet.getStatusEffect(StatusEffects.SLOWNESS);
            check(wetSlow != null && wetSlow.getAmplifier() == 1
                    && wetSlow.getDuration() == RemiliaServantRules.ENVIRONMENT_EFFECT_TICKS, "water: Slowness II: " + wetSlow);
            check(TaotieHeadDaze.isDazed(wet), "water: weapons and items are locked");
            invoke(RemiliaServantEnvironment.class, "check", new Class<?>[]{ServerWorld.class, ServerPlayerEntity.class},
                    stage.world, wet);
            check(wetHeard.equals(List.of(WATER_KEY)), "told once when it begins: " + wetHeard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The "cannot use" status is what the gates read, never the role: with it a servant and a Civilian alike are
     * refused the knife, the gun, any item, entity use and attacks, and their knife-stab and gun-shot payloads are on
     * the dropped list; without it a servant uses the same things exactly as a Civilian does. The shop payload is not
     * on the list.
     * 各处门槛读取的是“无法使用”状态，从不是职业：带有它时，仆从与平民同样被拒绝使用刀、枪、任何物品、实体使用与攻击，他们的刀刺与
     * 开枪数据包也在被丢弃之列；没有它时，仆从使用这些东西与平民完全一样。商店数据包不在该列表中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theUseLockReadsTheStatusNotTheRole(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity servant = stage.join("ru_servant", SparkDlcRoles.remiliaServant(), 0.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("ru_civ", WatheRoles.CIVILIAN, 2.0, 0.0, null);
            ServerPlayerEntity target = stage.join("ru_target", WatheRoles.CIVILIAN, 1.0, -3.0, null);
            boolean usedSomething = false;
            for (Item held : List.of(WatheItems.LOCKPICK, WatheItems.KNIFE, WatheItems.REVOLVER)) {
                servant.setStackInHand(Hand.MAIN_HAND, new ItemStack(held));
                civilian.setStackInHand(Hand.MAIN_HAND, new ItemStack(held));
                // Uses only while free: a free attack with a weapon would really hit the target.
                // 自由状态下只测使用：自由状态下用武器攻击会真的打中目标。
                List<ActionResult> servantFree = uses(servant, target);
                List<ActionResult> civilianFree = uses(civilian, target);
                check(servantFree.equals(civilianFree), held + ": a servant without the status is answered as a Civilian is: "
                        + servantFree + " vs " + civilianFree);
                usedSomething |= servantFree.stream().anyMatch(result -> result != ActionResult.FAIL);

                // The servant's own passive gives the status; the Civilian gets the same status directly.
                // 仆从由自己的被动获得该状态；平民直接获得同一状态。
                apply(servant, Fear.WATER);
                TaotieHeadDaze.apply(civilian, RemiliaServantRules.ENVIRONMENT_EFFECT_TICKS);
                for (ServerPlayerEntity locked : List.of(servant, civilian)) {
                    List<ActionResult> refused = new ArrayList<>(uses(locked, target));
                    refused.addAll(attacks(locked, target));
                    check(refused.stream().allMatch(result -> result == ActionResult.FAIL),
                            held + ": with the status every use and attack is refused for "
                                    + stage.game.getRole(locked).identifier() + ": " + refused);
                }
                check(GameFunctions.isPlayerPlayingAndAlive(target), held + ": nothing reached the target");
                TaotieHeadDaze.clear(servant);
                TaotieHeadDaze.clear(civilian);
                check(!TaotieHeadDaze.isDazed(servant) && !TaotieHeadDaze.isDazed(civilian), "the status is gone");
            }
            check(usedSomething, "a servant without the status is not refused everything");
            check(TaotieHeadRules.isDazeBlockedPayload(Identifier.of("wathe", "knifestab"))
                            && TaotieHeadRules.isDazeBlockedPayload(Identifier.of("wathe", "gunshoot"))
                            && TaotieHeadRules.isDazeBlockedPayload(Identifier.of("sparkdlc", "medical_treat")),
                    "the knife stab, the gun shot and medical treatment are dropped for whoever holds the status");
            check(!TaotieHeadRules.isDazeBlockedPayload(Identifier.of("wathe", "storebuy")), "buying is not");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Shop / 商店 ----

    /**
     * The servant keeps StarRailExpress's rows (owner 2026-12-11: "仆从的商店不全。与残月核对"): Wathe's knife, revolver
     * and grenade rows in Wathe's order, untouched (the lights-off is the tablet's in this mod and its row leaves every
     * shop), then the static rope deployer. No mood item, poison, lockpick or M67, although the grenade row is
     * there. Wathe's killer and Remilia keep the whole killer shop at the same prices: an item the mod already had
     * keeps its price in a crossover shop (owner 2026-12-11).
     * 仆从保留残月的商品（所有者 2026-12-11：“仆从的商店不全。与残月核对”）：按 Wathe 顺序的刀、左轮与手雷条目，原样不动（在本
     * 模组中关灯属于平板，其条目会从所有商店移除）：末尾追加包芯静力绳放置器。没有疯魔、毒药、开锁器，虽有手雷条目也没有 M67。Wathe
     * 杀手与蕾米莉亚保留完整的杀手商店，价格相同：本模组原本就有的物品在联动商店中沿用其价格（所有者
     * 2026-12-11）。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theServantShopSellsKnifeRevolverGrenadeAndStaticRopeDeployer(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity killer = stage.join("rs_killer", WatheRoles.KILLER, 0.0, 2.0, null);
            List<ShopEntry> killerShop = ShopUtils.getShopEntriesForPlayer(killer);
            List<String> killerIds = killerShop.stream().map(ShopEntry::id).toList();
            check(killerIds.size() > 3 && killerIds.contains("lockpick") && killerIds.contains(StaticRopeRules.SHOP_ENTRY_ID)
                            && killerIds.contains(M67ShopService.ENTRY_ID),
                    "Wathe's killer keeps its whole shop, the M67 beside its grenade: " + killerIds);

            ServerPlayerEntity remilia = stage.join("rs_remilia", SparkDlcRoles.remilia(), -2.0, 0.0, null);
            check(ShopUtils.getShopEntriesForPlayer(remilia).stream().map(ShopEntry::id).toList().equals(killerIds),
                    "Remilia's shop is the killer shop: "
                            + ShopUtils.getShopEntriesForPlayer(remilia).stream().map(ShopEntry::id).toList());
            check(ShopUtils.getShopEntriesForPlayer(remilia).stream().map(ShopEntry::price).toList()
                            .equals(killerShop.stream().map(ShopEntry::price).toList()),
                    "Remilia pays the killer's prices: "
                            + ShopUtils.getShopEntriesForPlayer(remilia).stream().map(ShopEntry::price).toList());

            ServerPlayerEntity servant = stage.join("rs_servant", SparkDlcRoles.remiliaServant(), 2.0, 0.0, null);
            List<ShopEntry> entries = ShopUtils.getShopEntriesForPlayer(servant);
            List<String> ids = entries.stream().map(ShopEntry::id).toList();
            check(ids.equals(List.of("knife", "revolver", "grenade", StaticRopeRules.SHOP_ENTRY_ID)),
                    "the knife, revolver, grenade and static rope deployer: " + ids);
            for (ShopEntry row : entries) {
                ShopEntry wathe = killerShop.stream().filter(entry -> row.id().equals(entry.id())).findFirst()
                        .orElseThrow(() -> new GameTestException("Wathe's killer shop has " + row.id()));
                check(row.price() == wathe.price() && ItemStack.areItemsEqual(row.stack(), wathe.stack())
                                && row.maxStock() == wathe.maxStock() && row.cooldownTicks() == wathe.cooldownTicks(),
                        "Wathe's " + row.id() + " row as it is: " + row.price() + " stock " + row.maxStock());
            }
            check(entries.get(0).stack().isOf(WatheItems.KNIFE) && entries.get(1).stack().isOf(WatheItems.REVOLVER)
                    && entries.get(2).stack().isOf(WatheItems.GRENADE), "Wathe's own items");

            int knifePrice = entries.get(0).price();
            int revolverPrice = entries.get(1).price();
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(servant);
            shop.initializeShop(entries);
            shop.setBalance(knifePrice + revolverPrice + 5);
            shop.tryBuy(0);
            shop.tryBuy(1);
            check(shop.getBalance() == 5 && count(servant, WatheItems.KNIFE) == 1 && count(servant, WatheItems.REVOLVER) == 1,
                    "a knife and a revolver for their prices: " + shop.getBalance());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The killers' instinct draws a living servant in the servant's role colour (owner 2026-12-14), and leaves every
     * other player to the usual killer colours: a plain Wathe killer and Remilia stay Wathe's killer red (no answer
     * here), a civilian stays the passenger green; a dead servant, a servant in creative and the viewer itself get
     * nothing either.
     * 杀手本能把存活的仆从画成仆从的职业色（所有者 2026-12-14），其他玩家仍按通常的杀手颜色：普通的 Wathe 杀手与蕾米莉亚仍是 Wathe 的
     * 杀手红（这里不作答），平民仍是乘客绿；死亡的仆从、创造模式的仆从与观察者自己同样不作答。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theKillersInstinctShowsAServantInItsRoleColour(TestContext context) {
        check(RemiliaServantInstinctRules.SERVANT_COLOR == RemiliaServantRules.ROLE_COLOR
                && RemiliaServantInstinctRules.SERVANT_COLOR == 0x716279, "the servant's role colour");
        check(Integer.valueOf(RemiliaServantInstinctRules.SERVANT_COLOR)
                        .equals(RemiliaServantInstinctRules.killerInstinctColor(true, false, true, false, false))
                        && RemiliaServantInstinctRules.killerInstinctColor(false, false, true, false, false) == null
                        && RemiliaServantInstinctRules.killerInstinctColor(true, false, false, false, false) == null
                        && RemiliaServantInstinctRules.killerInstinctColor(true, false, true, true, false) == null
                        && RemiliaServantInstinctRules.killerInstinctColor(true, false, true, false, true) == null,
                "only a living servant other than the viewer, not spectating or in creative");
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity killer = stage.join("ri_killer", WatheRoles.KILLER, 0.0, 2.0, null);
            ServerPlayerEntity other = stage.join("ri_other", WatheRoles.KILLER, 2.0, 2.0, null);
            ServerPlayerEntity remilia = stage.join("ri_remilia", SparkDlcRoles.remilia(), -2.0, 0.0, null);
            ServerPlayerEntity servant = stage.join("ri_servant", SparkDlcRoles.remiliaServant(), 2.0, 0.0, null);
            ServerPlayerEntity civilian = stage.join("ri_civ", WatheRoles.CIVILIAN, -2.0, 2.0, null);
            GameWorldComponent game = stage.game;
            check(Integer.valueOf(RemiliaServantRules.ROLE_COLOR)
                            .equals(RemiliaServantInstinctRules.killerInstinctColor(killer, servant, game))
                            && Integer.valueOf(RemiliaServantRules.ROLE_COLOR)
                            .equals(RemiliaServantInstinctRules.killerInstinctColor(remilia, servant, game)),
                    "a killer and Remilia see the servant in its role colour");
            check(RemiliaServantInstinctRules.killerInstinctColor(killer, other, game) == null
                            && RemiliaServantInstinctRules.killerInstinctColor(servant, killer, game) == null
                            && RemiliaServantInstinctRules.killerInstinctColor(killer, remilia, game) == null
                            && RemiliaServantInstinctRules.killerInstinctColor(killer, civilian, game) == null,
                    "a plain killer, Remilia and a civilian keep the usual killer-instinct colours");
            check(RemiliaServantInstinctRules.killerInstinctColor(servant, servant, game) == null,
                    "the servant itself gets no answer");
            servant.changeGameMode(GameMode.CREATIVE);
            check(GameFunctions.isPlayerSpectatingOrCreative(servant)
                            && RemiliaServantInstinctRules.killerInstinctColor(killer, servant, game) == null,
                    "a servant in creative gets no answer (Wathe's own exclusion)");
            servant.changeGameMode(GameMode.ADVENTURE);
            check(Integer.valueOf(RemiliaServantRules.ROLE_COLOR)
                            .equals(RemiliaServantInstinctRules.killerInstinctColor(killer, servant, game)),
                    "and back in adventure it is coloured again");
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().add(servant.getUuid());
            check(!GameFunctions.isPlayerPlayingAndAlive(servant)
                            && RemiliaServantInstinctRules.killerInstinctColor(killer, servant, game) == null,
                    "a dead servant gets no answer");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    /** The consent callback's body: the dead player's answer. / 确认回调的方法体：死者的答复。 */
    private static boolean answered(ServerPlayerEntity dead, boolean consent) {
        return (boolean) invoke(RemiliaConversionService.class, "answered",
                new Class<?>[]{ServerPlayerEntity.class, boolean.class}, dead, consent);
    }

    private static void conversionTick(ServerWorld world) {
        invoke(RemiliaConversionService.class, "tick", new Class<?>[]{ServerWorld.class}, world);
    }

    /**
     * The end-of-tick step that turns the queued deaths of this tick into Wraiths (private in production).
     * 把本刻排队的死亡转化为冤魂的刻末步骤（生产代码中为私有）。
     */
    private static void wraithConversions(ServerWorld world) {
        invoke(WraithConversion.class, "finishActivations", new Class<?>[]{MinecraftServer.class}, world.getServer());
    }

    /**
     * One line of player chat from {@code speaker} on its way to {@code recipient}, as vanilla's broadcast sends it.
     * {@code speaker} 的一条玩家聊天发往 {@code recipient}，与原版广播的发送方式相同。
     */
    private static void say(ServerPlayerEntity speaker, ServerPlayerEntity recipient) {
        recipient.sendChatMessage(SentMessage.of(SignedMessage.ofUnsigned(speaker.getUuid(), "hello")), false,
                MessageType.params(MessageType.CHAT, speaker));
    }

    private static int chatLinesTo(ServerPlayerEntity player) {
        return ((ListeningNetworkHandler) player.networkHandler).chatLines;
    }

    /** How many camera packets sent to {@code player} named {@code target}. / 发给该玩家、指向 {@code target} 的视角包数量。 */
    private static long camerasOn(ServerPlayerEntity player, Entity target) {
        return ((ListeningNetworkHandler) player.networkHandler).cameras.stream()
                .filter(packet -> packet.getEntity(player.getWorld()) == target)
                .count();
    }

    /** A map-content block by its exact id, on stone. / 按精确 ID 放置的地图内容方块，下面垫石头。 */
    private static void placeMapBlock(ServerWorld world, BlockPos pos, String id) {
        Identifier key = Identifier.of(id);
        check(Registries.BLOCK.containsId(key), "the block " + id + " is registered");
        world.setBlockState(pos.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(pos, Registries.BLOCK.get(key).getDefaultState());
    }

    /**
     * What a real client does on joining: it announces, over {@code minecraft:register}, that it can receive the
     * revival offer. The packet is decoded from its wire bytes and handed to the player's own handler, so Fabric reads
     * it as it reads a client's; after it {@code RevivalOffers.offer} can ask this fake player.
     * 真实客户端加入时所做的事：通过 {@code minecraft:register} 声明自己能接收复活邀请。数据包由其线上字节解码后交给玩家自己的
     * 处理器，因此 Fabric 读取它的方式与读取客户端的相同；此后 {@code RevivalOffers.offer} 就能询问这名假玩家。
     */
    private static void announceOfferChannel(ServerPlayerEntity player) {
        Identifier channel = RevivalOfferPackets.Offer.ID.id();
        PacketByteBuf wire = new PacketByteBuf(Unpooled.buffer());
        wire.writeIdentifier(Identifier.ofVanilla("register"));
        wire.writeBytes(channel.toString().getBytes(StandardCharsets.US_ASCII));
        player.networkHandler.onCustomPayload(CustomPayloadC2SPacket.CODEC.decode(wire));
        check(ServerPlayNetworking.canSend(player, RevivalOfferPackets.Offer.ID),
                player.getGameProfile().getName() + " can receive the revival offer");
    }

    /** Every revival offer payload sent to {@code player}, opening or closing. / 发给该玩家的每个复活邀请数据包（打开或关闭）。 */
    private static List<RevivalOfferPackets.Offer> offersTo(ServerPlayerEntity player) {
        return ((ListeningNetworkHandler) player.networkHandler).offers;
    }

    private static void lifeTick(ServerWorld world) {
        invoke(RemiliaServantLifeService.class, "tick", new Class<?>[]{ServerWorld.class}, world);
    }

    private static void apply(ServerPlayerEntity servant, Fear fear) {
        invoke(RemiliaServantEnvironment.class, "apply", new Class<?>[]{ServerPlayerEntity.class, Fear.class}, servant, fear);
    }

    private static ActionResult useEntity(ServerPlayerEntity player, PlayerBodyEntity body, @Nullable EntityHitResult hit) {
        return (ActionResult) invoke(RemiliaDeathCauseService.class, "onUseEntity",
                new Class<?>[]{PlayerEntity.class, World.class, Hand.class, Entity.class, EntityHitResult.class},
                player, player.getWorld(), Hand.MAIN_HAND, body, hit);
    }

    /**
     * What the whole events answer {@code player} holding its main-hand item for an item use and an entity use: every
     * listener of the mod, Wathe and NoellesRoles in its phase.
     * 完整事件对手持主手物品的 {@code player} 的物品使用与实体使用的答复：本模组、Wathe 与 NoellesRoles 的每个监听器都按其阶段参与。
     */
    private static List<ActionResult> uses(ServerPlayerEntity player, ServerPlayerEntity target) {
        World world = player.getWorld();
        return List.of(
                UseItemCallback.EVENT.invoker().interact(player, world, Hand.MAIN_HAND).getResult(),
                UseEntityCallback.EVENT.invoker().interact(player, world, Hand.MAIN_HAND, target, null));
    }

    /** The same for an entity attack and a block attack. / 实体攻击与方块攻击同理。 */
    private static List<ActionResult> attacks(ServerPlayerEntity player, ServerPlayerEntity target) {
        World world = player.getWorld();
        return List.of(
                AttackEntityCallback.EVENT.invoker().interact(player, world, Hand.MAIN_HAND, target, null),
                AttackBlockCallback.EVENT.invoker().interact(player, world, Hand.MAIN_HAND, BlockPos.ORIGIN, Direction.UP));
    }

    /** Vanilla's "in water" flag of an entity nobody ticks. / 没有人推进其刻的实体的原版“在水中”标记。 */
    private static void touchingWater(ServerPlayerEntity player, boolean touching) {
        try {
            Field field = Entity.class.getDeclaredField("touchingWater");
            field.setAccessible(true);
            field.setBoolean(player, touching);
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the entity has no water flag: " + e);
        }
        check(player.isTouchingWaterOrRain() == touching, "the water flag is read");
    }

    private static List<String> items(ServerPlayerEntity player) {
        List<String> items = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (!stack.isEmpty()) {
                items.add(slot + ":" + stack.getItem() + "x" + stack.getCount());
            }
        }
        return items;
    }

    private static int filledSlots(ServerPlayerEntity player) {
        int filled = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (!player.getInventory().getStack(slot).isEmpty()) {
                filled++;
            }
        }
        return filled;
    }

    private static int count(ServerPlayerEntity player, Item item) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /**
     * A private or package-private body of a role service; reflection, since production keeps it so and the rules
     * forbid a test-only accessor. / 职业服务的私有或包私有方法体；生产代码保持如此，规则又禁止只为测试添加访问器，因此通过反射调用。
     */
    private static Object invoke(Class<?> owner, String name, Class<?>[] types, Object... args) {
        try {
            Method method = owner.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name + " is gone; update this test", e);
        }
    }

    /**
     * One faked running round in classic mode and its cast. Everything it changes is put back in {@link #restore}.
     * 一场原模式下伪造的进行中对局及其参与者。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        final Vec3d centre;
        private final HealthModeComponent mode;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int startingKillersBefore;
        private final int psychosBefore;

        Stage(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            startingKillersBefore = game.getStartingKillerCount();
            psychosBefore = game.getPsychosActive();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            mode.setEnabled(false);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            CatReviveWorldComponent.KEY.get(world).clear();
            startRecording();
        }

        ServerPlayerEntity join(String name, Role role, double east, double south, @Nullable List<String> heard) {
            ServerPlayerEntity player = newPlayer(world, name, heard);
            player.setPosition(centre.add(east, 0.0, south));
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        /** Takes a player off Wathe's dead list. / 把玩家移出 Wathe 的死亡名单。 */
        void alive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the player is alive again");
        }

        PlayerBodyEntity bodyOf(ServerPlayerEntity player) {
            List<PlayerBodyEntity> bodies = bodiesOf(player);
            check(bodies.size() == 1, "one corpse of " + player.getGameProfile().getName() + ": " + bodies.size());
            return bodies.get(0);
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                    corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            stopRecording();
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                online.remove(uuid, player);
                playerList.remove(player);
                PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                if (psycho.getPsychoTicks() > 0) {
                    psycho.stopPsycho();
                }
                bodiesOf(player).forEach(Entity::discard);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            CatReviveWorldComponent.KEY.get(world).clear();
            game.setStartingKillerCount(startingKillersBefore);
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            mode.setEnabled(modeBefore);
        }
    }

    /**
     * Records every death Wathe commits while a {@link Stage} is open. The listener is registered once and stays; it
     * does nothing outside a stage of this class.
     * 在 {@link Stage} 打开期间记录 Wathe 落定的每一次死亡。监听器只注册一次并一直保留；在本类的对局之外不做任何事。
     */
    private static synchronized void startRecording() {
        if (!listening) {
            listening = true;
            KillPlayer.AFTER.register((victim, killer, reason) -> {
                if (recording) {
                    KILLS.add(new Kill(victim, killer, reason));
                }
            });
        }
        recording = true;
        KILLS.clear();
    }

    private static synchronized void stopRecording() {
        recording = false;
        KILLS.clear();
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

    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-remilia-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /**
     * Sends nothing; keeps the translation key of every system or action-bar line, every revival offer payload and
     * every camera packet, and counts the player chat lines and the chat lines without a player sender.
     * 不发送；记下每条系统或动作栏文本的翻译键、每个复活邀请数据包与每个视角包，并统计玩家聊天与没有玩家发送者的聊天的条数。
     */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        final List<RevivalOfferPackets.Offer> offers = new ArrayList<>();
        final List<SetCameraEntityS2CPacket> cameras = new ArrayList<>();
        int chatLines;
        int consoleLines;
        private final @Nullable List<String> heard;

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof CustomPayloadS2CPacket custom
                    && custom.payload() instanceof RevivalOfferPackets.Offer offer) {
                offers.add(offer);
            }
            if (packet instanceof SetCameraEntityS2CPacket camera) {
                cameras.add(camera);
            }
            if (packet instanceof ChatMessageS2CPacket) {
                chatLines++;
            }
            if (packet instanceof ProfilelessChatMessageS2CPacket) {
                consoleLines++;
            }
            if (heard != null && packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
        }
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
