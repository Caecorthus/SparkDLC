package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcEntities;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.entity.NinjaShurikenEntity;
import dev.caecorthus.sparkdlc.health.BodyDamageRules;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHealthRules;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxRules;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.BodyPose;
import dev.caecorthus.sparkdlc.item.bat.WatheBat;
import dev.caecorthus.sparkdlc.item.throwingaxe.ThrowingAxeRules;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.net.FireDeathRayC2SPacket;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianBerserkService;
import dev.caecorthus.sparkdlc.role.civilian.barbarian.BarbarianRules;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeWorldComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEndReason;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowEntity;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowRules;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowSessions;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.BlackRavenCrowSkillService;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianConstants;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackActionExecutor;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackFakePlayer;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianRecordedAction;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaRules;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyAnimalRules;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerBite;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.MiniWitherSkullEntity;
import dev.caecorthus.sparkdlc.role.neutral.murderouswitch.deathray.MurderousWitchDeathRayRules;
import dev.caecorthus.sparkdlc.role.neutral.murderouswitch.deathray.MurderousWitchDeathRayService;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.PotionGunnerRules;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.launcher.PotionBackblastService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.agmas.noellesroles.NoellesRolesEntities;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.entity.ThrowingAxeEntity;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Projectiles, rays and entity damage on the body-health pool (health mode): the ninja shuriken, the crimson wither
 * skull, NoellesRoles' throwing axe, the Murder Witch's death ray, the anti-tank launcher's backblast, the Partygoer's
 * bite and the Magician's replays of the revolver, the bat and the plain attack. Each weapon is driven through its
 * own code (a projectile's tick, the skill's fire, the replay's executor; for the bite, the one bite the meal's tick
 * hands its prey to, {@code PartygoerBite}, with the credit given as the meal would give it) in a faked running round,
 * and checked for: the part it strikes and what that part takes through the armour over it (the expected pool is
 * what the pure rule gives for the same ray, pose and armour, so the test proves the wiring and the hitbox and damage
 * tests prove the rules), that a wound kills nobody, that a lethal hit kills by the weapon's own kill with the same
 * killer and death-reason object, that a shield takes a whole hit, and that with health mode off the weapon kills
 * outright as before without touching the pool first (the pool is read when Wathe is asked to kill, before the death
 * restores it). Of the stand-in paths only the axe's Raven Form crow is driven, through the axe's real tick.
 *
 * 部位血量池上的投射物、射线与实体伤害（血量模式）：忍者手里剑、赤首凋灵头颅、NoellesRoles 飞斧、杀意魔女的死亡射线、反坦克
 * 炮筒的尾焰、派对客的啃咬，以及魔术师回放的左轮、球棒与普通攻击。每件武器都在伪造的进行中对局里经由其自身代码驱动（投射物的
 * tick、技能的发射、回放的执行器；啃咬则是进食 tick 把猎物交给的那一口 {@code PartygoerBite}，归属按进食时的给法给出），
 * 并检查：它击中的部位以及该部位经其上护甲承受的伤害（期望的血量池是纯规则对
 * 同一射线、姿态与护甲给出的结果，因此本测试证明接线，命中箱与伤害测试证明规则）；伤势不会击杀任何人；致死的一击经由武器自身的
 * 击杀致死，凶手与死因对象不变；护盾接下整次受击；血量模式关闭时武器照旧直接击杀，且此前未触及血量池（血量池在请求 Wathe
 * 击杀时读取，早于死亡将其恢复）。替身路径中只驱动了飞斧的化鸦乌鸦，经由飞斧真实的 tick。
 */
public final class ProjectileBodyHitGameTest implements FabricGameTest {
    private static final BodyPart[] PARTS = BodyPart.values();
    private static final float SOUTH = 0.0F;
    private static final Set<BodyPart> LEGS = EnumSet.of(BodyPart.LEFT_LEG, BodyPart.RIGHT_LEG);
    /** Where a thrower waits: far above the test, out of every flight. / 投掷者等待的位置：远在测试上方，不在任何飞行轨迹上。 */
    private static final BlockPos ALOFT = new BlockPos(1, 40, 1);
    /** Heights above the feet of a standing player. / 站立玩家脚底以上的高度。 */
    private static final double LEG_HEIGHT = 0.35;
    private static final double ABDOMEN_HEIGHT = 0.85;
    private static final double HEAD_HEIGHT = 1.62;
    private static final int FULL_POOL = BodyHealthRules.TOTAL_MAX;
    private static final List<Kill> KILLS = new ArrayList<>();
    /**
     * Each victim's pool total when Wathe was last asked to kill it in a round; a committed death restores the pool
     * (BodyHealthService), so a check after the death must read it here. / 对局中最近一次请求 Wathe 击杀时各受害者的血量池总和；
     * 落定的死亡会恢复血量池（BodyHealthService），因此死亡之后的检查必须从这里读取。
     */
    private static final Map<UUID, Integer> POOL_AT_KILL = new HashMap<>();
    private static boolean listening;
    private static boolean recording;

