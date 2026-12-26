package dev.caecorthus.sparkdlc.role.neutral.cat;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.judge.PoliceSlotAssignmentService;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerRules;
import dev.caecorthus.sparkdlc.role.killer.commander.CommanderRole;
import dev.caecorthus.sparkdlc.role.killer.natsume.NatsumeRules;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.trait.api.Trait;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.trait.api.TraitRegistry;
import dev.caecorthus.sparkdlc.trait.civilian.DopamineTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.component.TraitWorldComponent;
import dev.doctor4t.wathe.api.Faction;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.RoleSelectionContext;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameRoundEndComponent;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.ScoreboardRoleSelectorComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The killer role of a Schrödinger's Cat killed by the killer faction (owner 2026-12-09: "被转换后优先成为凶手阵营的特殊
 * 职业，没有再变成白板"): the pure rules of {@link SchrodingersCatKillerPool}, its live pool against the real game
 * component (the round start's killer pool minus the Hunter and the roles with a role-required trait; switched-off,
 * held and never-dealt roles stay out; the plain killer only when nothing is left), and the real path on a ticking
 * server: a cat killed through {@code GameFunctions.killPlayer} vanishes for
 * {@link SchrodingersCatRules#SPECTRE_TICKS} and gets up as an unheld special killer, as the plain killer when every
 * special is switched off, and still as a police role when a civilian killed it.
 *
 * <p>The pool tests change only the role switches and add holders by UUID; they run in the default batch and put both
 * back before returning. The end-to-end tests keep a faked ACTIVE round for some sixty real ticks (the spectre is
 * advanced by {@code END_SERVER_TICK}), so each has its own batch, like {@code NooseGameTest}: the default batch's tests
 * rewrite the shared round state while running beside it. Their cast is real server players that never join and never
 * tick themselves, listed as online for the test's span.</p>
 *
 * 被杀手阵营杀死的薛定谔之猫所得的杀手职业（所有者 2026-12-09：“被转换后优先成为凶手阵营的特殊职业，没有再变成白板”）：
 * {@link SchrodingersCatKillerPool} 的纯规则；对真实对局组件读取的实时职业池（开局杀手池去掉猎人与带职业必带词条的职业；已关闭、
 * 已被占用、从不发放的职业都不在其中；一个都不剩时才给普通杀手）；以及在真实运行的服务器上的完整路径：经
 * {@code GameFunctions.killPlayer} 被杀的猫消失 {@link SchrodingersCatRules#SPECTRE_TICKS} 后以未被占用的特殊杀手身份起身，
 * 所有特殊杀手都关闭时为普通杀手，被乘客所杀时仍为警职。职业池测试只改动职业开关并按 UUID 添加持有者，在默认批次中运行并在返回前
 * 全部恢复。端到端测试要让伪造的 ACTIVE 对局持续约六十个真实刻（幽魂由 {@code END_SERVER_TICK} 推进），因此与
 * {@code NooseGameTest} 一样各自单独成批：默认批次的测试会改写共享的对局状态。参与者是从不加入、自身不执行 tick 的真实服务端
 * 玩家，仅在测试期间登记为在线。
 */
public final class SchrodingersCatKillerPoolGameTest implements FabricGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");
    /** Ticks after the lethal hit at which the cat is surely up again. / 致命一击后猫必定已起身的刻数。 */
    private static final int RISEN_AFTER = SchrodingersCatRules.SPECTRE_TICKS + 2;
    /** Ticks after the lethal hit at which it is surely still vanished. / 致命一击后猫必定仍在消失中的刻数。 */
    private static final int VANISHED_AT = SchrodingersCatRules.SPECTRE_TICKS - 10;

    /**
     * The role each player was last assigned through {@code RoleAssigned} while a {@link Round} is open. The listener is
     * registered by the first test, after every default-phase listener of the mod (all but the Conscience
     * walkie-talkie strip, which has a later phase), so it hears an assignment only when none of them threw (the
     * service logs such a failure and carries on).
     * {@link Round} 打开期间每名玩家最近一次经 {@code RoleAssigned} 获得的身份。监听器由第一个测试注册，排在本模组所有默认阶段
     * 监听器之后（只有善良词条的对讲机移除处于更晚的阶段），因此只有在它们都没有抛出异常时才会收到（服务端对这类故障只记录
     * 日志并继续）。
     */
    private static final Map<UUID, Role> ASSIGNED = new HashMap<>();
    private static boolean listening;
    private static boolean recording;

    // ---- Pure rules / 纯规则 ----

    /**
     * {@code pick}: the plain killer for an empty list whatever the roll, a special for any other list whatever the
     * roll (it wraps, negative rolls included). {@code available}: enabled, appearing and unheld, nothing else.
     * {@code pick}：列表为空时无论点数都给普通杀手，否则无论点数都给特殊杀手（点数循环取用，包括负数）。{@code available}：
     * 已启用、满足出现条件且无人担任，仅此一种。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aSpecialIsPickedFirstAndThePlainKillerOnlyWhenNoneIsLeft(TestContext context) {
        Role ninja = SparkDlcRoles.ninja();
        Role kidnapper = SparkDlcRoles.kidnapper();
        List<Role> two = List.of(ninja, kidnapper);
        for (int roll : new int[]{Integer.MIN_VALUE, -7, -1, 0, 1, 2, 99, Integer.MAX_VALUE}) {
            check(SchrodingersCatKillerPool.pick(List.of(), roll) == WatheRoles.KILLER,
                    "no special left: the plain killer (roll " + roll + ")");
            check(SchrodingersCatKillerPool.pick(List.of(ninja), roll) == ninja,
                    "one special left: that one (roll " + roll + ")");
            check(two.contains(SchrodingersCatKillerPool.pick(two, roll)), "two specials: one of them (roll " + roll + ")");
        }
        check(SchrodingersCatKillerPool.pick(two, 0) == ninja && SchrodingersCatKillerPool.pick(two, 1) == kidnapper
                        && SchrodingersCatKillerPool.pick(two, 2) == ninja
                        && SchrodingersCatKillerPool.pick(two, -1) == kidnapper,
                "the roll walks the list and wraps");
        for (int bits = 0; bits < 8; bits++) {
            boolean enabled = (bits & 1) != 0;
            boolean appears = (bits & 2) != 0;
            boolean held = (bits & 4) != 0;
            // Only "enabled, appears, not held" (bits 011) is available. / 只有“已启用、可出现、无人担任”（011）可用。
            check(SchrodingersCatKillerPool.available(enabled, appears, held) == (bits == 3),
                    "available(" + enabled + ", " + appears + ", " + held + ")");
        }
        context.complete();
    }

    /**
     * A special killer is a killer-faction role outside Wathe's vanilla and special lists: SparkDLC's and NoellesRoles'
     * killers are; the plain killer, civilians, police, the Witch faction, Team Jiahao, neutrals and null are not.
     * 特殊杀手是不在 Wathe 原版与特殊列表中的杀手阵营职业：SparkDLC 与 NoellesRoles 的杀手都是；普通杀手、乘客、警职、魔女
     * 阵营、嘉豪阵营、中立与 null 都不是。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyKillerFactionRolesOutsideWathesListsAreSpecialKillers(TestContext context) {
        for (Role special : List.of(SparkDlcRoles.ninja(), SparkDlcRoles.kidnapper(), SparkDlcRoles.catNecromancer(),
                SparkDlcRoles.hunter(), commander(), natsume(), Noellesroles.SWAPPER, Noellesroles.PHANTOM,
                Noellesroles.MORPHLING)) {
            check(SchrodingersCatKillerPool.isSpecialKiller(special), special.identifier() + " is a special killer");
        }
        for (Role other : List.of(WatheRoles.KILLER, WatheRoles.CIVILIAN, WatheRoles.VIGILANTE,
                SparkDlcRoles.blackRaven(), SparkDlcRoles.bewitched(), SparkDlcRoles.grandWitch(),
                SparkDlcRoles.insider(), SparkDlcRoles.schrodingersCat(), Noellesroles.JESTER)) {
            check(!SchrodingersCatKillerPool.isSpecialKiller(other), other.identifier() + " is no special killer");
        }
        check(!SchrodingersCatKillerPool.isSpecialKiller(null), "null is no special killer");
        context.complete();
    }

    /**
     * What a mid-round assignment cannot complete is left out: the Hunter (dealt only with an Orthopedist) and the roles
     * with a role-required trait, the Commander and Natsume Anan; the Ninja and the Kidnapper are whole.
     * 对局中途无法补全的职业被排除：猎人（只与骨科大夫一同发放）以及带职业必带词条的指挥官与夏目安安；忍者与绑架者是完整的。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void partnerAndRequiredTraitRolesAreNotGivenMidRound(TestContext context) {
        check(SparkTraitsApi.hasRoleRequiredTrait(commander()) && SparkTraitsApi.hasRoleRequiredTrait(natsume()),
                "the Commander and Natsume Anan have a role-required trait");
        check(!SparkTraitsApi.hasRoleRequiredTrait(SparkDlcRoles.ninja())
                        && !SparkTraitsApi.hasRoleRequiredTrait(SparkDlcRoles.hunter())
                        && !SparkTraitsApi.hasRoleRequiredTrait(WatheRoles.KILLER)
                        && !SparkTraitsApi.hasRoleRequiredTrait(null),
                "the Ninja, the Hunter, the plain killer and null have none");
        // Dio (2026-12-09) is dealt only with a Jotaro, like the Hunter with an Orthopedist.
        // 迪奥（2026-12-09）只与承太郎一同发放，与猎人和骨科大夫的关系相同。
        for (Role left : List.of(SparkDlcRoles.hunter(), SparkDlcRoles.dio(), commander(), natsume())) {
            check(!SchrodingersCatKillerPool.completesMidRound(left), left.identifier() + " is not given mid-round");
        }
        for (Role whole : List.of(SparkDlcRoles.ninja(), SparkDlcRoles.kidnapper(), SparkDlcRoles.catNecromancer(),
                Noellesroles.SWAPPER)) {
            check(SchrodingersCatKillerPool.completesMidRound(whole), whole.identifier() + " is whole mid-round");
        }
        context.complete();
    }

    // ---- Live pool / 实时职业池 ----

    /**
     * Many draws against the real game component give exactly the round start's killer pool (Wathe's
     * {@code assignKillers} filter, written out here) minus the Hunter, the Commander and Natsume Anan: a switched-off
     * role (Kidnapper), a held one (Swapper) and the never-dealt Cat Killer and Saboteur never come out, and every other
     * member does.
     * 对真实对局组件多次抽取，结果恰好是开局杀手池（此处按 Wathe {@code assignKillers} 的筛选条件写出）去掉猎人、指挥官与夏目
     * 安安：已关闭的（绑架者）、已被占用的（换位者）以及从不发放的猫娘杀手与破坏者都不会出现，其余成员全部出现。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void drawsAreTheRoundStartPoolWithoutTheRolesLeftOut(TestContext context) {
        Switches switches = new Switches(context);
        try {
            GameWorldComponent game = switches.game;
            Role ninja = SparkDlcRoles.ninja();
            Role kidnapper = SparkDlcRoles.kidnapper();
            Role hunter = SparkDlcRoles.hunter();
            Role swapper = Noellesroles.SWAPPER;
            // The Hunter appears only while the Orthopedist is enabled. / 猎人只在骨科大夫启用时才会出现。
            // Dio appears only while Jotaro is enabled. / 迪奥只在承太郎启用时才会出现。
            Role dio = SparkDlcRoles.dio();
            for (Role on : List.of(ninja, hunter, SparkDlcRoles.orthopedist(), dio, SparkDlcRoles.jotaro(), commander(),
                    natsume(), swapper, SparkDlcRoles.catNecromancer())) {
                game.setRoleEnabled(on, true);
            }
            game.setRoleEnabled(kidnapper, false);
            switches.holder(swapper);
            RoleSelectionContext round = switches.players(24);

            Set<Role> roundStart = new LinkedHashSet<>();
            for (Role role : WatheRoles.ROLES) {
                if (role.getFaction() == Faction.KILLER && !WatheRoles.VANILLA_ROLES.contains(role)
                        && game.isRoleEnabled(role) && role.shouldAppear(round) && game.getAllWithRole(role).isEmpty()) {
                    roundStart.add(role);
                }
            }
            check(roundStart.containsAll(List.of(ninja, hunter, dio, commander(), natsume(),
                            SparkDlcRoles.catNecromancer())),
                    "the round start could deal the Ninja, the Hunter, Dio, the Commander, Natsume and the Necromancer: "
                            + ids(roundStart));
            check(!roundStart.contains(kidnapper) && !roundStart.contains(swapper)
                            && !roundStart.contains(SparkDlcRoles.catKiller())
                            && !roundStart.contains(SparkDlcRoles.saboteur()),
                    "but no switched-off, held or never-dealt role: " + ids(roundStart));
            Set<Role> expected = new LinkedHashSet<>(roundStart);
            expected.removeAll(List.of(hunter, dio, commander(), natsume()));

            Set<Role> drawn = new LinkedHashSet<>();
            for (int draw = 0; draw < 200 * expected.size(); draw++) {
                Role role = SchrodingersCatKillerPool.choose(round);
                check(SchrodingersCatKillerPool.isSpecialKiller(role) && SchrodingersCatKillerPool.completesMidRound(role),
                        role.identifier() + " is a special killer that is whole mid-round");
                check(game.isRoleEnabled(role) && game.getAllWithRole(role).isEmpty(),
                        role.identifier() + " is enabled and held by nobody");
                drawn.add(role);
            }
            for (Role never : List.of(WatheRoles.KILLER, SparkDlcRoles.catKiller(), SparkDlcRoles.saboteur(), hunter,
                    dio, commander(), natsume(), kidnapper, swapper)) {
                check(!drawn.contains(never), never.identifier() + " is never drawn");
            }
            check(drawn.equals(expected), "every other role of the round start's pool is drawn and nothing else: drawn "
                    + ids(drawn) + ", expected " + ids(expected));
        } finally {
            switches.restore();
        }
        context.complete();
    }

    /**
     * With every special killer switched off the cat gets the plain killer, at any player count and through the
     * selector's own context (the one the service builds).
     * 所有特殊杀手都关闭时，无论人数多少、也无论是否使用选择器自身的上下文（服务端构建的那一种），猫都得到普通杀手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withEverySpecialSwitchedOffTheCatGetsThePlainKiller(TestContext context) {
        Switches switches = new Switches(context);
        try {
            switches.only();
            for (int players : new int[]{0, 3, 12, 64}) {
                for (int draw = 0; draw < 20; draw++) {
                    Role role = SchrodingersCatKillerPool.choose(switches.players(players));
                    check(role == WatheRoles.KILLER, "no special is enabled: " + role.identifier() + " at " + players);
                }
            }
            check(SchrodingersCatKillerPool.choose(switches.selectorContext()) == WatheRoles.KILLER,
                    "the same through the selector's context");
        } finally {
            switches.restore();
        }
        context.complete();
    }

    /**
     * With the Ninja as the one special left the cat gets the Ninja; once somebody holds it the plain killer, and still
     * the plain killer when that holder is dead (a role held this round is never given twice); free again, the Ninja.
     * 只剩忍者这一个特殊杀手时猫得到忍者；一旦有人担任忍者就得到普通杀手，该持有者死亡后仍是普通杀手（本局担任过的职业不会
     * 发放第二次）；无人担任时又是忍者。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aHeldSpecialIsNotGivenAgainEvenOnceItsHolderIsDead(TestContext context) {
        Switches switches = new Switches(context);
        try {
            Role ninja = SparkDlcRoles.ninja();
            switches.only(ninja);
            check(switches.game.isRoleEnabled(ninja) && switches.game.getAllWithRole(ninja).isEmpty(),
                    "the Ninja is enabled and free");
            for (int draw = 0; draw < 20; draw++) {
                check(SchrodingersCatKillerPool.choose(switches.players(6)) == ninja, "the one special left is given");
            }
            check(SchrodingersCatKillerPool.choose(switches.selectorContext()) == ninja,
                    "the same through the selector's context");

            UUID holder = switches.holder(ninja);
            check(SchrodingersCatKillerPool.choose(switches.players(6)) == WatheRoles.KILLER,
                    "a held Ninja leaves the plain killer");
            switches.game.markPlayerDead(holder);
            check(switches.game.isPlayerDead(holder)
                            && SchrodingersCatKillerPool.choose(switches.players(6)) == WatheRoles.KILLER,
                    "a dead holder still holds the role");
            switches.release(holder);
            check(SchrodingersCatKillerPool.choose(switches.players(6)) == ninja, "free again, the Ninja is given");
        } finally {
            switches.restore();
        }
        context.complete();
    }

    /**
     * The Cat Necromancer keeps its player minimum: as the one special left it is given from 12 players, and below that
     * the cat gets the plain killer.
     * 猫娘召唤师保留人数下限：作为唯一剩下的特殊杀手，12 人起才会给出，人数不足时猫得到普通杀手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCatNecromancerIsInThePoolFromTwelvePlayers(TestContext context) {
        Switches switches = new Switches(context);
        try {
            Role necromancer = SparkDlcRoles.catNecromancer();
            switches.only(necromancer);
            check(CatNecromancerRules.MIN_PLAYERS == 12, "the Necromancer's minimum is 12 players");
            for (int players : new int[]{0, 3, 11}) {
                check(SchrodingersCatKillerPool.choose(switches.players(players)) == WatheRoles.KILLER,
                        "below its minimum the Necromancer is not given: " + players);
            }
            for (int players : new int[]{12, 13, 64}) {
                check(SchrodingersCatKillerPool.choose(switches.players(players)) == necromancer,
                        "from its minimum the Necromancer is given: " + players);
            }
        } finally {
            switches.restore();
        }
        context.complete();
    }

    // ---- The real path / 真实路径 ----

    /**
     * A Ninja knifes the cat in an ACTIVE round: the cat is not dead but a spectre, and {@code SPECTRE_TICKS} later it
     * is up as a special killer nobody holds (so never the Ninja's own role), with killer features, alive and visible.
     * 忍者在 ACTIVE 对局中刀杀猫：猫没有死而是成为幽魂，{@code SPECTRE_TICKS} 之后以无人担任的特殊杀手身份起身（因此绝不会是
     * 忍者自己的职业），拥有杀手能力、存活且可见。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "schrodingers_cat_killer_special", tickLimit = 140)
    public void aCatKilledByAKillerGetsUpAsAnUnheldSpecialKiller(TestContext test) {
        Round round = new Round(test);
        Role ninja = SparkDlcRoles.ninja();
        Actor killer = round.add("sc_ninja", ninja, -2.0, 0.0);
        Actor witness = round.add("sc_civilian", WatheRoles.CIVILIAN, 0.0, 2.0);
        Actor cat = round.add("sc_cat", SparkDlcRoles.schrodingersCat(), 2.0, 0.0);
        List<Role> pool = round.guard(() -> {
            // At least one special whatever a reused world saved. / 无论复用的世界保存了什么，至少有一个特殊杀手可用。
            round.game.setRoleEnabled(SparkDlcRoles.kidnapper(), true);
            return round.pool();
        });
        round.kill(cat, killer);
        round.at(VANISHED_AT, () -> round.checkVanished(cat));
        round.finish(RISEN_AFTER, () -> {
            Role role = round.checkRisen(cat);
            check(pool.contains(role) && SchrodingersCatKillerPool.isSpecialKiller(role)
                            && SchrodingersCatKillerPool.completesMidRound(role),
                    "the cat is a special killer of the pool: " + role.identifier() + " of " + ids(pool));
            check(role != ninja && role != WatheRoles.KILLER, "not its killer's role, not the plain killer");
            check(role.canUseKiller() && round.game.canUseKillerFeatures(cat), "with killer features");
            check(round.game.getAllWithRole(role).equals(List.of(cat.getUuid())), "held by the cat alone");
            check(round.game.getRole(killer) == ninja && round.game.getRole(witness) == WatheRoles.CIVILIAN,
                    "nobody else's role changed");
        });
    }

    /**
     * The same kill with every special killer switched off: the cat gets up as the plain {@code wathe:killer}.
     * 所有特殊杀手都关闭时的同一次击杀：猫以普通 {@code wathe:killer} 身份起身。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "schrodingers_cat_killer_plain", tickLimit = 140)
    public void aCatKilledByAKillerGetsUpAsThePlainKillerWhenNoSpecialIsLeft(TestContext test) {
        Round round = new Round(test);
        Actor killer = round.add("sp_ninja", SparkDlcRoles.ninja(), -2.0, 0.0);
        round.add("sp_civilian", WatheRoles.CIVILIAN, 0.0, 2.0);
        Actor cat = round.add("sp_cat", SparkDlcRoles.schrodingersCat(), 2.0, 0.0);
        round.guard(() -> {
            for (Role special : specialKillers()) {
                round.game.setRoleEnabled(special, false);
            }
            check(round.pool().isEmpty(), "no special killer is left: " + ids(round.pool()));
            return null;
        });
        round.kill(cat, killer);
        round.at(VANISHED_AT, () -> round.checkVanished(cat));
        round.finish(RISEN_AFTER, () -> {
            Role role = round.checkRisen(cat);
            check(role == WatheRoles.KILLER, "the cat is the plain killer: " + role.identifier());
            check(round.game.canUseKillerFeatures(cat), "with killer features");
        });
    }

    /**
     * The civilian branch is untouched: a cat knifed by a Civilian still gets up as a police role, never a killer.
     * 乘客一侧未受影响：被平民刀杀的猫仍以警职身份起身，绝不是杀手。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "schrodingers_cat_killer_police", tickLimit = 140)
    public void aCatKilledByACivilianStillGetsUpAsPolice(TestContext test) {
        Round round = new Round(test);
        // A living killer keeps Wathe's murder loop from ending the round. / 存活的杀手使 Wathe 的谋杀循环不会结束对局。
        Actor bystander = round.add("sv_ninja", SparkDlcRoles.ninja(), -2.0, 0.0);
        Actor civilian = round.add("sv_civilian", WatheRoles.CIVILIAN, 0.0, 2.0);
        Actor cat = round.add("sv_cat", SparkDlcRoles.schrodingersCat(), 2.0, 0.0);
        round.kill(cat, civilian);
        round.at(VANISHED_AT, () -> round.checkVanished(cat));
        round.finish(RISEN_AFTER, () -> {
            Role role = round.checkRisen(cat);
            check(PoliceSlotAssignmentService.isVariant(role) || role == WatheRoles.VIGILANTE,
                    "the cat is a police role: " + role.identifier());
            check(!role.canUseKiller() && !SchrodingersCatKillerPool.isSpecialKiller(role)
                    && !round.game.canUseKillerFeatures(cat), "and no killer");
            check(round.game.getRole(bystander) == SparkDlcRoles.ninja()
                    && round.game.getRole(civilian) == WatheRoles.CIVILIAN, "nobody else's role changed");
        });
    }

    /**
     * More cats than there are special killers, all knifed in one tick: every special killer of the pool is taken by
     * exactly one cat (each transformation sees the roles the earlier ones took), the cats left over are plain killers,
     * and every one of them went through {@code RoleAssigned} without a listener failing. This gives each special killer
     * mid-round once, through the real path.
     * 猫比特殊杀手还多，且在同一刻全部被刀杀：职业池中的每个特殊杀手恰好被一只猫取得（每次转化都能看到之前转化已占用的
     * 职业），多出来的猫成为普通杀手，并且每一只都完整经过 {@code RoleAssigned}，没有监听器出错。这样每个特殊杀手都经由真实
     * 路径在对局中途发放了一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "schrodingers_cat_killer_litter", tickLimit = 140)
    public void aLitterKilledAtOnceTakesEverySpecialKillerOnce(TestContext test) {
        Round round = new Round(test);
        Actor killer = round.add("sl_ninja", SparkDlcRoles.ninja(), -3.0, -3.0);
        round.add("sl_civilian", WatheRoles.CIVILIAN, -3.0, -1.0);
        // Two more cats than any pool can hold; the pool is read once they all count as players.
        // 比任何职业池都多两只猫；待它们都计入人数后再读取职业池。
        int litter = specialKillers().size() + 2;
        List<Actor> cats = new ArrayList<>();
        for (int n = 0; n < litter; n++) {
            cats.add(round.add("sl_cat_" + n, SparkDlcRoles.schrodingersCat(), n % 6 - 2.0, n / 6 - 2.0));
        }
        List<Role> pool = round.guard(() -> {
            round.game.setRoleEnabled(SparkDlcRoles.kidnapper(), true);
            List<Role> live = round.pool();
            check(!live.isEmpty() && live.size() <= litter - 2, "a pool smaller than the litter: " + ids(live));
            return live;
        });
        for (Actor cat : cats) {
            round.kill(cat, killer);
        }
        round.finish(RISEN_AFTER, () -> {
            Map<Role, Integer> taken = new HashMap<>();
            for (Actor cat : cats) {
                Role role = round.checkRisen(cat);
                check(role.canUseKiller() && round.game.canUseKillerFeatures(cat),
                        cat.getGameProfile().getName() + " is a killer: " + role.identifier());
                taken.merge(role, 1, Integer::sum);
            }
            // The Sack Ghost excludes the Specter and the Bell Ringer (owner 2026-12-12): whichever side a cat takes
            // first shuts the other out. Every other special killer is taken exactly once.
            // 布袋鬼与幽魂、敲钟人互斥（所有者 2026-12-12）：哪一方先被猫取得，另一方就被排除。其余每个特殊杀手恰好被取得一次。
            Role sackGhost = SparkDlcRoles.sackGhost();
            List<Role> rivals = List.of(SparkDlcRoles.specter(), SparkDlcRoles.bellRinger());
            boolean sackTaken = taken.containsKey(sackGhost);
            int specials = 0;
            for (Role special : pool) {
                boolean shutOut = sackTaken ? rivals.contains(special) : special == sackGhost;
                int expected = shutOut ? 0 : 1;
                check(taken.getOrDefault(special, 0) == expected,
                        special.identifier() + " is taken by " + expected + " cat(s): " + counts(taken));
                specials += expected;
            }
            check(taken.getOrDefault(WatheRoles.KILLER, 0) == litter - specials,
                    "the cats left over are plain killers: " + counts(taken));
            check(taken.size() == specials + 1, "and nothing else was given: " + counts(taken));
            LOGGER.info("SchrodingersCatKillerPoolGameTest: {} cats took {} special killers mid-round: {}", litter,
                    specials, ids(pool));
        });
    }

    /**
     * A cat that loses a civilian trait on becoming a killer draws neither Last Escape nor Conscience, even when
     * those are the only two candidates.
     * 猫变为杀手而失去乘客词条时，即使只剩绝处逢生和善良，补抽也不会给出这两个词条。
     */
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "schrodingers_cat_killer_traits", tickLimit = 140)
    public void aRisenCatNeverDrawsLastEscapeOrConscience(TestContext test) {
        Round round = new Round(test);
        Actor killer = round.add("st_ninja", SparkDlcRoles.ninja(), -2.0, 0.0);
        round.add("st_civilian", WatheRoles.CIVILIAN, 0.0, 2.0);
        Actor cat = round.add("st_cat", SparkDlcRoles.schrodingersCat(), 2.0, 0.0);
        round.guard(() -> {
            // Some killers exclude Conscience themselves. / 部分杀手职业本身就排斥善良。
            for (Role special : specialKillers()) {
                round.game.setRoleEnabled(special, special == SparkDlcRoles.kidnapper());
            }
            TraitWorldComponent switches = TraitWorldComponent.KEY.get(round.world);
            switches.clearRoundState();
            for (Trait trait : TraitRegistry.values()) {
                switches.setTraitEnabled(trait.id(), trait.id().equals(TraitIds.LAST_ESCAPE)
                        || trait.id().equals(TraitIds.CONSCIENCE));
            }
            TraitPlayerComponent.KEY.get(cat).setActiveTraits(List.of(DopamineTrait.ID), TraitAssignmentReason.RANDOM);
            return null;
        });
        round.kill(cat, killer);
        round.finish(RISEN_AFTER, () -> {
            check(round.checkRisen(cat) == SparkDlcRoles.kidnapper(), "the cat took the only free special killer");
            check(!SparkTraitsApi.hasActiveTrait(cat, DopamineTrait.ID), "the killer lost the civilian trait");
            check(!SparkTraitsApi.hasActiveTrait(cat, TraitIds.LAST_ESCAPE), "and did not draw Last Escape for it");
            check(!SparkTraitsApi.hasActiveTrait(cat, TraitIds.CONSCIENCE), "the replacement cannot change the cat's side");
        });
    }

    // ---- Helpers / 辅助 ----

    private static Role commander() {
        return WatheRoles.getRole(CommanderRole.ID);
    }

    private static Role natsume() {
        return WatheRoles.getRole(NatsumeRules.ROLE_ID);
    }

    private static List<Role> specialKillers() {
        List<Role> specials = new ArrayList<>();
        for (Role role : WatheRoles.ROLES) {
            if (SchrodingersCatKillerPool.isSpecialKiller(role)) {
                specials.add(role);
            }
        }
        return specials;
    }

    private static List<Identifier> ids(Iterable<Role> roles) {
        List<Identifier> ids = new ArrayList<>();
        for (Role role : roles) {
            ids.add(role.identifier());
        }
        return ids;
    }

    private static Map<Identifier, Integer> counts(Map<Role, Integer> taken) {
        Map<Identifier, Integer> counts = new HashMap<>();
        taken.forEach((role, count) -> counts.put(role.identifier(), count));
        return counts;
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }

    /**
     * The role switches of the test world and the holders a pool test adds, put back by {@link #restore}. No round is
     * started and no player exists: the pool reads only the switches, the appearance conditions and the role map.
     * 测试世界的职业开关与职业池测试添加的持有者，由 {@link #restore} 恢复。不开始对局、也不存在玩家：职业池只读取开关、出现
     * 条件与身份表。
     */
    private static final class Switches {
        final ServerWorld world;
        final GameWorldComponent game;
        private final Set<Identifier> disabledBefore;
        private final List<UUID> holders = new ArrayList<>();

        Switches(TestContext context) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            disabledBefore = new HashSet<>(game.getDisabledRoles());
        }

        /** Switches every special killer off except these. / 关闭除这些以外的所有特殊杀手。 */
        void only(Role... enabled) {
            Set<Role> keep = Set.of(enabled);
            for (Role role : specialKillers()) {
                game.setRoleEnabled(role, keep.contains(role));
            }
        }

        /** Somebody who holds the role this round, by UUID alone. / 本局担任该职业的某人，仅以 UUID 表示。 */
        UUID holder(Role role) {
            UUID holder = UUID.randomUUID();
            holders.add(holder);
            game.addRole(holder, role);
            check(game.getAllWithRole(role).contains(holder), role.identifier() + " has a holder");
            return holder;
        }

        void release(UUID holder) {
            game.getRoles().remove(holder);
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(holder);
        }

        /** A round of that many players, as {@code CatNecromancerGameTest} builds it. / 指定人数的对局上下文。 */
        RoleSelectionContext players(int total) {
            return new RoleSelectionContext(world, game, List.of(), total, 2, 1, 1);
        }

        /** The selector's own context, built the way the service builds it. / 选择器自身的上下文，与服务端的构建方式相同。 */
        RoleSelectionContext selectorContext() {
            return ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard())
                    .createSelectionContext(world, game, List.of());
        }

        void restore() {
            holders.forEach(this::release);
            game.getDisabledRoles().clear();
            game.getDisabledRoles().addAll(disabledBefore);
            game.sync();
        }
    }

    /**
     * A real server player that never joins: no client behind its connection, and no tick of its own (the world would
     * otherwise tick it as an entity). It keeps the translation key of every chat or action-bar line sent to it.
     * 从不加入的真实服务端玩家：其连接背后没有客户端，自身也不执行 tick（否则世界会把它当作实体执行 tick）。它记下发给自己的
     * 每条聊天或动作栏文本的翻译键。
     */
    private static final class Actor extends ServerPlayerEntity {
        final List<String> heard = new ArrayList<>();

        Actor(ServerWorld world, String name) {
            super(world.getServer(), world, new GameProfile(UUID.randomUUID(), name), SyncedClientOptions.createDefault());
            new ListeningNetworkHandler(this, heard);
        }

        @Override
        public void tick() {
        }
    }

    /** Sends nothing; keeps the translation key of every chat or action-bar line. / 不发送；记下每条文本的翻译键。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final List<String> heard;

        ListeningNetworkHandler(ServerPlayerEntity player, List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (packet instanceof GameMessageS2CPacket message
                    && message.content().getContent() instanceof TranslatableTextContent text) {
                heard.add(text.getKey());
            }
        }
    }

    /**
     * One faked ACTIVE round in classic mode that lasts across real ticks, and its cast. Everything it changes is saved
     * first and put back by {@link #close}, which every failing step runs before rethrowing.
     * 一场跨越真实刻的、原模式下伪造的 ACTIVE 对局及其参与者。它改动的一切都先行保存，并由 {@link #close} 恢复；任一步骤失败时
     * 都会先执行它再重新抛出。
     */
    private static final class Round {
        final TestContext test;
        final ServerWorld world;
        final GameWorldComponent game;
        private final Vec3d centre;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final NbtCompound gameBefore = new NbtCompound();
        private final NbtCompound resultsBefore = new NbtCompound();
        private final NbtCompound mapBefore = new NbtCompound();
        private final NbtCompound timeBefore = new NbtCompound();
        private final NbtCompound traitsBefore = new NbtCompound();
        private final boolean healthModeBefore;
        private final List<Actor> cast = new ArrayList<>();
        private boolean closed;

        Round(TestContext test) {
            this.test = test;
            world = test.getWorld();
            game = GameWorldComponent.KEY.get(world);
            centre = Vec3d.ofBottomCenter(test.getAbsolutePos(new BlockPos(4, 2, 4)));
            online = onlinePlayers(world);
            playerList = world.getServer().getPlayerManager().getPlayerList();
            HealthModeComponent mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            game.writeToNbt(gameBefore, world.getRegistryManager());
            GameRoundEndComponent.KEY.get(world.getScoreboard()).writeToNbt(resultsBefore, world.getRegistryManager());
            MapVariablesWorldComponent.KEY.get(world).writeToNbt(mapBefore, world.getRegistryManager());
            GameTimeComponent.KEY.get(world).writeToNbt(timeBefore, world.getRegistryManager());
            TraitWorldComponent.KEY.get(world).writeToNbt(traitsBefore, world.getRegistryManager());
            healthModeBefore = mode.isEnabled();
            guard(() -> {
                game.clearRoleMap();
                // Wathe kills living players under the play area's floor, and its murder loop ends a round without
                // time (NooseGameTest.Round). / Wathe 会杀死低于游戏区域底部的存活玩家，谋杀循环在回合时间耗尽时结束对局。
                MapVariablesWorldComponent.KEY.get(world).setPlayArea(new Box(centre, centre).expand(32.0));
                GameTimeComponent.KEY.get(world).setTime(GameConstants.getInTicks(10, 0));
                mode.setEnabled(false);
                game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
                startRecording();
                return null;
            });
        }

        Actor add(String name, Role role, double east, double south) {
            return guard(() -> {
                Actor player = new Actor(world, name);
                cast.add(player);
                online.put(player.getUuid(), player);
                playerList.add(player);
                Vec3d at = centre.add(east, 0.0, south);
                player.refreshPositionAndAngles(at.x, at.y, at.z, 0.0F, 0.0F);
                world.onPlayerConnected(player);
                player.changeGameMode(GameMode.ADVENTURE);
                game.addRole(player, role);
                check(world.getPlayers().contains(player) && GameFunctions.isPlayerPlayingAndAlive(player)
                        && game.getRole(player) == role, name + " plays the faked round as " + role.identifier());
                return player;
            });
        }

        /**
         * The live pool as the service will read it: the selector's context over everyone with a role.
         * 服务端将要读取的实时职业池：以所有有身份者构建的选择器上下文。
         */
        List<Role> pool() {
            List<ServerPlayerEntity> participants = new ArrayList<>();
            for (ServerPlayerEntity player : world.getPlayers()) {
                if (game.hasAnyRole(player.getUuid())) {
                    participants.add(player);
                }
            }
            RoleSelectionContext context = ScoreboardRoleSelectorComponent.KEY.get(world.getScoreboard())
                    .createSelectionContext(world, game, participants);
            List<Role> pool = new ArrayList<>();
            for (Role role : specialKillers()) {
                if (SchrodingersCatKillerPool.completesMidRound(role) && SchrodingersCatKillerPool.available(
                        game.isRoleEnabled(role), role.shouldAppear(context), !game.getAllWithRole(role).isEmpty())) {
                    pool.add(role);
                }
            }
            return pool;
        }

        /** A knife kill through Wathe: the cat vanishes instead of dying. / 经 Wathe 的刀杀：猫消失而不是死亡。 */
        void kill(Actor cat, Actor killer) {
            guard(() -> {
                GameFunctions.killPlayer(cat, true, killer, GameConstants.DeathReasons.KNIFE);
                check(cat.heard.contains(SchrodingersCatService.COLLAPSING_KEY), "the cat is told it is collapsing");
                check(bodiesOf(cat).isEmpty(), "the cat leaves no corpse");
                checkVanished(cat);
                return null;
            });
        }

        void checkVanished(Actor cat) {
            String name = cat.getGameProfile().getName();
            check(game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE, "the round still runs");
            check(!game.isPlayerDead(cat.getUuid()) && GameFunctions.isPlayerPlayingAndAlive(cat), name + " is not dead");
            check(SchrodingersCatService.isSpectre(cat) && SchrodingersCatService.isSpectre(cat.getUuid())
                    && cat.isSpectator(), name + " is a spectre");
            check(SchrodingersCatService.isCatRole(game.getRole(cat)), name + " is still a cat");
        }

        /** The cat is up again with a new role, which is returned. / 猫已以新身份起身；返回该身份。 */
        Role checkRisen(Actor cat) {
            String name = cat.getGameProfile().getName();
            Role role = game.getRole(cat);
            check(game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE, "the round still runs");
            check(role != null && !SchrodingersCatService.isCatRole(role), name + " is no cat any more: " + role);
            check(!SchrodingersCatService.isSpectre(cat) && !cat.isSpectator(), name + " is no spectre any more");
            check(!game.isPlayerDead(cat.getUuid()) && GameFunctions.isPlayerPlayingAndAlive(cat),
                    name + " is playing and alive");
            check(ASSIGNED.get(cat.getUuid()) == role,
                    "every RoleAssigned listener ran for " + name + " as " + role.identifier());
            check(cat.heard.contains(SchrodingersCatService.TRANSFORMED_KEY),
                    name + " is told its new role, the transformation's last step: " + cat.heard);
            check(bodiesOf(cat).isEmpty(), name + " left no corpse");
            return role;
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(centre, centre).expand(24.0),
                    corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid()));
        }

        <T> T guard(Supplier<T> body) {
            try {
                return body.get();
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        /** A step that many ticks after now. / 从现在起若干刻之后的一步。 */
        void at(int delay, Runnable body) {
            test.waitAndRun(delay, () -> guard(() -> {
                body.run();
                return null;
            }));
        }

        /** The last step: the round is closed whatever it finds. / 最后一步：无论结果如何都关闭对局。 */
        void finish(int delay, Runnable body) {
            test.waitAndRun(delay, () -> {
                try {
                    body.run();
                } finally {
                    close();
                }
                test.complete();
            });
        }

        void close() {
            if (closed) {
                return;
            }
            closed = true;
            stopRecording();
            for (Actor actor : cast) {
                // A spectre left by a failed step is dropped as the round-boundary reset drops it.
                // 失败步骤留下的幽魂按回合边界重置的方式清除。
                if (SchrodingersCatService.isSpectre(actor)) {
                    dropSpectre(actor);
                }
                bodiesOf(actor).forEach(Entity::discard);
                online.remove(actor.getUuid(), actor);
                playerList.remove(actor);
                world.removePlayer(actor, Entity.RemovalReason.DISCARDED);
            }
            game.clearRoleMap();
            game.readFromNbt(gameBefore, world.getRegistryManager());
            GameRoundEndComponent.KEY.get(world.getScoreboard()).readFromNbt(resultsBefore, world.getRegistryManager());
            MapVariablesWorldComponent.KEY.get(world).readFromNbt(mapBefore, world.getRegistryManager());
            GameTimeComponent.KEY.get(world).readFromNbt(timeBefore, world.getRegistryManager());
            TraitWorldComponent.KEY.get(world).readFromNbt(traitsBefore, world.getRegistryManager());
            HealthModeComponent.KEY.get(world.getServer().getScoreboard()).setEnabled(healthModeBefore);
            game.sync();
        }
    }

    private static synchronized void startRecording() {
        if (!listening) {
            listening = true;
            RoleAssigned.EVENT.register((player, role) -> {
                if (recording) {
                    ASSIGNED.put(player.getUuid(), role);
                }
            });
        }
        recording = true;
        ASSIGNED.clear();
    }

    private static synchronized void stopRecording() {
        recording = false;
        ASSIGNED.clear();
    }

    /**
     * The service's private round-boundary reset of one player; reflection, since production keeps it private and the
     * rules forbid a test-only accessor.
     * 服务端私有的单个玩家回合边界重置；生产代码保持其私有，规则又禁止只为测试添加访问器，因此通过反射调用。
     */
    private static void dropSpectre(ServerPlayerEntity player) {
        try {
            Method reset = SchrodingersCatService.class.getDeclaredMethod("onReset", ServerPlayerEntity.class);
            reset.setAccessible(true);
            reset.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("SchrodingersCatService.onReset is gone; update this test", e);
        }
    }

    /** Vanilla's index of online players by UUID ({@code PlayerManager#getPlayer}). / 原版按 UUID 索引的在线玩家表。 */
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
}