    /**
     * One committed death, as Wathe reported it, with the victim's pool total when the kill was asked for (-1: not
     * seen). / Wathe 报告的一次已落定的死亡，以及请求击杀时受害者的血量池总和（-1：未观察到）。
     */
    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason, int pool) {
    }

    // ---- The ninja shuriken / 忍者手里剑 ----

    /**
     * A shuriken lands 8.5 on the part its flight enters, through the armour over it: a leg is wounded and nobody
     * dies, the abdomen behind a vest takes less and wears the vest, the head dies by the shuriken's own kill with the
     * thrower and its reason, and psycho armour takes a whole shuriken. With health mode off it kills outright.
     * 手里剑对其飞行轨迹进入的部位经其上护甲造成 8.5：腿部受伤且无人死亡；隔着防弹衣的腹部承受得更少并损耗防弹衣；头部经由手里剑
     * 自身的击杀致死，凶手为投掷者，死因为其死因；疯魔护甲整枚接下手里剑。血量模式关闭时直接击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aShurikenLandsOnThePartItsFlightEnters(TestContext context) {
        Round round = new Round(context, "shuriken");
        try {
            ServerPlayerEntity thrower = round.enlist("thrower", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            check(NinjaRules.NINJA_SHURIKEN_DAMAGE == 8.5F, "the owner's shuriken damage");

            // A leg: 85 points on 65, the rest overflows; a wound. / 腿部：65 点承受 85 点，其余溢出；只是伤势。
            Vec3d motion = new Vec3d(0.0, 0.0, -2.5);
            Vec3d at = victim.getPos().add(0.1, LEG_HEIGHT, 2.0);
            BodyPart leg = partOnProjectile(victim, at, motion);
            check(LEGS.contains(leg), "a shuriken at knee height strikes " + leg);
            int[] expected = expected(victim, leg, NinjaRules.NINJA_SHURIKEN_DAMAGE);
            fly(shuriken(round.world, thrower, at, motion));
            checkPool(body, "a shuriken in the leg", expected);
            check(round.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim), "a wounded victim died");

            // The abdomen behind a vest: less, and the vest wears. / 隔着防弹衣的腹部：伤害更少，防弹衣损耗。
            body.restoreAll();
            ItemStack vest = new ItemStack(SparkDlcItems.bodyguardVest());
            victim.equipStack(EquipmentSlot.CHEST, vest);
            at = victim.getPos().add(0.0, ABDOMEN_HEIGHT, 2.0);
            check(partOnProjectile(victim, at, motion) == BodyPart.ABDOMEN, "a shuriken at the waist misses the abdomen");
            expected = expected(victim, BodyPart.ABDOMEN, NinjaRules.NINJA_SHURIKEN_DAMAGE);
            check(expected[BodyPart.ABDOMEN.ordinal()] > 0, "the vest stopped the whole shuriken: "
                    + Arrays.toString(expected));
            fly(shuriken(round.world, thrower, at, motion));
            checkPool(body, "a shuriken in the abdomen behind a vest", expected);
            check(victim.getEquippedStack(EquipmentSlot.CHEST).getDamage() > 0, "the vest did not wear");
            victim.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);

            // Psycho armour takes the whole shuriken. / 疯魔护甲整枚接下手里剑。
            body.restoreAll();
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            fly(shuriken(round.world, thrower, victim.getPos().add(0.0, HEAD_HEIGHT, 2.0), motion));
            check(body.totalHealth() == FULL_POOL && psycho.getArmour() == 0 && round.kills().isEmpty(),
                    "psycho armour did not take the shuriken: " + body.totalHealth() + ", armour " + psycho.getArmour());
            psycho.psychoTicks = 0;

            // The head: lethal, the shuriken's own kill. / 头部：致死，手里剑自身的击杀。
            fly(shuriken(round.world, thrower, victim.getPos().add(0.0, HEAD_HEIGHT, 2.0), motion));
            round.checkKilled(victim, thrower, SparkDlcDeathReasons.NINJA_SHURIKEN_KILL);

            // Health mode off: a leg kills outright. / 血量模式关闭：打中腿部直接击杀。
            round.revive(victim);
            round.mode.setEnabled(false);
            fly(shuriken(round.world, thrower, victim.getPos().add(0.1, LEG_HEIGHT, 2.0), motion));
            round.checkKilledOutright(victim, thrower, SparkDlcDeathReasons.NINJA_SHURIKEN_KILL);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * Mode parity (2026-12-03): a projectile's blow is ONE attack through {@code Attacks.strike} in both modes. A layer
     * that answers in both modes as a converted shield does ({@link ScriptedLayers}) takes a shuriken at the head
     * whole in classic mode and on the pool alike, and the attack it saw is the shuriken's declared one in both modes
     * (coming from one step back along the flight, the thrower's, the shuriken's own reason); without the layer the
     * same shuriken kills by its own kill.
     * 模式互通（2026-12-03）：投射物的一击在两种模式下都是经 {@code Attacks.strike} 的<b>一次</b>攻击。在两种模式下都像已转换护盾那样
     * 作答的一层（{@link ScriptedLayers}）在原模式与血量池上同样把打向头部的手里剑整个接下，且它看到的攻击在两种模式下都是手里剑声明的
     * 那次（来自沿飞行方向回退一步处、属于投掷者、带着手里剑自己的死因）；没有这一层时，同一枚手里剑以其自身的击杀致死。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aShurikenIsOneAttackInBothModes(TestContext context) {
        Round round = new Round(context, "shuriken_parity");
        ServerPlayerEntity victim = null;
        try {
            ServerPlayerEntity thrower = round.enlist("thrower", WatheRoles.KILLER, ALOFT);
            victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(false);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            Vec3d motion = new Vec3d(0.0, 0.0, -2.5);
            for (boolean healthMode : new boolean[] {false, true}) {
                round.mode.setEnabled(healthMode);
                String where = healthMode ? " on the pool" : " in classic mode";
                Vec3d at = victim.getPos().add(0.0, HEAD_HEIGHT, 2.0);
                ScriptedLayers.give(victim, 1);
                fly(shuriken(round.world, thrower, at, motion));
                check(ScriptedLayers.left(victim) == 0 && GameFunctions.isPlayerPlayingAndAlive(victim)
                        && round.kills().isEmpty() && body.totalHealth() == FULL_POOL,
                        "the layer took the shuriken whole" + where);
                List<ScriptedLayers.Seen> seen = ScriptedLayers.seen(victim);
                check(seen.size() == 1 && seen.get(0).classic() == !healthMode && seen.get(0).origin() != null
                                && seen.get(0).reason() == SparkDlcDeathReasons.NINJA_SHURIKEN_KILL
                                && seen.get(0).killer() == thrower,
                        "the layer saw the shuriken's declared attack" + where + ": " + seen);

                fly(shuriken(round.world, thrower, at, motion));
                if (healthMode) {
                    round.checkKilled(victim, thrower, SparkDlcDeathReasons.NINJA_SHURIKEN_KILL);
                } else {
                    round.checkKilledOutright(victim, thrower, SparkDlcDeathReasons.NINJA_SHURIKEN_KILL);
                }
                round.revive(victim);
            }
        } finally {
            if (victim != null) {
                ScriptedLayers.clear(victim);
            }
            round.restore();
        }
        context.complete();
    }

    // ---- The crimson wither skull / 赤首凋灵头颅 ----

    /**
     * A crimson skull lands 15 on the part its flight enters: a leg is wounded, the head dies with the owner as killer;
     * a skull whose owner is gone kills with no killer, as it did. With health mode off it kills outright.
     * 赤首对其飞行轨迹进入的部位造成 15：腿部受伤，头部致死，凶手为主人；主人已不在的头颅照旧以无凶手的方式击杀。血量模式关闭时
     * 直接击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCrimsonSkullLandsFifteenOnThePartItStrikes(TestContext context) {
        Round round = new Round(context, "skull");
        try {
            ServerPlayerEntity owner = round.enlist("owner", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            check(MiniWitherRules.CRIMSON_SKULL_DAMAGE == 15.0F, "the owner's crimson skull damage");

            Vec3d from = victim.getPos().add(0.1, LEG_HEIGHT, 2.0);
            Vec3d to = from.add(0.0, 0.0, -MiniWitherRules.CRIMSON_SPEED);
            BodyPart leg = BodyHitboxes.resolve(null, victim, from, to).part();
            check(LEGS.contains(leg), "a skull at knee height strikes " + leg);
            int[] expected = expected(victim, leg, MiniWitherRules.CRIMSON_SKULL_DAMAGE);
            fly(skull(round.world, owner, from));
            checkPool(body, "a crimson skull in the leg", expected);
            check(round.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim), "a wounded victim died");

            fly(skull(round.world, owner, victim.getPos().add(0.0, HEAD_HEIGHT, 2.0)));
            round.checkKilled(victim, owner, SparkDlcDeathReasons.CRIMSON_WITHER_SKULL);

            // The owner leaves while the skull flies: no killer. / 头颅飞行期间主人离开：没有凶手。
            round.revive(victim);
            MiniWitherSkullEntity orphan = skull(round.world, owner, victim.getPos().add(0.0, HEAD_HEIGHT, 2.0));
            owner.remove(Entity.RemovalReason.DISCARDED);
            check(orphan.getOwner() == null, "the skull still finds its owner");
            fly(orphan);
            round.checkKilled(victim, null, SparkDlcDeathReasons.CRIMSON_WITHER_SKULL);
        } finally {
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWitchMaidenSkullTriggersTheBarbarianGuard(TestContext context) {
        for (boolean health : new boolean[]{false, true}) {
            Round round = new Round(context, "skull_guard_" + health);
            try {
                var owner = round.enlist("owner", SparkDlcRoles.witchMaiden(), ALOFT);
                var victim = round.enlist("victim", SparkDlcRoles.barbarian(), new BlockPos(1, 2, 1));
                round.begin(health);
                PlayerShopComponent.KEY.get(victim).setBalance(BarbarianRules.BERSERK_COINS);
                try {
                    var shot = skull(round.world, owner, victim.getPos().add(0.0, HEAD_HEIGHT, 2.0));
                    owner.remove(Entity.RemovalReason.DISCARDED);
                    fly(shot);
                    check(GameFunctions.isPlayerPlayingAndAlive(victim) && BarbarianBerserkService.inForm(victim),
                            "losing the shooter in flight must not bypass the guard, health=" + health);
                } finally {
                    BarbarianBerserkService.clear(victim);
                }
            } finally {
                round.restore();
            }
        }
        context.complete();
    }

    /** With health mode off a crimson skull in the leg kills outright. / 血量模式关闭时，打中腿部的赤首直接击杀。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void withHealthModeOffACrimsonSkullKillsAsBefore(TestContext context) {
        Round round = new Round(context, "skull_off");
        try {
            ServerPlayerEntity owner = round.enlist("owner", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(false);
            fly(skull(round.world, owner, victim.getPos().add(0.1, LEG_HEIGHT, 2.0)));
            round.checkKilledOutright(victim, owner, SparkDlcDeathReasons.CRIMSON_WITHER_SKULL);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A skull whose owner has gone, and whose owner the Judge has sentenced, wounds on the pool as its kill with
     * health mode off is never refused: the kill names nobody, and the hit does not show the skull to the Judge.
     * 主人已离开、且主人已被法官判决的头颅，在血量池上照样造成伤势，与血量模式关闭时其击杀从不被拒绝一致：击杀不指明任何人，
     * 受击也不向法官暴露头颅。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anOrphanSkullOfASentencedOwnerStillLands(TestContext context) {
        Round round = new Round(context, "skull_judge");
        JudgeWorldComponent judge = JudgeWorldComponent.KEY.get(round.world);
        NbtCompound before = new NbtCompound();
        judge.writeToNbt(before, round.world.getRegistryManager());
        try {
            ServerPlayerEntity owner = round.enlist("owner", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            sentence(judge, round.world, owner, victim);
            check(judge.isSentenced(owner.getUuid()), "the owner is sentenced");

            Vec3d from = victim.getPos().add(0.1, LEG_HEIGHT, 2.0);
            BodyPart leg = BodyHitboxes.resolve(null, victim, from, from.add(0.0, 0.0, -MiniWitherRules.CRIMSON_SPEED))
                    .part();
            int[] expected = expected(victim, leg, MiniWitherRules.CRIMSON_SKULL_DAMAGE);
            MiniWitherSkullEntity orphan = skull(round.world, owner, from);
            owner.remove(Entity.RemovalReason.DISCARDED);
            check(orphan.getOwner() == null, "the skull still finds its owner");
            fly(orphan);
            checkPool(BodyHealthComponent.KEY.get(victim), "an orphan skull of a sentenced owner", expected);
            check(round.kills().isEmpty(), "a wound killed: " + round.kills());
        } finally {
            judge.readFromNbt(before, round.world.getRegistryManager());
            judge.sync();
            round.restore();
        }
        context.complete();
    }

    // ---- NoellesRoles' throwing axe / NoellesRoles 飞斧 ----

    /**
     * An axe passing through two players lands 10 on each, each on the part its flight enters, and flies on: at knee
     * height both are wounded, at head height both die by the axe's own kill (the thrower, NoellesRoles' very reason
     * object). With health mode off both die outright.
     * 穿过两名玩家的飞斧对每人各造成 10，各落在飞行轨迹进入的部位，并继续飞行：膝盖高度两人都受伤，头部高度两人都经由飞斧自身的
     * 击杀致死（投掷者，NoellesRoles 的死因对象本身）。血量模式关闭时两人都直接死亡。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAxeLandsTenOnEveryPlayerItPassesThrough(TestContext context) {
        Round round = new Round(context, "axe");
        try {
            ServerPlayerEntity thrower = round.enlist("thrower", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity first = round.enlist("first", WatheRoles.CIVILIAN, new BlockPos(1, 2, 3));
            ServerPlayerEntity second = round.enlist("second", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            check(ThrowingAxeRules.DAMAGE == 10.0F, "the owner's axe damage");
            Vec3d motion = new Vec3d(0.0, 0.0, -4.0);

            Vec3d at = first.getPos().add(0.1, LEG_HEIGHT, 1.5);
            int[] firstExpected = expected(first, partOnProjectile(first, at, motion), ThrowingAxeRules.DAMAGE);
            // The second is struck later in the same tick, by the same flight. / 第二人在同一刻稍后被同一段飞行击中。
            int[] secondExpected = expected(second, partOnProjectile(second, at, motion), ThrowingAxeRules.DAMAGE);
            throwAxe(round.world, thrower, at, motion);
            checkPool(BodyHealthComponent.KEY.get(first), "the first player in the axe's way", firstExpected);
            checkPool(BodyHealthComponent.KEY.get(second), "the second player in the axe's way", secondExpected);
            check(round.kills().isEmpty(), "a wound killed: " + round.kills());

            BodyHealthComponent.KEY.get(first).restoreAll();
            BodyHealthComponent.KEY.get(second).restoreAll();
            throwAxe(round.world, thrower, first.getPos().add(0.0, HEAD_HEIGHT, 1.5), motion);
            List<Kill> kills = round.kills();
            check(kills.size() == 2 && kills.stream().allMatch(kill -> kill.killer() == thrower
                    && kill.reason() == Noellesroles.DEATH_REASON_THROWING_AXE), "the axe's kills: " + kills);
            round.clearKills();

            // Health mode off: both die outright. / 血量模式关闭：两人都直接死亡。
            round.revive(first);
            round.revive(second);
            round.mode.setEnabled(false);
            throwAxe(round.world, thrower, first.getPos().add(0.1, LEG_HEIGHT, 1.5), motion);
            kills = round.kills();
            check(kills.size() == 2 && kills.stream().allMatch(kill -> kill.killer() == thrower
                    && kill.reason() == Noellesroles.DEATH_REASON_THROWING_AXE && kill.pool() == FULL_POOL),
                    "the axe's kills, mode off: " + kills);
            round.clearKills();
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * An axe through a Raven Form crow, by its real tick: the crow's owner dies outright by the axe's own kill, its
     * pool never struck, and the player behind is struck on the part the tick's swept flight enters although the
     * owner's hit slowed the axe by 0.9 first. The geometry is chosen so the slowed flight would fall short of the
     * player and pick its head as the nearest part, while the swept one enters the chest, behind a vest a wound.
     * 飞斧经由真实 tick 穿过化鸦乌鸦：乌鸦的主人经由飞斧自身的击杀直接死亡，其血量池从未受击；其后的玩家被击中的部位是本刻扫掠的
     * 飞行进入的部位，尽管主人的那次命中先让飞斧减速为 0.9 倍。几何经过挑选：减速后的飞行会够不到该玩家而取头部为最近部位，
     * 扫掠的飞行则进入胸部，隔着防弹衣只是伤势。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void anAxeThroughACrowKillsItsOwnerAndStrikesOnItsSweptFlight(TestContext context) {
        Round round = new Round(context, "axe_crow");
        ServerPlayerEntity raven = null;
        try {
            ServerPlayerEntity thrower = round.enlist("thrower", WatheRoles.KILLER, ALOFT);
            raven = round.enlist("raven", SparkDlcRoles.blackRaven(), new BlockPos(4, 2, 5));
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            // A crow answers only to an owner the server lists as online. / 乌鸦只认服务器列为在线的主人。
            onlinePlayers(round.world).put(raven.getUuid(), raven);

            // Raven Form, through the skill's own toggle. / 化鸦，经由技能自身的开关。
            BlackRavenCrowPlayerComponent crowState = BlackRavenCrowPlayerComponent.KEY.get(raven);
            crowState.recordCompletedTask(null);
            crowState.recordCompletedTask(null);
            raven.setOnGround(true);
            BlackRavenCrowSkillService.toggle(raven);
            BlackRavenCrowEntity crow = BlackRavenCrowSessions.crowOf(raven);
            check(crow != null, "the raven took Raven Form");

            // The axe flies north 4 a tick at a height just under the victim's neck and stops 0.1 short of its feet'
            // centre: the swept flight enters its box and its chest; slowed by 0.9 it would stop 0.5 in front.
            // 飞斧以每刻 4 格向北飞行，高度略低于受害者的颈部，止于其脚底中心之前 0.1：扫掠的飞行进入其碰撞箱与胸部；减速为 0.9 倍
            // 则会停在前方 0.5 处。
            Vec3d motion = new Vec3d(0.0, 0.0, -4.0);
            double height = 1.30625;
            Vec3d at = victim.getPos().add(0.0, height, 4.1);
            BodyPose pose = BodyHitboxes.currentPose(victim);
            BodyHitboxRules.Hit swept = BodyHitboxRules.resolve(pose, at.subtract(motion), at.add(motion));
            Vec3d slowed = motion.multiply(0.9);
            BodyHitboxRules.Hit slowedHit = BodyHitboxRules.resolve(pose, at.subtract(slowed), at.add(slowed));
            check(swept.direct() && swept.part() == BodyPart.CHEST, "the swept flight strikes " + swept);
            check(!slowedHit.direct() && slowedHit.part() == BodyPart.HEAD, "the slowed flight would strike " + slowedHit);
            // A vest keeps the axe in the chest a wound; in the bare head it would kill.
            // 防弹衣使胸部中斧只是伤势；打中没有防护的头部则会致死。
            victim.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            int[] expected = expected(victim, BodyPart.CHEST, ThrowingAxeRules.DAMAGE);
            check(!BodyDamageRules.isLethal(expected), "the axe in the vested chest kills: " + Arrays.toString(expected));

            // The crow halfway, on the flight. / 乌鸦位于半途，在飞行轨迹上。
            crow.setPosition(victim.getPos().add(0.0, height - BlackRavenCrowRules.CROW_HEIGHT / 2.0, 2.5));
            throwAxe(round.world, thrower, at, motion);

            List<Kill> kills = round.kills();
            check(kills.size() == 1, "only the crow's owner dies: " + kills);
            Kill kill = kills.get(0);
            check(kill.victim() == raven && kill.killer() == thrower
                    && kill.reason() == Noellesroles.DEATH_REASON_THROWING_AXE, "the crow's owner's death: " + kill);
            check(kill.pool() == FULL_POOL, "the crow's owner was struck on the pool: " + kill.pool());
            checkPool(BodyHealthComponent.KEY.get(victim), "the player behind the crow", expected);
            check(GameFunctions.isPlayerPlayingAndAlive(victim), "the wounded player died");
            round.clearKills();
        } finally {
            if (raven != null) {
                BlackRavenCrowSessions.end(raven, BlackRavenCrowEndReason.PLAYER);
                BlackRavenCrowPlayerComponent.KEY.get(raven).clear();
                onlinePlayers(round.world).remove(raven.getUuid(), raven);
            }
            round.restore();
        }
        context.complete();
    }

    // ---- The Murder Witch's death ray / 杀意魔女的死亡射线 ----

    /**
     * The death ray lands 12 on every player on its line, each on the part of that player it strikes: from below,
     * through both players' legs, both are wounded; level with their heads, both die by the ray's own kill with the
     * caster and its reason. With health mode off a shot through the legs kills outright.
     * 死亡射线对其路径上的每名玩家各造成 12，各落在射线击中该玩家的部位：从低处穿过两人的腿，两人都受伤；与头部齐平时两人都经由
     * 射线自身的击杀致死，凶手为施法者，死因为其死因。血量模式关闭时穿过腿部的一击直接击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theDeathRayLandsTwelveOnEveryPlayerOnItsLine(TestContext context) {
        Round round = new Round(context, "death_ray");
        try {
            ServerPlayerEntity caster = round.enlist("caster", SparkDlcRoles.murderousWitch(), new BlockPos(1, 1, 1));
            ServerPlayerEntity near = round.enlist("near", WatheRoles.CIVILIAN, new BlockPos(1, 2, 3));
            ServerPlayerEntity far = round.enlist("far", WatheRoles.CIVILIAN, new BlockPos(1, 2, 5));
            round.begin(true);
            check(MurderousWitchDeathRayRules.DAMAGE == 12.0F, "the owner's death ray damage");

            // The caster's eyes 0.62 above the others' feet: the ray runs through their legs.
            // 施法者的眼睛比其他人的脚高 0.62：射线穿过他们的腿。
            Vec3d start = caster.getEyePos();
            Vec3d end = start.add(0.0, 0.0, MurderousWitchDeathRayRules.RANGE_BLOCKS);
            BodyPart nearPart = BodyHitboxes.resolve(caster, near, start, end).part();
            BodyPart farPart = BodyHitboxes.resolve(caster, far, start, end).part();
            check(LEGS.contains(nearPart) && LEGS.contains(farPart), "the low ray strikes " + nearPart + " and "
                    + farPart);
            int[] nearExpected = expected(near, nearPart, MurderousWitchDeathRayRules.DAMAGE);
            int[] farExpected = expected(far, farPart, MurderousWitchDeathRayRules.DAMAGE);
            fireRay(caster);
            checkPool(BodyHealthComponent.KEY.get(near), "the near player on the ray", nearExpected);
            checkPool(BodyHealthComponent.KEY.get(far), "the far player on the ray", farExpected);
            check(round.kills().isEmpty(), "a wound killed: " + round.kills());

            // Level with their heads: both die. / 与头部齐平：两人都死亡。
            BodyHealthComponent.KEY.get(near).restoreAll();
            BodyHealthComponent.KEY.get(far).restoreAll();
            caster.setPosition(caster.getPos().add(0.0, 1.0, 0.0));
            fireRay(caster);
            List<Kill> kills = round.kills();
            check(kills.size() == 2 && kills.stream().allMatch(kill -> kill.killer() == caster
                    && kill.reason() == SparkDlcDeathReasons.PIERCED_BY_RAY), "the ray's kills: " + kills);
            round.clearKills();

            // Health mode off: through the legs, both die outright. / 血量模式关闭：穿过腿部，两人都直接死亡。
            round.revive(near);
            round.revive(far);
            caster.setPosition(caster.getPos().add(0.0, -1.0, 0.0));
            round.mode.setEnabled(false);
            fireRay(caster);
            kills = round.kills();
            check(kills.size() == 2 && kills.stream().allMatch(kill -> kill.killer() == caster
                    && kill.reason() == SparkDlcDeathReasons.PIERCED_BY_RAY && kill.pool() == FULL_POOL),
                    "the ray's kills, mode off: " + kills);
            round.clearKills();
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- The backblast / 尾焰 ----

    /**
     * The backblast lands 20 on the part its lane's axis strikes of the nearest player behind the gunner: a player
     * standing higher is struck in the leg and wounded, one at the gunner's height in the head and dies by the
     * backblast's own kill with the gunner and its reason; psycho armour takes a whole backblast. With health mode off
     * the leg kills outright.
     * 尾焰对药炮手身后最近一名玩家、其通道轴线击中的部位造成 20：站得更高的玩家被击中腿部而受伤，与药炮手同高的玩家被击中头部，经由
     * 尾焰自身的击杀致死，凶手为药炮手，死因为其死因；疯魔护甲整个接下尾焰。血量模式关闭时打中腿部直接击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBackblastLandsTwentyOnThePartItsLaneStrikes(TestContext context) {
        Round round = new Round(context, "backblast");
        try {
            ServerPlayerEntity gunner = round.enlist("gunner", WatheRoles.KILLER, new BlockPos(1, 2, 4));
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 3, 2));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            check(PotionGunnerRules.BACKBLAST_DAMAGE == 20.0F, "the owner's backblast damage");

            // Facing south, the lane runs north from the eyes, 0.62 above the victim's feet: a leg.
            // 面朝南，通道自眼睛向北延伸，比受害者的脚高 0.62：腿部。
            Vec3d origin = gunner.getEyePos();
            Vec3d end = origin.add(0.0, 0.0, -PotionGunnerRules.BACKBLAST_LENGTH);
            BodyPart leg = BodyHitboxRules.resolve(BodyHitboxes.currentPose(victim), origin, end).part();
            check(LEGS.contains(leg), "the lane strikes " + leg);
            int[] expected = expected(victim, leg, PotionGunnerRules.BACKBLAST_DAMAGE);
            PotionBackblastService.fire(gunner, SOUTH, false);
            checkPool(body, "the backblast in the leg", expected);
            check(round.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim), "a wounded victim died");

            // Psycho armour takes it whole. / 疯魔护甲整个接下。
            body.restoreAll();
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            PotionBackblastService.fire(gunner, SOUTH, false);
            check(body.totalHealth() == FULL_POOL && psycho.getArmour() == 0 && round.kills().isEmpty(),
                    "psycho armour did not take the backblast");
            psycho.psychoTicks = 0;

            // At the gunner's height: the head, lethal. / 与药炮手同高：头部，致死。
            victim.setPosition(victim.getPos().add(0.0, -1.0, 0.0));
            PotionBackblastService.fire(gunner, SOUTH, false);
            round.checkKilled(victim, gunner, SparkDlcDeathReasons.POTION_BACKBLAST);

            // Health mode off: the leg kills outright. / 血量模式关闭：打中腿部直接击杀。
            round.revive(victim);
            round.mode.setEnabled(false);
            PotionBackblastService.fire(gunner, SOUTH, false);
            round.checkKilledOutright(victim, gunner, SparkDlcDeathReasons.POTION_BACKBLAST);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- The Partygoer's bite / 派对客的啃咬 ----

    /**
     * A bite before the last lands 1 on the whole body, shared by each part's maximum, through armour; a shield takes
     * a whole bite as one layer; a bite on a pool that cannot take it kills by the bite's own unforced kill with its
     * killer; the last bite stays a forced kill that no shield stops. With health mode off a bite is the unforced kill.
     * 最后一口之前的每一口对全身造成 1，按各部位上限分担，经过护甲；护盾把整口作为一层接下；血量池承受不住的一口经由这一口自身的
     * 非强制击杀致死，凶手不变；最后一口仍是任何护盾都挡不住的强制击杀。血量模式关闭时，一口就是非强制击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aPartygoerBiteIsOnePointOnTheWholeBody(TestContext context) {
        Round round = new Round(context, "bite");
        try {
            ServerPlayerEntity owner = round.enlist("owner", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity prey = round.enlist("prey", WatheRoles.CIVILIAN, new BlockPos(1, 2, 1));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(prey);
            check(PartyAnimalRules.BITE_DAMAGE == 1.0F, "the owner's bite damage");
            ZombieEntity partygoer = EntityType.ZOMBIE.create(round.world);
            check(partygoer != null, "a stand-in body");
            partygoer.setPosition(prey.getPos());

            // Unarmoured: 10 points shared by the maxima. / 无护甲：10 点按上限分担。
            int[] expected = fullPool();
            BodyDamageRules.apply(expected, EnumSet.allOf(BodyPart.class), 10);
            PartygoerBite.bite(partygoer, prey, null, false);
            checkPool(body, "one bite", expected);
            check(round.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(prey), "a bitten prey died");

            // Behind a vest: the chest, abdomen and arms take less. / 隔着防弹衣：胸、腹与双臂承受得更少。
            body.restoreAll();
            prey.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
            expected = fullPool();
            float[] passThrough = BodyDamageService.armorPassThrough(prey, PartyAnimalRules.BITE_DAMAGE);
            check(passThrough != null, "the vest protects nothing");
            BodyDamageRules.apply(expected, EnumSet.allOf(BodyPart.class), 10, passThrough);
            PartygoerBite.bite(partygoer, prey, null, false);
            checkPool(body, "one bite behind a vest", expected);
            prey.equipStack(EquipmentSlot.CHEST, ItemStack.EMPTY);

            // A shield takes a whole bite. / 护盾接下整口。
            body.restoreAll();
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(prey);
            psycho.psychoTicks = 200;
            psycho.armour = 1;
            PartygoerBite.bite(partygoer, prey, null, false);
            check(body.totalHealth() == FULL_POOL && psycho.getArmour() == 0, "psycho armour did not take the bite");

            // The last bite: forced, through the psycho armour still on. / 最后一口：强制，无视仍在的疯魔护甲。
            psycho.armour = 1;
            PartygoerBite.bite(partygoer, prey, owner, true);
            round.checkKilled(prey, owner, PartyAnimalRules.DEATH_REASON_EATEN);
            psycho.psychoTicks = 0;
            psycho.armour = 0;

            // A pool that cannot take a bite: the bite's own unforced kill. / 承受不住一口的血量池：这一口自身的非强制击杀。
            round.revive(prey);
            for (BodyPart part : PARTS) {
                body.setHealth(part, 1);
            }
            PartygoerBite.bite(partygoer, prey, owner, false);
            round.checkKilled(prey, owner, PartyAnimalRules.DEATH_REASON_EATEN);

            // Health mode off: a bite is the unforced kill. / 血量模式关闭：一口就是非强制击杀。
            round.revive(prey);
            round.mode.setEnabled(false);
            PartygoerBite.bite(partygoer, prey, null, false);
            round.checkKilledOutright(prey, null, PartyAnimalRules.DEATH_REASON_EATEN);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- The Magician's replays / 魔术师的回放 ----

    /**
     * A replayed revolver shot lands 8.5 and a replayed bat blow 10 on the part the puppet's look strikes, with the
     * owner answering for them: a leg is wounded, the head dies by the puppet's own kill with the owner and the
     * weapon's reason. A replayed plain attack does nothing to a player the pool covers (the fake proxy is never a
     * killer). With health mode off the shot kills outright.
     * 回放的一枪造成 8.5、回放的一棒造成 10，落在皮套视线击中的部位，由主人负责：腿部受伤，头部经由皮套自身的击杀致死，凶手为主人，
     * 死因为武器的死因。回放的普通攻击对血量池覆盖的玩家不起作用（假代理永远不是凶手）。血量模式关闭时那一枪直接击杀。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMagicianReplaysTheRevolverAndTheBatOnThePool(TestContext context) {
        Round round = new Round(context, "magician");
        try {
            ServerPlayerEntity owner = round.enlist("owner", WatheRoles.KILLER, ALOFT);
            ServerPlayerEntity victim = round.enlist("victim", WatheRoles.CIVILIAN, new BlockPos(1, 2, 3));
            round.begin(true);
            BodyHealthComponent body = BodyHealthComponent.KEY.get(victim);
            check(MagicianConstants.REPLAYED_REVOLVER_DAMAGE == 8.5F
                            && MeleeAttackDamage.of(new ItemStack(WatheItems.BAT)) == WatheBat.HIT_DAMAGE,
                    "the owner's replay damage: the revolver's 8.5, the bat's own attack damage 10");
            MagicianPlaybackFakePlayer proxy = new MagicianPlaybackFakePlayer(round.world,
                    new GameProfile(owner.getUuid(), "[MagicianReplay]"), owner.getUuid(), victim.getUuid(),
                    victim.getGameProfile().getName());
            MagicianPlaybackEntity visible = new MagicianPlaybackEntity(SparkDlcEntities.magicianPlayback(),
                    round.world);

            for (boolean bat : new boolean[] {false, true}) {
                round.revive(victim);
                proxy.setStackInHand(Hand.MAIN_HAND, new ItemStack(bat ? WatheItems.BAT : WatheItems.REVOLVER));
                float damage = bat ? WatheBat.HIT_DAMAGE : MagicianConstants.REPLAYED_REVOLVER_DAMAGE;
                double range = bat ? MagicianConstants.KNIFE_RANGE : MagicianConstants.REVOLVER_RANGE;
                Identifier reason = bat ? GameConstants.DeathReasons.BAT : GameConstants.DeathReasons.GUN;
                MagicianRecordedAction action = bat
                        ? new MagicianRecordedAction(0, MagicianRecordedAction.Type.BAT_HIT, null, 0, 0, 0, 0, null,
                        null, false)
                        : MagicianRecordedAction.gun(0);

                // From 1.1 blocks lower: the look runs through the legs. / 低 1.1 格：视线穿过腿部。
                place(proxy, visible, victim.getPos().add(0.0, -1.1, -2.0));
                Vec3d start = proxy.getEyePos();
                BodyPart leg = BodyHitboxRules.resolve(BodyHitboxes.currentPose(victim), start,
                        start.add(proxy.getRotationVec(1.0F).multiply(range))).part();
                check(LEGS.contains(leg), "the replayed look strikes " + leg);
                int[] expected = expected(victim, leg, damage);
                MagicianPlaybackActionExecutor.execute(owner, proxy, visible, action);
                checkPool(body, "a replayed " + (bat ? "bat" : "revolver") + " in the leg", expected);
                check(round.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim), "a wounded target died");

                place(proxy, visible, victim.getPos().add(0.0, 0.0, -2.0));
                MagicianPlaybackActionExecutor.execute(owner, proxy, visible, action);
                round.checkKilled(victim, owner, reason);
            }

            // A replayed punch: harmless on the pool. / 回放的拳击：在血量池上无害。
            round.revive(victim);
            proxy.setStackInHand(Hand.MAIN_HAND, ItemStack.EMPTY);
            place(proxy, visible, victim.getPos().add(0.0, 0.0, -2.0));
            MagicianPlaybackActionExecutor.execute(owner, proxy, visible, MagicianRecordedAction.attack(0));
            check(body.totalHealth() == FULL_POOL && round.kills().isEmpty(),
                    "a replayed punch hurt: " + body.totalHealth());

            // Health mode off: the shot in the leg kills outright. / 血量模式关闭：打中腿部的一枪直接击杀。
            round.mode.setEnabled(false);
            proxy.setStackInHand(Hand.MAIN_HAND, new ItemStack(WatheItems.REVOLVER));
            place(proxy, visible, victim.getPos().add(0.0, -1.1, -2.0));
            MagicianPlaybackActionExecutor.execute(owner, proxy, visible, MagicianRecordedAction.gun(0));
            round.checkKilledOutright(victim, owner, GameConstants.DeathReasons.GUN);
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    /** The part a projectile at {@code at} moving {@code motion} per tick enters (the rule). / 投射物进入的部位（规则）。 */
    private static BodyPart partOnProjectile(ServerPlayerEntity victim, Vec3d at, Vec3d motion) {
        return BodyHitboxRules.resolve(BodyHitboxes.currentPose(victim), at.subtract(motion), at.add(motion)).part();
    }

    /**
     * The pool after {@code amount} vanilla points on {@code part} through what {@code victim} wears now, by the pure
     * rule. / 按纯规则，{@code victim} 以当前穿戴在 {@code part} 上承受 {@code amount} 原版点数之后的血量池。
     */
    private static int[] expected(ServerPlayerEntity victim, BodyPart part, float amount) {
        int[] pool = BodyHealthComponent.KEY.get(victim).snapshot();
        float[] passThrough = BodyDamageService.armorPassThrough(victim, amount);
        if (passThrough == null) {
            BodyDamageRules.apply(pool, EnumSet.of(part), BodyDamageRules.fromVanilla(amount));
        } else {
            BodyDamageRules.apply(pool, EnumSet.of(part), BodyDamageRules.fromVanilla(amount), passThrough);
        }
        return pool;
    }

    /**
     * Vanilla's map of online players by UUID ({@code PlayerManager.getPlayer} reads it). A test player is never
     * connected through the player manager, so a test that needs one to count as online lists it here for the test's
     * span and takes it out again. Read by its dev-runtime name; this source set never ships.
     * 原版按 UUID 索引的在线玩家表（{@code PlayerManager.getPlayer} 读取它）。测试玩家从不经由玩家管理器连接，因此需要其算作
     * 在线的测试在测试期间把它列入此表，结束后再移除。按开发运行时的名称读取；本源码集从不发布。
     */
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

    /**
     * Sentences {@code sentenced} for 600 ticks in a Judge round of the two players, through the component's saved
     * form, as {@code ProtectionHitRulesGameTest} does. / 与 {@code ProtectionHitRulesGameTest} 相同，通过组件的存档形式在由
     * 这两名玩家组成的法官回合中判处 {@code sentenced} 600 刻。
     */
    private static void sentence(JudgeWorldComponent judge, ServerWorld world, ServerPlayerEntity sentenced,
                                 ServerPlayerEntity other) {
        NbtCompound tag = new NbtCompound();
        tag.putUuid("Match", UUID.nameUUIDFromBytes("sparkdlc-gametest-projectile-judge".getBytes(StandardCharsets.UTF_8)));
        tag.putInt("OpeningParticipants", 2);
        NbtList players = new NbtList();
        NbtCompound first = new NbtCompound();
        first.putUuid("Player", sentenced.getUuid());
        first.putLong("SentenceExpiry", world.getTime() + 600L);
        players.add(first);
        NbtCompound second = new NbtCompound();
        second.putUuid("Player", other.getUuid());
        second.putLong("SentenceExpiry", 0L);
        players.add(second);
        tag.put("Players", players);
        judge.readFromNbt(tag, world.getRegistryManager());
    }

    private static NinjaShurikenEntity shuriken(ServerWorld world, ServerPlayerEntity thrower, Vec3d at, Vec3d motion) {
        NinjaShurikenEntity shuriken = new NinjaShurikenEntity(world, thrower,
                new ItemStack(SparkDlcItems.ninjaShuriken()));
        shuriken.setPosition(at);
        shuriken.setVelocity(motion);
        check(world.spawnEntity(shuriken), "the shuriken is in the world");
        return shuriken;
    }

    /** A crimson skull launched from {@code from} straight north. / 自 {@code from} 向正北射出的赤首。 */
    private static MiniWitherSkullEntity skull(ServerWorld world, ServerPlayerEntity owner, Vec3d from) {
        check(MiniWitherSkullEntity.launch(owner, MiniWitherSkullEntity.Kind.CRIMSON, MiniWitherRules.Mode.HOSTILE,
                from, from.add(0.0, 0.0, -1.0)), "the skull was launched");
        List<MiniWitherSkullEntity> skulls = world.getEntitiesByClass(MiniWitherSkullEntity.class,
                new Box(from, from).expand(0.01), skull -> !skull.isRemoved());
        check(skulls.size() == 1, "one skull where it was launched: " + skulls.size());
        return skulls.get(0);
    }

    /**
     * One tick of a projectile's flight; then a projectile that is still there (one that missed) is taken away, so
     * it cannot fly on into other tests. / 投射物飞行一刻；之后仍在的投射物（未命中者）被移除，以免它继续飞进其他测试。
     */
    private static void fly(Entity projectile) {
        projectile.tick();
        if (!projectile.isRemoved()) {
            projectile.discard();
        }
    }

    /**
     * One tick of an axe's flight, then the axe is taken away: it pierces, and left in the world it would fly on into
     * other tests. / 飞斧飞行一刻，随后移除：它会贯穿，留在世界里会继续飞进其他测试。
     */
    private static void throwAxe(ServerWorld world, ServerPlayerEntity thrower, Vec3d at, Vec3d motion) {
        ThrowingAxeEntity axe = axe(world, thrower, at, motion);
        axe.tick();
        axe.discard();
    }

    private static ThrowingAxeEntity axe(ServerWorld world, ServerPlayerEntity thrower, Vec3d at, Vec3d motion) {
        ThrowingAxeEntity axe = new ThrowingAxeEntity(NoellesRolesEntities.THROWING_AXE_ENTITY, world);
        axe.setOwner(thrower);
        axe.setPosition(at);
        axe.setVelocity(motion);
        check(world.spawnEntity(axe), "the axe is in the world");
        return axe;
    }

    /** Opens a death-ray window and fires once, aimed due south and level. / 打开死亡射线窗口并水平朝正南发射一次。 */
    private static void fireRay(ServerPlayerEntity caster) {
        WitchPlayerComponent.KEY.get(caster).beginDeathRayWindow(MurderousWitchDeathRayRules.WINDOW_TICKS,
                MurderousWitchDeathRayRules.MAX_CHARGES);
        check(MurderousWitchDeathRayService.fire(caster, new FireDeathRayC2SPacket(SOUTH, 0.0F)), "the ray fired");
    }

    /** Puts the puppet's proxy and visible body at {@code feet}, facing south. / 把皮套的代理与可见身体放在 {@code feet}，面朝南。 */
    private static void place(MagicianPlaybackFakePlayer proxy, LivingEntity visible, Vec3d feet) {
        for (LivingEntity entity : List.of(proxy, visible)) {
            entity.setPosition(feet);
            entity.setYaw(SOUTH);
            entity.setHeadYaw(SOUTH);
            entity.setPitch(0.0F);
            // The replay's targeting reads the look at tick delta 0. / 回放的选取按 tick delta 0 读取视线。
            entity.prevYaw = SOUTH;
            entity.prevPitch = 0.0F;
        }
    }

    /** Stands the player on the block, facing south. / 让玩家站在该方块上，面朝南。 */
    private static Vec3d stand(TestContext context, ServerPlayerEntity player, BlockPos block) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(block));
        player.setPosition(feet);
        player.setYaw(SOUTH);
        player.setHeadYaw(SOUTH);
        player.bodyYaw = SOUTH;
        player.setPitch(0.0F);
        player.prevYaw = SOUTH;
        player.prevPitch = 0.0F;
        return feet;
    }

    /**
     * A faked running round, as in {@code BlastBodyDamageGameTest}: nothing global is touched before {@link #begin};
     * {@link #restore} puts back the round status, the role, profile and death of everyone enlisted, the psycho
     * counter, the health-mode switch, the round clock, the PvP switch and the bodies the deaths left, and takes every
     * player out of the world again.
     * 伪造的进行中对局，与 {@code BlastBodyDamageGameTest} 相同：在 {@link #begin} 之前不触碰任何全局状态；{@link #restore} 会恢复
     * 对局状态、每名被编入者的身份、档案与死亡记录、狂暴计数、血量模式开关、对局时钟、PvP 开关与死亡留下的尸体，并把每名玩家
     * 重新移出世界。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        private final TestContext context;
        private final String name;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;
        private final boolean pvpBefore;
        private final List<ServerPlayerEntity> members = new ArrayList<>();
        private final List<Role> roles = new ArrayList<>();
        private final List<ServerPlayerEntity> joined = new ArrayList<>();
        private final List<Vec3d> spots = new ArrayList<>();

        Round(TestContext context, String name) {
            this.context = context;
            this.name = name;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            pvpBefore = world.getServer().isPvpEnabled();
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            startRecording();
        }

        ServerPlayerEntity enlist(String who, Role role, BlockPos block) {
            ServerPlayerEntity player = newPlayer(context, name + "_" + who);
            spots.add(stand(context, player, block));
            check(world.spawnEntity(player) && world.getPlayers().contains(player), who + " is in the world");
            joined.add(player);
            members.add(player);
            roles.add(role);
            return player;
        }

        void begin(boolean healthMode) {
            mode.setEnabled(healthMode);
            // Vanilla's projectiles ask whether the thrower may hurt the player at all. / 原版投射物会询问投掷者能否伤害该玩家。
            world.getServer().setPvpEnabled(true);
            for (int index = 0; index < members.size(); index++) {
                game.addRole(members.get(index), roles.get(index));
            }
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity member : members) {
                check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(member),
                        "the faked round counts its players as alive");
            }
            KILLS.clear();
        }

        List<Kill> kills() {
            return List.copyOf(KILLS);
        }

        void clearKills() {
            KILLS.clear();
        }

        /**
         * Exactly one death was committed since the last check: {@code victim}'s, by {@code killer}, with the very
         * {@code reason} object, and it left one body.
         * 自上次检查以来恰好落定了一次死亡：{@code victim} 的死亡，凶手为 {@code killer}，死因就是 {@code reason} 这个对象本身，
         * 并留下一具尸体。
         */
        Kill checkKilled(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
            check(KILLS.size() == 1, "one death is committed: " + KILLS);
            Kill kill = KILLS.get(0);
            check(kill.victim() == victim && kill.killer() == killer, "the death is " + kill);
            check(kill.reason() == reason, "the death reason is not the weapon's own object: " + kill.reason());
            check(!GameFunctions.isPlayerPlayingAndAlive(victim), "the victim is alive");
            KILLS.clear();
            return kill;
        }

        /**
         * {@link #checkKilled}, and the victim's pool was whole when the kill was asked for: the weapon killed
         * outright without a body hit first. / {@link #checkKilled}，且请求击杀时受害者的血量池完好：武器直接击杀，此前没有
         * 部位受击。
         */
        void checkKilledOutright(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
            Kill kill = checkKilled(victim, killer, reason);
            check(kill.pool() == FULL_POOL, "the weapon struck the pool before its kill: " + kill.pool());
        }

        /** Brings a dead player back into the round, whole and where it stood. / 让死亡的玩家回到对局，状态完整并站回原位。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(net.minecraft.world.GameMode.SURVIVAL);
            player.setPosition(spots.get(joined.indexOf(player)));
            BodyHealthComponent.KEY.get(player).restoreAll();
            KILLS.clear();
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            Vec3d spot = spots.get(joined.indexOf(player));
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(spot, spot).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            stopRecording();
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : joined) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
                PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                psycho.psychoTicks = 0;
                psycho.armour = 0;
                if (!player.isRemoved()) {
                    player.remove(Entity.RemovalReason.DISCARDED);
                }
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
            world.getServer().setPvpEnabled(pvpBefore);
        }
    }

    /**
     * Records every death Wathe commits while a {@link Round} is open. The listener is registered once and stays;
     * it does nothing outside a round of this class.
     * 在 {@link Round} 打开期间记录 Wathe 落定的每一次死亡。监听器只注册一次并一直保留；在本类的对局之外不做任何事。
     */
    private static synchronized void startRecording() {
        if (!listening) {
            listening = true;
            KillPlayer.BEFORE.register((victim, killer, reason) -> {
                if (recording) {
                    POOL_AT_KILL.put(victim.getUuid(), BodyHealthComponent.KEY.get(victim).totalHealth());
                }
                return null;
            });
            KillPlayer.AFTER.register((victim, killer, reason) -> {
                if (recording) {
                    Integer pool = POOL_AT_KILL.remove(victim.getUuid());
                    KILLS.add(new Kill(victim, killer, reason, pool == null ? -1 : pool));
                }
            });
        }
        recording = true;
        KILLS.clear();
        POOL_AT_KILL.clear();
    }

    private static synchronized void stopRecording() {
        recording = false;
        KILLS.clear();
        POOL_AT_KILL.clear();
    }

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-projectile-body-" + name)
                .getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
    private static final class DeafNetworkHandler extends ServerPlayNetworkHandler {
        DeafNetworkHandler(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
        }
    }

    private static int[] fullPool() {
        return new int[] {35, 85, 70, 60, 60, 65, 65, 20, 20};
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] values = new int[PARTS.length];
        for (BodyPart part : PARTS) {
            values[part.ordinal()] = body.health(part);
        }
        check(Arrays.equals(values, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(values));
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
