package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.cooldown.api.AdminCooldownClear;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.item.bat.WatheBat;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordCombatService;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordDashService;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordItem;
import dev.caecorthus.sparkdlc.item.rope.RopeStrangleService;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.ApprenticePlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.mightyforce.MightyForceAbility;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.mightyforce.MightyForceCombatService;
import dev.caecorthus.sparkdlc.role.civilian.guardianangel.GuardianAngelEffects;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorLightsaberCombatService;
import dev.caecorthus.sparkdlc.role.civilian.savior.SaviorRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRoleRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverRules;
import dev.caecorthus.sparkdlc.role.civilian.undercover.UndercoverTomahawkService;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianConstants;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackManager;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianRecordedAction;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianStage;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterPeachwoodService;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterRules;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterSecondSkillComponent;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanMomentWorldComponent;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPardonService;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanPlayerComponent;
import dev.caecorthus.sparkdlc.role.neutral.ferryman.FerrymanTraits;
import dev.caecorthus.sparkdlc.role.witch.WitchFactionFeatureService;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRules;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchRuntimeComponent;
import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitRemovalReason;
import dev.caecorthus.sparkdlc.trait.civilian.jester.JesterTrait;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmService;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmTrait;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.util.Scheduler;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.CooldownUpdateS2CPacket;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.agmas.noellesroles.ModEffects;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.professor.IronManPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The melee weapons on the body-health pool (owner's damage sheet, 2026-11-30): the Wathe bat, the tactical tomahawk,
 * the Ceremonial Sword (slash and dash), the Peachwood Sword, the Savior's lightsaber, Mighty Force and the Rope. Each
 * through its real entry (the attack, its attack callback, its kill function), on real server players in a faked
 * running round: the part its look strikes takes its damage, through the armour over it (a head piece is worn by it); a
 * lethal hit kills through the weapon's own kill call, with the same killer and death reason; a wound triggers no
 * friendly-fire punishment and nothing that waits for a kill; a shield takes a hit whole; piercing weapons go through
 * layers; and with health mode off each weapon kills as before.
 *
 * <p>The harness is that of {@code ShieldHitGameTest}: real server players that never join, one server task per test,
 * and a {@code finally} that puts every global back.</p>
 *
 * 部位血量池上的近战武器（所有者伤害表，2026-11-30）：Wathe 球棒、战术斧、仪礼剑（斩击与冲刺）、桃木剑、救世主光剑、巨力与绳索。
 * 每一种都经由其真实入口（攻击、攻击回调、击杀函数），在伪造的进行中对局里对真实的服务端玩家检验：视线所击部位承受其伤害，并经过
 * 其上的护甲（头部护具因此损耗）；致死一击经由武器自身的击杀调用击杀，凶手与死因不变；伤势不触发任何误伤惩罚，也不触发任何
 * 等待击杀的效果；护盾整个接下一击；带穿透的武器击穿护盾层；血量模式关闭时每种武器都与以往一样击杀。
 *
 * <p>测试支架沿用 {@code ShieldHitGameTest}：从未加入的真实服务端玩家、每个测试一个服务器任务，并在 {@code finally} 中把所有
 * 全局状态恢复原状。</p>
 */
public final class MeleeBodyHitGameTest implements FabricGameTest {
    /** One pixel of the player model at scale 1. / 1 倍缩放下玩家模型的一个像素。 */
    private static final double PX = 1.875 / 32.0;
    /** How far in front of the victim the attacker's eyes are. / 攻击者的眼睛位于受害者前方的距离。 */
    private static final double STRIKE_DISTANCE = 2.0;
    /** The victim faces west (-X). / 受害者面朝西（-X）。 */
    private static final float VICTIM_YAW = 90.0F;
    /** An attacker in front of that victim looks east (+X). / 位于该受害者前方的攻击者朝东（+X）看。 */
    private static final float STRIKER_YAW = -90.0F;
    /** Heights above the victim's soles at which a look passes the head and a leg. / 视线穿过头部与腿部时距受害者脚底的高度。 */
    private static final double HEAD_UP = 28 * PX;
    private static final double LEG_UP = 6 * PX;
    private static final int[] WHOLE = {35, 85, 70, 60, 60, 65, 65, 20, 20};

    private static final List<Kill> KILLS = new ArrayList<>();
    private static boolean listening;
    private static boolean recording;

    // ---- The Wathe bat / Wathe 球棒 ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRefusedBatCannotHitEvenAtFullCharge(TestContext context) {
        Round round = new Round(context, "bat_refused");
        try {
            round.begin(false, WatheRoles.KILLER, SparkDlcRoles.saint());
            PlayerShopComponent.KEY.get(round.victim).setBalance(75);
            FerrymanPlayerComponent.KEY.get(round.victim).setCooldown(0);
            round.hold(new ItemStack(WatheItems.BAT));
            charge(round.attacker);
            round.attacker.attack(round.victim);
            check(FerrymanPardonService.onPress(round.victim), "refused the bat");
            charge(round.attacker);
            round.attacker.attack(round.victim);
            check(ExactItemCooldowns.remainingTicks(round.attacker, WatheItems.BAT) == 200
                    && GameFunctions.isPlayerPlayingAndAlive(round.victim), "the bat cannot bypass the 10 s lock");
        } finally {
            AdminCooldownClear.beforeRemove(round.attacker, WatheItems.BAT);
            round.restore();
        }
        context.complete();
    }

    /**
     * A fully charged bat swing at a covered player is one hit of 10 on the part the look strikes: on a leg it wounds
     * (the leg is emptied, the rest takes the overflow), knocks the victim back and resets the charge; on the head, under
     * a worn mask, it kills through Wathe's own kill, the attacker as killer and {@code wathe:bat} as reason, and the
     * mask is worn by it; a shield takes it whole. With health mode off one swing kills, as Wathe's wrapper does.
     * 对被覆盖玩家的满蓄力球棒一挥是落在视线所击部位的一次 10 点受击：打在腿上是伤势（该腿清空，其余部位承受溢出），击退受害者并
     * 重置蓄力；打在戴着面罩的头上则经 Wathe 自身的击杀击杀，攻击者为凶手、死因 {@code wathe:bat}，面罩因此损耗；护盾整个接下它。
     * 血量模式关闭时一挥即杀，与 Wathe 的包装一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theBatHitsThePartItStrikes(TestContext context) {
        Round round = new Round(context, "bat");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            round.hold(new ItemStack(WatheItems.BAT));

            round.aim(LEG_UP);
            charge(attacker);
            attacker.attack(victim);
            checkLegHit(round, WatheBat.HIT_DAMAGE, "a bat swing at a leg");
            check(victim.getVelocity().x > 0.0, "the landed swing knocks the victim back: " + victim.getVelocity());
            check(attacker.getAttackCooldownProgress(0.5F) < 1.0F, "the swing spent the charge");
            check(round.kills().isEmpty(), "a wound kills nobody");

            round.body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            round.aim(HEAD_UP);
            charge(attacker);
            attacker.attack(victim);
            checkPool(round.body, "a swing the Guardian Angel's shield took", WHOLE);
            check(!victim.hasStatusEffect(GuardianAngelEffects.guardianShield()), "the shield is spent by it");

            ItemStack mask = round.wearMask();
            charge(attacker);
            attacker.attack(victim);
            round.checkKilledBy(attacker, GameConstants.DeathReasons.BAT, "a bat swing at the head");
            checkWorn(mask);
            round.revive(victim);

            round.mode.setEnabled(false);
            round.aim(LEG_UP);
            charge(attacker);
            attacker.attack(victim);
            round.checkKilledBy(attacker, GameConstants.DeathReasons.BAT, "with health mode off a swing at a leg");
        } finally {
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aConvertedJesterCanBatARisenSoulInBothModes(TestContext context) {
        Round round = new Round(context, "soul");
        FerrymanMomentWorldComponent moment = FerrymanMomentWorldComponent.get(round.world);
        ServerPlayerEntity jester = round.attacker;
        ServerPlayerEntity soul = round.victim;
        try {
            round.begin(true, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            TraitPlayerComponent.KEY.get(jester).setActiveTraits(List.of(JesterTrait.ID), TraitAssignmentReason.INTERNAL);
            round.game.addRole(jester, Noellesroles.JESTER);
            round.game.addRole(soul, SparkDlcRoles.lostSoul());
            FerrymanTraits.ensureStandsFirm(soul);
            check(TraitPlayerComponent.KEY.get(soul).hasActiveTrait(StandsFirmTrait.ID), "the soul stands firm");
            moment.start(UUID.randomUUID(), Set.of(soul.getUuid()));

            round.hold(new ItemStack(WatheItems.BAT));
            round.aim(LEG_UP);
            charge(jester);
            jester.attack(soul);
            checkLegHit(round, WatheBat.HIT_DAMAGE, "a converted Jester's bat wounds a risen soul");

            round.mode.setEnabled(false);
            charge(jester);
            jester.attack(soul);
            round.checkKilledBy(jester, GameConstants.DeathReasons.BAT, "a converted Jester can kill a risen soul");
        } finally {
            moment.clear();
            TraitPlayerComponent.KEY.get(jester).clearActiveTraits(TraitRemovalReason.INTERNAL);
            TraitPlayerComponent.KEY.get(soul).clearActiveTraits(TraitRemovalReason.INTERNAL);
            round.restore();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void standsFirmProtectsOnlyTheSoulMomentsOwnTeam(TestContext context) {
        Round round = new Round(context, "crew");
        FerrymanMomentWorldComponent moment = FerrymanMomentWorldComponent.get(round.world);
        ServerPlayerEntity owner = round.attacker;
        ServerPlayerEntity soul = round.victim;
        Identifier knife = GameConstants.DeathReasons.KNIFE;
        try {
            round.begin(false, SparkDlcRoles.ferryman(), SparkDlcRoles.lostSoul());
            TraitPlayerComponent.KEY.get(owner).setActiveTraits(List.of(StandsFirmTrait.ID), TraitAssignmentReason.INTERNAL);
            FerrymanTraits.ensureStandsFirm(soul);
            moment.start(owner.getUuid(), Set.of(soul.getUuid()));
            check(StandsFirmService.blocksKill(soul, owner, knife), "the Charon cannot kill their soul");
            check(StandsFirmService.blocksKill(owner, soul, knife), "a soul cannot kill its Charon");

            round.game.addRole(soul, Noellesroles.JESTER);
            check(!StandsFirmService.blocksKill(owner, soul, knife), "a former soul is not an ally after changing role");
            moment.clear();
            check(!StandsFirmService.blocksKill(owner, soul, knife), "a Jester can hit the Charon outside the moment");

            round.game.addRole(soul, SparkDlcRoles.lostSoul());
            round.game.addRole(owner, Noellesroles.TAOTIE);
            moment.start(UUID.randomUUID(), Set.of(soul.getUuid()));
            check(!StandsFirmService.blocksKill(soul, owner, knife), "another neutral can hit a soul");
            round.game.addRole(owner, SparkDlcRoles.lostSoul());
            check(!StandsFirmService.blocksKill(soul, owner, knife), "a matching role alone is not membership");
            moment.start(UUID.randomUUID(), Set.of(owner.getUuid(), soul.getUuid()));
            check(StandsFirmService.blocksKill(soul, owner, knife), "fellow souls cannot kill one another");
        } finally {
            moment.clear();
            TraitPlayerComponent.KEY.get(owner).clearActiveTraits(TraitRemovalReason.INTERNAL);
            TraitPlayerComponent.KEY.get(soul).clearActiveTraits(TraitRemovalReason.INTERNAL);
            round.restore();
        }
        context.complete();
    }

    /**
     * The swing reads the attack damage of the bat stack in the hand ({@code MeleeAttackDamage.of}), not
     * {@link WatheBat#HIT_DAMAGE}: a bat whose base attack-damage modifier was patched to a total of 7.5, its attack
     * speed kept, takes 75 body points from a whole pool where the bat as it is registered takes 100.
     * 挥击读取的是手中球棒物品堆的攻击伤害（{@code MeleeAttackDamage.of}），而不是 {@link WatheBat#HIT_DAMAGE}：基础攻击伤害修饰被
     * 改写为合计 7.5、攻速保留的球棒，从完好的血量池打掉 75 点部位伤害，而原样的球棒打掉 100 点。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aBatSwingReadsTheAttackDamageOfItsStack(TestContext context) {
        Round round = new Round(context, "patched_bat");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            float patchedDamage = 7.5F;
            ItemStack patched = new ItemStack(WatheItems.BAT);
            patched.set(DataComponentTypes.ATTRIBUTE_MODIFIERS, MeleeAttackDamage.withAttackDamage(
                    patched.getOrDefault(DataComponentTypes.ATTRIBUTE_MODIFIERS, AttributeModifiersComponent.DEFAULT),
                    patchedDamage));
            check(MeleeAttackDamage.of(patched) == patchedDamage && patchedDamage != WatheBat.HIT_DAMAGE
                            && MeleeAttackDamage.of(new ItemStack(WatheItems.BAT)) == WatheBat.HIT_DAMAGE,
                    "the patched bat carries 7.5 attack damage and the bat itself still its 10");
            round.hold(patched);
            round.aim(LEG_UP);
            charge(attacker);
            attacker.attack(victim);
            checkLegHit(round, patchedDamage, "a swing of a bat patched to 7.5 attack damage at a leg");

            round.body.restoreAll();
            round.hold(new ItemStack(WatheItems.BAT));
            charge(attacker);
            attacker.attack(victim);
            checkLegHit(round, WatheBat.HIT_DAMAGE, "a swing of the bat as it is registered at a leg");
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * A recording Magician's fully charged bat swings on the pool are each recorded once as {@code BAT_HIT}, as every
     * such swing was at Wathe's kill call: a wound, a swing a shield takes and a lethal one alike, the lethal one not
     * twice (its kill runs Wathe's kill call inside the swing). With health mode off the kill call records it, once.
     * 录制中魔术师在血量池上的每次满蓄力球棒挥击都被录制为一次 {@code BAT_HIT}，与以往每一次这样的挥击在 Wathe 击杀调用处被录制
     * 一致：伤势、被护盾接下的一挥与致死的一挥皆然，致死的一挥不会录制两次（其击杀在这一挥之内执行 Wathe 的击杀调用）。血量模式
     * 关闭时由击杀调用录制，仅一次。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aRecordingMagicianRecordsEachBatSwingOnce(TestContext context) {
        Round round = new Round(context, "magician");
        MagicianPlayerComponent magician = MagicianPlayerComponent.KEY.get(round.attacker);
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, magician(), WatheRoles.CIVILIAN);
            round.hold(new ItemStack(WatheItems.BAT));
            magician.setCooldownTicks(0);
            magician.startRecording();
            check(magician.stage() == MagicianStage.RECORDING, "the Magician records");

            round.aim(LEG_UP);
            charge(attacker);
            attacker.attack(victim);
            check(round.kills().isEmpty(), "the swing at a leg wounds");
            check(batHits(magician) == 1, "a wound is recorded: " + batHits(magician));

            round.body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            round.aim(HEAD_UP);
            charge(attacker);
            attacker.attack(victim);
            checkPool(round.body, "a swing the Guardian Angel's shield took", WHOLE);
            check(batHits(magician) == 2, "a swing a shield takes is recorded: " + batHits(magician));

            charge(attacker);
            attacker.attack(victim);
            round.checkKilledBy(attacker, GameConstants.DeathReasons.BAT, "a recorded swing at the head");
            check(batHits(magician) == 3, "a lethal swing is recorded once: " + batHits(magician));
            round.revive(victim);

            round.mode.setEnabled(false);
            round.aim(LEG_UP);
            charge(attacker);
            attacker.attack(victim);
            round.checkKilledBy(attacker, GameConstants.DeathReasons.BAT, "with health mode off a recorded swing");
            check(batHits(magician) == 4, "with health mode off the kill call records it once: "
                    + batHits(magician));
        } finally {
            magician.reset();
            round.restore();
        }
        context.complete();
    }

    /**
     * Playback consumes the cache, so two owners cover both states and catch cleanup that affects another Magician.
     * 播放会消耗缓存，用两名魔术师同时覆盖两种状态，并检查换职清理不会波及另一人。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void losingMagicianClearsOnlyTheOwnersRecordingOrPuppet(TestContext context) {
        Round round = new Round(context, "replay");
        MagicianPlayerComponent ready = MagicianPlayerComponent.KEY.get(round.attacker);
        MagicianPlayerComponent playing = MagicianPlayerComponent.KEY.get(round.victim);
        try {
            round.begin(false, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            for (ServerPlayerEntity player : List.of(round.attacker, round.victim)) {
                round.reassign(player, magician());
                MagicianPlayerComponent state = MagicianPlayerComponent.KEY.get(player);
                check(state.cooldownTicks() == MagicianConstants.INITIAL_COOLDOWN_TICKS
                                && state.rosterEntry(round.victim.getUuid()) != null,
                        "a mid-round Magician receives the opening cooldown and round roster");
                state.setCooldownTicks(0);
                state.startRecording();
                state.stopRecordingEarly();
                check(state.stage() == MagicianStage.READY_PLAYBACK && MagicianPlaybackManager.hasCachedRecording(player),
                        "an early stop caches the recording");
            }
            NbtCompound saved = new NbtCompound();
            playing.writeToNbt(saved, round.world.getRegistryManager());
            playing.readFromNbt(saved, round.world.getRegistryManager());
            check(playing.stage() == MagicianStage.IDLE && playing.frames().isEmpty()
                            && playing.rosterEntry(round.attacker.getUuid()) != null,
                    "a server component reload keeps the roster, not the recorded frames");
            playing.startPlayback();
            round.reassign(round.attacker, WatheRoles.KILLER);
            check(ready.stage() == MagicianStage.IDLE && ready.roster().isEmpty() && ready.frames().isEmpty()
                            && !MagicianPlaybackManager.hasCachedRecording(round.attacker),
                    "the former Magician loses the roster, frames and cached recording");
            MagicianPlaybackEntity puppet = MagicianPlaybackManager.livePuppets(round.world).stream()
                    .filter(entity -> MagicianPlaybackManager.isOwnedBy(entity, round.victim))
                    .findFirst().orElseThrow(() -> new GameTestException("the other Magician keeps the live puppet"));
            round.reassign(round.victim, WatheRoles.CIVILIAN);
            check(puppet.isRemoved() && !playing.holdsMagicianState(), "role loss discards the owner's live puppet");
        } finally {
            ready.reset();
            playing.reset();
            round.restore();
        }
        context.complete();
    }

    // ---- The tactical tomahawk / 战术斧 ----

    /**
     * A tomahawk swing at a covered innocent: a wound (a leg) costs no kill cooldown and no 小脑; a lethal one (the
     * head) kills with {@code sparkdlc:tomahawk}, cools the tomahawk down and kills the Undercover with
     * {@code wathe:shot_innocent}; one a shield takes whole cools it down too ("被挡也进冷却") and kills nobody. With
     * health mode off a swing at a leg kills, cools down and costs the Undercover its life, as before.
     * 战术斧挥向被覆盖的好人：伤势（腿部）不进击杀冷却，也不小脑；致死一击（头部）以 {@code sparkdlc:tomahawk} 击杀、让战术斧冷却，
     * 并以 {@code wathe:shot_innocent} 处死卧底；被护盾整个接下的一击同样进冷却（「被挡也进冷却」），且无人死亡。血量模式关闭时，
     * 挥向腿部即击杀、进冷却，卧底照旧赔上性命。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTomahawkWoundsWithoutCooldownOrPunishment(TestContext context) {
        Round round = new Round(context, "tomahawk");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, undercover(), WatheRoles.CIVILIAN);
            UndercoverPlayerComponent.KEY.get(attacker).enterStage2();
            Item tomahawk = SparkDlcItems.tacticalTomahawk();
            round.hold(new ItemStack(tomahawk));

            round.aim(LEG_UP);
            tomahawk(round);
            checkLegHit(round, UndercoverRules.TOMAHAWK_HIT_DAMAGE, "a tomahawk swing at a leg");
            check(!attacker.getItemCooldownManager().isCoolingDown(tomahawk), "a wound costs no kill cooldown");
            check(GameFunctions.isPlayerPlayingAndAlive(attacker) && round.kills().isEmpty(),
                    "a wound of an innocent costs the Undercover nothing");

            round.body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            tomahawk(round);
            checkPool(round.body, "a swing the Guardian Angel's shield took", WHOLE);
            check(attacker.getItemCooldownManager().isCoolingDown(tomahawk), "a blocked swing cools down too");
            check(GameFunctions.isPlayerPlayingAndAlive(attacker) && round.kills().isEmpty(),
                    "a blocked swing costs the Undercover nothing else");
            attacker.getItemCooldownManager().remove(tomahawk);

            ItemStack mask = round.wearMask();
            round.aim(HEAD_UP);
            tomahawk(round);
            check(round.kills().size() == 2, "the victim and then the Undercover die: " + round.kills());
            Kill first = round.kills().get(0);
            check(first.victim() == victim && first.killer() == attacker
                            && first.reason() == UndercoverTomahawkService.DEATH_REASON,
                    "the victim dies by the tomahawk, its attacker the killer: " + first);
            Kill second = round.kills().get(1);
            check(second.victim() == attacker && second.reason() == GameConstants.DeathReasons.SHOT_INNOCENT,
                    "then the Undercover pays for the innocent: " + second);
            check(attacker.getItemCooldownManager().isCoolingDown(tomahawk), "a kill cools the tomahawk down");
            checkWorn(mask);
            round.revive(victim);
            round.revive(attacker);
            UndercoverPlayerComponent.KEY.get(attacker).enterStage2();
            round.hold(new ItemStack(tomahawk));
            attacker.getItemCooldownManager().remove(tomahawk);

            round.mode.setEnabled(false);
            round.aim(LEG_UP);
            tomahawk(round);
            check(round.kills().size() == 2 && round.kills().get(0).victim() == victim
                            && round.kills().get(1).victim() == attacker,
                    "with health mode off a swing at a leg kills and the Undercover pays: " + round.kills());
            check(attacker.getItemCooldownManager().isCoolingDown(tomahawk), "and cools down");
        } finally {
            round.restore();
        }
        context.complete();
    }

    // ---- The Ceremonial Sword / 仪礼剑 ----

    /**
     * The sword's slash (15) and dash (20) on the pool: at a leg each wounds and costs no sword cooldown; a lethal
     * slash at the head kills with {@code sparkdlc:ceremonial_blade}, through every layer it meets (Iron Man and one
     * whiskey level together, the Guardian Angel's shield, one psycho layer: each spent once), and costs the 30 s
     * cooldown. With health mode off a slash at a leg kills, as before.
     * 仪礼剑的斩击（15）与冲刺（20）在血量池上：打在腿上都是伤势，不进剑杀冷却；斩向头部的致死一击以
     * {@code sparkdlc:ceremonial_blade} 击杀，击穿途中遇到的每一层（铁人与一级威士忌一同、守护天使护盾、一层疯魔护甲，各消耗一次），
     * 并进入 30 秒冷却。血量模式关闭时斩向腿部即击杀，与以往一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCeremonialSwordWoundsAndPiercesEveryLayer(TestContext context) {
        Round round = new Round(context, "sword");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, SparkDlcRoles.grandWitch(), WatheRoles.CIVILIAN);
            round.hold(new ItemStack(SparkDlcItems.ceremonialSword()));
            GrandWitchRuntimeComponent runtime = GrandWitchRuntimeComponent.KEY.get(attacker);

            round.aim(LEG_UP);
            charge(attacker);
            check(CeremonialSwordCombatService.tryHandleAttack(attacker, round.world, Hand.MAIN_HAND, victim)
                    == ActionResult.SUCCESS, "the slash is the sword's");
            checkLegHit(round, GrandWitchRules.CEREMONIAL_SWORD_SLASH_DAMAGE, "a slash at a leg");
            check(runtime.getSwordKillCooldownTicks() == 0 && round.kills().isEmpty(), "a wound costs no cooldown");

            round.body.restoreAll();
            CeremonialSwordCombatService.killWithCeremonialSword(attacker, victim,
                    CeremonialSwordCombatService.Blow.DASH);
            checkLegHit(round, GrandWitchRules.CEREMONIAL_SWORD_DASH_DAMAGE, "a dash contact along a look at a leg");
            check(runtime.getSwordKillCooldownTicks() == 0 && round.kills().isEmpty(), "a dash wound costs nothing");

            round.body.restoreAll();
            IronManPlayerComponent.KEY.get(victim).applyBuff();
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(victim);
            psycho.psychoTicks = 200;
            psycho.armour = 2;
            ItemStack mask = round.wearMask();
            round.aim(HEAD_UP);
            charge(attacker);
            CeremonialSwordCombatService.tryHandleAttack(attacker, round.world, Hand.MAIN_HAND, victim);
            round.checkKilledBy(attacker, SparkDlcDeathReasons.CEREMONIAL_BLADE, "a slash at the head");
            check(!IronManPlayerComponent.KEY.get(victim).hasBuff() && whiskeyLayers(victim) == 1
                            && !victim.hasStatusEffect(GuardianAngelEffects.guardianShield()) && psycho.getArmour() == 1,
                    "the slash went through every layer, spending each once: Iron Man "
                            + IronManPlayerComponent.KEY.get(victim).hasBuff() + ", whiskey " + whiskeyLayers(victim)
                            + ", psycho " + psycho.getArmour());
            checkWorn(mask);
            check(runtime.getSwordKillCooldownTicks() == GrandWitchRules.CEREMONIAL_SWORD_KILL_COOLDOWN_TICKS,
                    "a real kill costs the 30 s cooldown: " + runtime.getSwordKillCooldownTicks());
            psycho.psychoTicks = 0;
            psycho.armour = 0;
            victim.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
            round.revive(victim);
            runtime.setSwordKillCooldownTicks(0);

            round.mode.setEnabled(false);
            round.aim(LEG_UP);
            charge(attacker);
            CeremonialSwordCombatService.tryHandleAttack(attacker, round.world, Hand.MAIN_HAND, victim);
            round.checkKilledBy(attacker, SparkDlcDeathReasons.CEREMONIAL_BLADE,
                    "with health mode off a slash at a leg");
            runtime.setSwordKillCooldownTicks(0);
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The sword is its holder's, whatever the role (owner 2026-12-01): a Civilian who holds one gets the movement
     * bonus, keeps the sword through a role assignment that is not the Grand Witch's, dashes on the right click with
     * the 5 s item cooldown sent to the holder's own client, and a kill puts the 30 s kill cooldown in the holder's own
     * {@code sparkdlc:grand_witch_runtime}, which syncs to the holder: the two timers the sword's HUD reads.
     * 仪礼剑属于持有者，与职业无关（所有者 2026-12-01）：持剑的平民获得移速加成，在一次非大魔女的身份分配后仍保有此剑，
     * 右键冲刺并把 5 秒物品冷却发给持有者自己的客户端；击杀则把 30 秒击杀冷却写入持有者自己的
     * {@code sparkdlc:grand_witch_runtime} 并同步给持有者——这正是仪礼剑 HUD 读取的两个计时。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theCeremonialSwordServesAHolderWhoIsNoGrandWitch(TestContext context) {
        Round round = new Round(context, "sword_holder");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(false, WatheRoles.CIVILIAN, WatheRoles.CIVILIAN);
            Item sword = SparkDlcItems.ceremonialSword();
            round.hold(new ItemStack(sword));
            GrandWitchRuntimeComponent runtime = GrandWitchRuntimeComponent.KEY.get(attacker);
            runtime.setSwordKillCooldownTicks(0);
            attacker.getItemCooldownManager().remove(sword);

            runtime.serverTick();
            check(attacker.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED)
                            .hasModifier(SparkDLC.id("ceremonial_sword_movement_speed")),
                    "a Civilian holding the sword moves faster");

            WitchFactionFeatureService.assignForRole(attacker, WatheRoles.CIVILIAN);
            check(attacker.getMainHandStack().isOf(sword), "a role that is not the Grand Witch's keeps the sword");

            round.aim(LEG_UP);
            List<Packet<?>> sent = new ArrayList<>();
            DeafNetworkHandler.heard = sent;
            TypedActionResult<ItemStack> dash;
            try {
                dash = attacker.getMainHandStack().use(round.world, attacker, Hand.MAIN_HAND);
            } finally {
                DeafNetworkHandler.heard = null;
                CeremonialSwordDashService.cancel(attacker);
            }
            check(dash.getResult().isAccepted(), "the right click dashes for a Civilian: " + dash.getResult());
            check(attacker.getItemCooldownManager().isCoolingDown(sword), "the dash cools the sword down");
            check(sent.stream().anyMatch(packet -> packet instanceof CooldownUpdateS2CPacket update
                            && update.item() == sword && update.cooldown() == CeremonialSwordItem.DASH_COOLDOWN_TICKS),
                    "the dash cooldown is sent to the holder's own client: " + sent);

            charge(attacker);
            check(CeremonialSwordCombatService.tryHandleAttack(attacker, round.world, Hand.MAIN_HAND, victim)
                    == ActionResult.SUCCESS, "the slash is the sword's");
            round.checkKilledBy(attacker, SparkDlcDeathReasons.CEREMONIAL_BLADE, "a Civilian's slash");
            check(runtime.getSwordKillCooldownTicks() == GrandWitchRules.CEREMONIAL_SWORD_KILL_COOLDOWN_TICKS,
                    "the kill costs the holder the 30 s cooldown: " + runtime.getSwordKillCooldownTicks());
            check(runtime.shouldSyncWith(attacker) && !runtime.shouldSyncWith(victim),
                    "the kill cooldown syncs to the holder alone");
            RegistryByteBuf buf = new RegistryByteBuf(Unpooled.buffer(), round.world.getRegistryManager());
            try {
                runtime.writeSyncPacket(buf, attacker);
                GrandWitchRuntimeComponent client = new GrandWitchRuntimeComponent(attacker);
                client.applySyncPacket(buf);
                check(client.getSwordKillCooldownTicks() == GrandWitchRules.CEREMONIAL_SWORD_KILL_COOLDOWN_TICKS,
                        "the holder's client reads the 30 s cooldown: " + client.getSwordKillCooldownTicks());
            } finally {
                buf.release();
            }

            round.revive(victim);
            charge(attacker);
            CeremonialSwordCombatService.tryHandleAttack(attacker, round.world, Hand.MAIN_HAND, victim);
            check(round.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim),
                    "the kill cooldown holds a Civilian's next slash back: " + round.kills());
        } finally {
            GrandWitchRuntimeComponent.KEY.get(round.attacker).setSwordKillCooldownTicks(0);
            round.attacker.getItemCooldownManager().remove(SparkDlcItems.ceremonialSword());
            round.restore();
        }
        context.complete();
    }

    // ---- The Peachwood Sword / 桃木剑 ----

    /**
     * A full-charge Peachwood hit is four cuts of 5, each its own hit: Otherworld layers take the first ones whole, the
     * rest land on the struck part (two cuts at a leg wound the Specter); at the head the cut after the last layer kills
     * with the knife's reason and the cuts stop. With health mode off the cut after the last layer kills, as before.
     * 桃木剑满蓄力的一击是四刀，每刀 5 点、各为一次受击：里世界护盾层把前几刀整个接下，其余落在所击部位（两刀砍在腿上让幽魂受伤）；
     * 砍向头部时，最后一层之后的那一刀以小刀死因击杀，随后不再出刀。血量模式关闭时，最后一层之后的那一刀击杀，与以往一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePeachwoodSwordCutsFourTimes(TestContext context) {
        Round round = new Round(context, "peachwood");
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.CIVILIAN, SparkDlcRoles.specter());
            // Creative wielders are exempt from the Otherworld and sanity gates of the sword (in-game testing).
            // 创造模式持有者免于桃木剑的里世界与理智门槛（游戏内测试用）。
            attacker.changeGameMode(GameMode.CREATIVE);
            round.hold(new ItemStack(SparkDlcItems.peachwoodSword()));
            SpecterSecondSkillComponent specter = SpecterSecondSkillComponent.KEY.get(victim);

            specter.clear();
            check(specter.activate(2), "the Otherworld window opens with two layers");
            round.aim(LEG_UP);
            peachwood(round);
            check(specter.getShieldLayers() == 0, "two cuts spent the two layers: " + specter.getShieldLayers());
            checkLegHit(round, 2 * SpecterRules.PEACHWOOD_CUT_DAMAGE,
                    "two cuts that landed on a leg");

            round.body.restoreAll();
            specter.clear();
            check(specter.activate(1), "the Otherworld window opens with one layer");
            round.aim(HEAD_UP);
            peachwood(round);
            round.checkKilledBy(attacker, GameConstants.DeathReasons.KNIFE, "the cut after the last layer, at the head");
            check(round.kills().size() == 1, "the cuts stop at the death: " + round.kills());
            round.revive(victim);

            round.mode.setEnabled(false);
            specter.clear();
            check(specter.activate(2), "the Otherworld window opens with two layers");
            round.aim(LEG_UP);
            peachwood(round);
            check(specter.getShieldLayers() == 0, "with health mode off two cuts spent the layers");
            round.checkKilledBy(attacker, GameConstants.DeathReasons.KNIFE, "with health mode off the third cut");
            specter.clear();
        } finally {
            round.restore();
        }
        context.complete();
    }

    /**
     * The Peachwood Sword in any living holder's hand (owner 2026-12-01, an item is never bound to a role). A killer,
     * whom the Otherworld never hands a sword to, holds one: with the window closed the hit is refused and the sweep
     * takes the sword (the gate that stays); with it open the sweep leaves the sword, grants no second one, and a
     * full-charge hit on the Specter is accepted and kills; a holder who is no longer alive loses the sword even
     * while the window is open.
     * 任何存活持有者手中的桃木剑（所有者 2026-12-01，物品永远不绑定角色）。里世界从不发剑给杀手，而一名杀手持有一把：窗口关闭时
     * 这一击被拒绝，检查会收走剑（保留下来的门槛）；窗口开启时检查不动这把剑、也不再发第二把，对幽魂的满蓄力一击被接受并击杀；
     * 不再存活的持有者即使在窗口开启期间也会失去剑。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void thePeachwoodSwordWorksForAnyLivingHolderWhileTheOtherworldIsOpen(TestContext context) {
        Round round = new Round(context, "peachwood_any_holder");
        SpecterOtherworldComponent window = SpecterOtherworldComponent.KEY.get(round.world);
        try {
            ServerPlayerEntity attacker = round.attacker;
            round.begin(false, WatheRoles.KILLER, SparkDlcRoles.specter());
            check(!window.isActive(), "no Otherworld window is open when the test starts");
            round.hold(new ItemStack(SparkDlcItems.peachwoodSword()));
            round.aim(LEG_UP);

            charge(attacker);
            check(attackCallback(SpecterPeachwoodService.class, round) == ActionResult.FAIL,
                    "with the window closed the hit is refused");
            check(round.kills().isEmpty(), "a refused hit kills nobody");
            peachwoodSweep(attacker);
            check(peachwoodSwords(attacker) == 0, "with the window closed the sweep takes the sword");

            window.start(200, null);
            round.hold(new ItemStack(SparkDlcItems.peachwoodSword()));
            peachwoodSweep(attacker);
            check(peachwoodSwords(attacker) == 1,
                    "with the window open a living holder keeps the sword and is granted no second one: "
                            + peachwoodSwords(attacker));
            peachwood(round);
            round.checkKilledBy(attacker, GameConstants.DeathReasons.KNIFE,
                    "a killer's full-charge hit on a Specter without layers");

            ((GameWorldComponentAccessor) round.game).sparkdlc$getDeadPlayers().add(attacker.getUuid());
            peachwoodSweep(attacker);
            check(peachwoodSwords(attacker) == 0, "a holder who is no longer alive loses the sword");
        } finally {
            window.clear();
            round.restore();
        }
        context.complete();
    }

    private static void peachwoodSweep(ServerPlayerEntity player) {
        try {
            Method maintain = SpecterPeachwoodService.class.getDeclaredMethod("maintain", ServerPlayerEntity.class);
            maintain.setAccessible(true);
            maintain.invoke(null, player);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot run the Peachwood sweep: " + failure);
        }
    }

    private static int peachwoodSwords(ServerPlayerEntity player) {
        return player.getInventory().count(SparkDlcItems.peachwoodSword());
    }

    // ---- The Savior's lightsaber / 救世主光剑 ----

    /**
     * A lightsaber strike is one hit of 100 that pierces nine layers: through the Guardian Angel's shield and Iron Man
     * with one whiskey level it kills with {@code sparkdlc:lightsaber_kill}, schedules the innocent-kill punishment and
     * costs the 30 s cooldown; the Democracy Shield takes it whole, which costs the cooldown and kills nobody; a hit an
     * immunity voids (the Pig God's freeze) costs nothing and punishes nobody, where with health mode off the same
     * strike, whose kill the freeze cancels, is still punished, as before.
     * 光剑的一击是一次击穿九层的 100 点受击：穿过守护天使护盾与铁人加一级威士忌，以 {@code sparkdlc:lightsaber_kill} 击杀，安排误杀
     * 惩罚，并进入 30 秒冷却；民主盾牌把它整个接下，这同样进冷却且无人死亡；被免疫判为无效的一击（皮革噶的定身）不付出任何代价，
     * 也不惩罚任何人；而血量模式关闭时，同样一击的击杀被定身取消，却照旧受到惩罚，与以往一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLightsaberPiercesNineLayersAndPunishesOnlyAKill(TestContext context) {
        Round round = new Round(context, "lightsaber");
        GameWorldComponent.ShootInnocentPunishment policyBefore = round.game.getShootInnocentPunishment();
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(round.victim);
        WitchPlayerComponent.PigChaseState chaseBefore = witch.pigChaseState();
        List<Scheduler.ScheduledTask> tasks = scheduledTasks();
        List<Scheduler.ScheduledTask> tasksBefore = List.copyOf(tasks);
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.begin(true, SparkDlcRoles.savior(), WatheRoles.CIVILIAN);
            Item lightsaber = SparkDlcItems.saviorLightsaber();
            round.hold(new ItemStack(lightsaber));

            IronManPlayerComponent.KEY.get(victim).applyBuff();
            victim.addStatusEffect(new StatusEffectInstance(ModEffects.WHISKEY_SHIELD, 400, 1));
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            ItemStack mask = round.wearMask();
            round.aim(HEAD_UP);
            lightsaber(round);
            round.checkKilledBy(attacker, SaviorRules.LIGHTSABER_DEATH_REASON, "a strike through three layers");
            check(!IronManPlayerComponent.KEY.get(victim).hasBuff() && whiskeyLayers(victim) == 1
                    && !victim.hasStatusEffect(GuardianAngelEffects.guardianShield()), "every layer was spent once");
            checkWorn(mask);
            check(attacker.getItemCooldownManager().isCoolingDown(lightsaber), "a kill costs the 30 s cooldown");
            check(punishmentsScheduled(tasks, tasksBefore) == 1, "a real kill of an innocent is punished");
            victim.removeStatusEffect(ModEffects.WHISKEY_SHIELD);
            round.revive(victim);
            attacker.getItemCooldownManager().remove(lightsaber);

            raiseShield(victim);
            round.aim(LEG_UP);
            lightsaber(round);
            checkPool(round.body, "a strike the Democracy Shield took whole", WHOLE);
            check(round.kills().isEmpty() && GameFunctions.isPlayerPlayingAndAlive(victim), "and killed nobody");
            check(attacker.getItemCooldownManager().isCoolingDown(lightsaber),
                    "a strike a shield took costs what a kill costs");
            check(punishmentsScheduled(tasks, tasksBefore) == 0, "a strike a shield took is not punished");
            lowerShield(victim);
            attacker.getItemCooldownManager().remove(lightsaber);

            round.game.addRole(victim, SparkDlcRoles.pigGod());
            witch.applyPigChaseState(new WitchPlayerComponent.PigChaseState(40, 0, 0, round.feet.x, round.feet.y,
                    round.feet.z, false));
            check(witch.isPigChaseFreezeActive(), "the Pig God is frozen");
            lightsaber(round);
            checkPool(round.body, "a strike the freeze voided", WHOLE);
            check(!attacker.getItemCooldownManager().isCoolingDown(lightsaber), "a voided strike costs no cooldown");
            check(punishmentsScheduled(tasks, tasksBefore) == 0, "a voided strike is not punished");

            round.mode.setEnabled(false);
            lightsaber(round);
            check(GameFunctions.isPlayerPlayingAndAlive(victim), "with health mode off the freeze stops the kill");
            check(punishmentsScheduled(tasks, tasksBefore) == 1, "and the strike is punished, as before");
        } finally {
            tasks.retainAll(tasksBefore);
            witch.applyPigChaseState(chaseBefore);
            round.game.setShootInnocentPunishment(policyBefore);
            round.restore();
        }
        context.complete();
    }

    // ---- Mighty Force / 巨力 ----

    /**
     * A Mighty Force strike at a covered innocent is one hit of 30: at a leg it wounds and the Apprentice keeps her life
     * and her Mighty Force; at the head it kills with {@code sparkdlc:mighty_force} and the misfire kills her with
     * {@code wathe:shot_innocent}; a shield takes it whole with no misfire. With health mode off a strike at a leg kills
     * and misfires, as before.
     * 巨力打向被覆盖的好人是一次 30 点受击：打在腿上是伤势，预备魔女保住性命与巨力；打在头上以 {@code sparkdlc:mighty_force} 击杀，
     * 误杀以 {@code wathe:shot_innocent} 处死她；护盾整个接下它，不算误杀。血量模式关闭时打在腿上即击杀并误杀，与以往一致。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void mightyForceMisfiresOnlyOnADeath(TestContext context) {
        Round round = new Round(context, "mightyforce");
        GameWorldComponent.ShootInnocentPunishment policyBefore = round.game.getShootInnocentPunishment();
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.game.setShootInnocentPunishment(GameWorldComponent.ShootInnocentPunishment.KILL_SHOOTER);
            round.begin(true, SparkDlcRoles.apprenticeWitch(), WatheRoles.CIVILIAN);
            round.hold(ItemStack.EMPTY);

            round.aim(LEG_UP);
            mightyForce(round);
            checkLegHit(round, MightyForceAbility.HIT_DAMAGE, "a strike at a leg");
            check(GameFunctions.isPlayerPlayingAndAlive(attacker) && round.kills().isEmpty()
                            && !ApprenticePlayerComponent.KEY.get(attacker).isMightyForceForfeited(),
                    "a wound of an innocent is no misfire");

            round.body.restoreAll();
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));
            mightyForce(round);
            checkPool(round.body, "a strike the Guardian Angel's shield took", WHOLE);
            check(GameFunctions.isPlayerPlayingAndAlive(attacker) && round.kills().isEmpty(),
                    "a strike a shield took is no misfire");

            ItemStack mask = round.wearMask();
            round.aim(HEAD_UP);
            mightyForce(round);
            check(round.kills().size() == 2 && round.kills().get(0).victim() == victim
                            && round.kills().get(0).killer() == attacker
                            && round.kills().get(0).reason() == SparkDlcDeathReasons.MIGHTY_FORCE
                            && round.kills().get(1).victim() == attacker
                            && round.kills().get(1).reason() == GameConstants.DeathReasons.SHOT_INNOCENT,
                    "a strike at the head kills, and the misfire kills the Apprentice: " + round.kills());
            checkWorn(mask);
            round.revive(victim);
            round.revive(attacker);
            round.hold(ItemStack.EMPTY);

            round.mode.setEnabled(false);
            round.aim(LEG_UP);
            mightyForce(round);
            check(round.kills().size() == 2 && round.kills().get(0).victim() == victim
                            && round.kills().get(1).victim() == attacker,
                    "with health mode off a strike at a leg kills and misfires: " + round.kills());
        } finally {
            round.game.setShootInnocentPunishment(policyBefore);
            round.restore();
        }
        context.complete();
    }

    // ---- The Rope / 绳索 ----

    /**
     * Each choke of a running strangle (the strangle's own hit-tick step, {@code RopeStrangleService.choke}) is 1.5 on
     * the head with no armour (a worn mask is not asked and not worn) and past every shield (the Guardian Angel's
     * shield is neither asked nor spent): 35 → 20 → 5 at ticks 20 and 40, and at tick 60 the third leaves the pool
     * lethal and the strangle's own finish kills, consuming the rope. On a hurt head the kill comes at the first hit
     * tick that leaves the pool lethal and the strangle is over (no later finish). A last choke an immunity voids ends
     * the strangle as a protected victim does: the rope is kept and cools down. A hit by another player on a strangler
     * interrupts the strangle, also one Stands Firm then voids (its kill hook runs after the interrupt's); one by nobody
     * does not.
     * 进行中勒杀的每次勒颈（勒杀自身的受击刻步骤 {@code RopeStrangleService.choke}）对头部造成 1.5，不经护甲（戴着的面罩不被
     * 询问，也不损耗），越过所有护盾（守护天使护盾既不被询问也不被消耗）：第 20、40 刻 35 → 20 → 5，第 60 刻第三次让血量池致死，
     * 由勒杀自身的收尾击杀并消耗绳索。头部受伤时，击杀发生在第一个让血量池致死的受击刻，勒杀就此结束（之后不再收尾）。最后一次勒颈
     * 被免疫判为无效时，勒杀像目标受保护时一样结束：绳索保留并进入冷却。其他玩家对勒杀者的一击会打断勒杀，随后被立场坚定判为无效的
     * 一击也是如此（其击杀钩子在打断之后执行）；无人负责的一击则不会。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRopeChokesTheHeadPastArmourAndShields(TestContext context) {
        Round round = new Round(context, "rope");
        Map<UUID, Object> byUser = sessions("BY_USER");
        Map<UUID, Object> byVictim = sessions("BY_VICTIM");
        Item rope = SparkDlcItems.rope();
        try {
            ServerPlayerEntity attacker = round.attacker;
            ServerPlayerEntity victim = round.victim;
            round.begin(true, WatheRoles.KILLER, WatheRoles.CIVILIAN);
            ItemStack mask = round.wearMask();
            victim.addStatusEffect(new StatusEffectInstance(GuardianAngelEffects.guardianShield(), 200));

            // A whole head: wounds at ticks 20 and 40, the strangle's finish kills at 60 and spends the rope.
            // 完好的头部：第 20 与 40 刻是伤势，第 60 刻由勒杀的收尾击杀并消耗绳索。
            round.hold(new ItemStack(rope));
            Object session = strangle(round, byUser, byVictim);
            check(!choke(session, attacker, victim, 20), "the first choke goes on strangling");
            checkPool(round.body, "one choke", 20, 85, 70, 60, 60, 65, 65, 20, 20);
            check(!choke(session, attacker, victim, 40), "the second choke goes on strangling");
            checkPool(round.body, "two chokes", 5, 85, 70, 60, 60, 65, 65, 20, 20);
            check(mask.getDamage() == 0, "no choke asked the mask");
            check(victim.hasStatusEffect(GuardianAngelEffects.guardianShield()), "no choke spent the shield");
            check(round.kills().isEmpty() && byUser.containsKey(attacker.getUuid()),
                    "no kill and no end before the pool is lethal");
            check(choke(session, attacker, victim, 60), "the third choke ends the strangle");
            round.checkKilledBy(attacker, SparkDlcDeathReasons.STRANGLED, "three chokes");
            check(round.kills().size() == 1, "one kill: " + round.kills());
            check(attacker.getMainHandStack().isEmpty(), "the kill consumed the rope");
            check(!byUser.containsKey(attacker.getUuid()) && !byVictim.containsKey(victim.getUuid()),
                    "the strangle is over");
            round.revive(victim);
            victim.removeStatusEffect(GuardianAngelEffects.guardianShield());

            // A hurt head (15): the first choke leaves the pool lethal and kills at tick 20; nothing is left to finish.
            // 受伤的头部（15）：第一次勒颈就让血量池致死，在第 20 刻击杀；之后没有可收尾的勒杀。
            round.hold(new ItemStack(rope));
            round.body.setHealth(BodyPart.HEAD, 15);
            session = strangle(round, byUser, byVictim);
            check(choke(session, attacker, victim, 20), "a choke that leaves the pool lethal ends the strangle");
            round.checkKilledBy(attacker, SparkDlcDeathReasons.STRANGLED, "one choke on a hurt head");
            check(round.kills().size() == 1, "killed at tick 20, once: " + round.kills());
            check(attacker.getMainHandStack().isEmpty(), "that kill consumed the rope too");
            check(!byUser.containsKey(attacker.getUuid()), "no strangle is left for a later finish");
            round.revive(victim);

            // From here both are civilians, so Stands Firm refuses a hit of either on the other.
            // 此后双方都是平民，因此立场坚定会拒绝两人之间的受击。
            round.game.addRole(attacker, WatheRoles.CIVILIAN);
            TraitPlayerComponent victimTraits = TraitPlayerComponent.KEY.get(victim);
            TraitPlayerComponent attackerTraits = TraitPlayerComponent.KEY.get(attacker);

            // A last choke Stands Firm voids: the victim lives, the rope is kept and cools down.
            // 被立场坚定判为无效的最后一次勒颈：目标存活，绳索保留并进入冷却。
            round.hold(new ItemStack(rope));
            attacker.getItemCooldownManager().remove(rope);
            victimTraits.setActiveTraits(List.of(StandsFirmTrait.ID), TraitAssignmentReason.INTERNAL);
            session = strangle(round, byUser, byVictim);
            check(choke(session, attacker, victim, 60), "the last choke ends the strangle");
            checkPool(round.body, "a voided last choke", WHOLE);
            check(round.kills().isEmpty() && !round.game.isPlayerDead(victim.getUuid()), "nobody died");
            check(attacker.getMainHandStack().isOf(rope) && attacker.getMainHandStack().getCount() == 1,
                    "the rope is kept");
            check(attacker.getItemCooldownManager().isCoolingDown(rope), "and cools down");
            check(!byUser.containsKey(attacker.getUuid()) && !byVictim.containsKey(victim.getUuid()),
                    "the strangle is over");
            victimTraits.clearActiveTraits(TraitRemovalReason.INTERNAL);

            // Hits on the strangler. / 落在勒杀者身上的受击。
            strangle(round, byUser, byVictim);
            BodyHit byNobody = BodyHit.of(attacker, attacker.getDamageSources().generic(), null,
                    GameConstants.DeathReasons.VANILLA_DEATH).on(EnumSet.of(BodyPart.CHEST), 0.1F)
                    .withoutWeapon().build();
            BodyDamageService.land(byNobody);
            check(byUser.containsKey(attacker.getUuid()), "a hit nobody answers for interrupts nothing");
            attackerTraits.setActiveTraits(List.of(StandsFirmTrait.ID), TraitAssignmentReason.INTERNAL);
            BodyHit refused = BodyHit.of(attacker, attacker.getDamageSources().playerAttack(victim), victim,
                    GameConstants.DeathReasons.KNIFE).on(EnumSet.of(BodyPart.CHEST), 0.1F).build();
            check(BodyDamageService.land(refused) == AttackOutcome.VOIDED, "Stands Firm voids the hit");
            check(!byUser.containsKey(attacker.getUuid()) && !byVictim.containsKey(victim.getUuid()),
                    "a hit Stands Firm voids still interrupts the strangle");
            attackerTraits.clearActiveTraits(TraitRemovalReason.INTERNAL);
            strangle(round, byUser, byVictim);
            BodyHit byVictimHit = BodyHit.of(attacker, attacker.getDamageSources().playerAttack(victim), victim,
                    GameConstants.DeathReasons.KNIFE).on(EnumSet.of(BodyPart.CHEST), 0.1F).build();
            check(BodyDamageService.land(byVictimHit) == AttackOutcome.WOUNDED, "the hit on the strangler wounds");
            check(!byUser.containsKey(attacker.getUuid()) && !byVictim.containsKey(victim.getUuid()),
                    "and interrupts the strangle");
        } finally {
            TraitPlayerComponent.KEY.get(round.attacker).clearActiveTraits(TraitRemovalReason.INTERNAL);
            TraitPlayerComponent.KEY.get(round.victim).clearActiveTraits(TraitRemovalReason.INTERNAL);
            round.attacker.getItemCooldownManager().remove(rope);
            byUser.remove(round.attacker.getUuid());
            byVictim.remove(round.victim.getUuid());
            round.restore();
        }
        context.complete();
    }

    // ---- Weapon drivers / 武器驱动 ----

    private static void tomahawk(Round round) {
        charge(round.attacker);
        check(attackCallback(UndercoverTomahawkService.class, round) == ActionResult.SUCCESS,
                "the tomahawk swing is accepted");
    }

    private static void peachwood(Round round) {
        charge(round.attacker);
        check(attackCallback(SpecterPeachwoodService.class, round) == ActionResult.SUCCESS,
                "the Peachwood hit is accepted");
    }

    private static void lightsaber(Round round) {
        charge(round.attacker);
        check(attackCallback(SaviorLightsaberCombatService.class, round, "onSwordAttack") == ActionResult.SUCCESS,
                "the lightsaber strike is accepted");
    }

    /** Opens the Apprentice's window and strikes bare-handed. / 打开预备魔女的窗口并空手出拳。 */
    private static void mightyForce(Round round) {
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(round.attacker);
        witch.setActiveSkill(MightyForceAbility.ID);
        witch.beginMightyForceWindow(MightyForceAbility.WINDOW_TICKS);
        check(MightyForceCombatService.tryHandleAttack(round.attacker, round.world, Hand.MAIN_HAND, round.victim)
                == ActionResult.SUCCESS, "the Mighty Force strike is accepted");
        check(!witch.hasActiveMightyForce(), "the strike spent the window");
    }

    private static ActionResult attackCallback(Class<?> owner, Round round) {
        return attackCallback(owner, round, "onAttack");
    }

    /**
     * The weapon's own {@code AttackEntityCallback} listener, alone (the other listeners of the event are not asked).
     * 武器自身的 {@code AttackEntityCallback} 监听，单独调用（不询问该事件的其他监听）。
     */
    private static ActionResult attackCallback(Class<?> owner, Round round, String name) {
        try {
            Method method = owner.getDeclaredMethod(name, PlayerEntity.class, World.class, Hand.class, Entity.class,
                    EntityHitResult.class);
            method.setAccessible(true);
            return (ActionResult) method.invoke(null, round.attacker, round.world, Hand.MAIN_HAND, round.victim, null);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot call " + owner.getSimpleName() + "#" + name + ": " + failure);
        }
    }

    private static Role magician() {
        return WatheRoles.ROLES.stream().filter(role -> SparkDlcRoles.MAGICIAN_ID.equals(role.identifier()))
                .findFirst().orElseThrow(() -> new GameTestException("the Magician role is registered"));
    }

    private static long batHits(MagicianPlayerComponent magician) {
        return magician.actions().stream()
                .filter(action -> action.type() == MagicianRecordedAction.Type.BAT_HIT).count();
    }

    private static Role undercover() {
        return WatheRoles.ROLES.stream().filter(role -> UndercoverRoleRules.UNDERCOVER_ID.equals(role.identifier()))
                .findFirst().orElseThrow(() -> new GameTestException("the Undercover role is registered"));
    }

    // ---- Helpers / 辅助 ----

    /**
     * A hit of {@code amount} on one leg of a whole pool: that leg is emptied (every amount here exceeds it), the
     * other parts share the overflow, nothing is lethal and nobody died.
     * 一次落在完好血量池一条腿上的 {@code amount} 受击：该腿清空（这里的每个数值都超过它），其余部位分担溢出，没有任何部位致死，
     * 也无人死亡。
     */
    private static void checkLegHit(Round round, float amount, String what) {
        BodyHealthComponent body = round.body;
        int left = body.health(BodyPart.LEFT_LEG);
        int right = body.health(BodyPart.RIGHT_LEG);
        check((left == 0) != (right == 0), what + ": one leg is emptied: " + Arrays.toString(pool(body)));
        int total = 0;
        int whole = 0;
        for (BodyPart part : BodyPart.values()) {
            total += body.health(part);
            whole += part.maxHealth();
        }
        check(whole - total == Math.round(amount * 10), what + ": the pool lost " + (whole - total) + " for "
                + amount);
        check(!body.isLethal() && GameFunctions.isPlayerPlayingAndAlive(round.victim) && round.kills().isEmpty(),
                what + ": a wound, nobody died");
    }

    /**
     * The mask over the head was asked about the hit and worn by it; a big enough hit breaks it.
     * 头部的面罩被问及这一击并因此损耗；足够大的一击会把它打碎。
     */
    private static void checkWorn(ItemStack mask) {
        check(mask.isEmpty() || mask.getDamage() > 0, "the mask over the head was worn: " + mask.getDamage());
    }

    private static void charge(ServerPlayerEntity player) {
        try {
            Field ticks = LivingEntity.class.getDeclaredField("lastAttackedTicks");
            ticks.setAccessible(true);
            ticks.setInt(player, 100);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot charge the attack of the test player: " + failure);
        }
        check(player.getAttackCooldownProgress(0.0F) >= 1.0F, "the attack is fully charged");
    }

    @SuppressWarnings("unchecked")
    private static List<Scheduler.ScheduledTask> scheduledTasks() {
        try {
            Field tasks = Scheduler.class.getDeclaredField("TASKS");
            tasks.setAccessible(true);
            return (List<Scheduler.ScheduledTask>) tasks.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read Wathe's scheduler: " + failure);
        }
    }

    /**
     * How many lightsaber punishments were scheduled since {@code before}; they are taken off the scheduler, so none
     * ever runs. / 自 {@code before} 以来安排了多少次光剑惩罚；它们会从调度器中移除，因此永远不会执行。
     */
    private static int punishmentsScheduled(List<Scheduler.ScheduledTask> tasks, List<Scheduler.ScheduledTask> before) {
        int count = 0;
        try {
            Field action = Scheduler.ScheduledTask.class.getDeclaredField("action");
            action.setAccessible(true);
            for (Scheduler.ScheduledTask task : List.copyOf(tasks)) {
                if (before.contains(task)) {
                    continue;
                }
                if (action.get(task).getClass().getName().startsWith(SaviorLightsaberCombatService.class.getName())) {
                    count++;
                    tasks.remove(task);
                }
            }
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read a scheduled task: " + failure);
        }
        return count;
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, Object> sessions(String name) {
        try {
            Field field = RopeStrangleService.class.getDeclaredField(name);
            field.setAccessible(true);
            return (Map<UUID, Object>) field.get(null);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot read the Rope's sessions: " + failure);
        }
    }

    /** A Rope session of {@code user} on {@code victim} started now. / {@code user} 对 {@code victim} 此刻开始的绳索会话。 */
    private static Object session(ServerPlayerEntity user, ServerPlayerEntity victim, ServerWorld world) {
        try {
            Class<?> anchorType = Class.forName(RopeStrangleService.class.getName() + "$Anchor");
            Constructor<?> anchor = anchorType.getDeclaredConstructor(ServerPlayerEntity.class, boolean.class);
            anchor.setAccessible(true);
            Class<?> sessionType = Class.forName(RopeStrangleService.class.getName() + "$Session");
            Constructor<?> session = sessionType.getDeclaredConstructor(UUID.class, UUID.class, ServerWorld.class,
                    int.class, anchorType, anchorType);
            session.setAccessible(true);
            return session.newInstance(user.getUuid(), victim.getUuid(), world, world.getServer().getTicks(),
                    anchor.newInstance(user, true), anchor.newInstance(victim, false));
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot build a Rope session: " + failure);
        }
    }

    /**
     * A strangle of the round's attacker on its victim started now and registered, as {@code RopeStrangleService.start}
     * leaves it, with nobody joined. / 回合攻击者对其受害者此刻开始并已登记的勒杀，与 {@code RopeStrangleService.start} 留下的
     * 一致，无人加入服务器。
     */
    private static Object strangle(Round round, Map<UUID, Object> byUser, Map<UUID, Object> byVictim) {
        Object session = session(round.attacker, round.victim, round.world);
        byUser.put(round.attacker.getUuid(), session);
        byVictim.put(round.victim.getUuid(), session);
        return session;
    }

    /**
     * The strangle's own choke at hit tick {@code elapsed} ({@code RopeStrangleService.choke}, what its tick step runs
     * on the pool once both players are resolved); whether the strangle ended there.
     * 勒杀自身在受击刻 {@code elapsed} 的勒颈（{@code RopeStrangleService.choke}，即双方玩家解析完成后其刻步骤在血量池上执行的
     * 内容）；返回勒杀是否在此结束。
     */
    private static boolean choke(Object session, ServerPlayerEntity user, ServerPlayerEntity victim, int elapsed) {
        try {
            Method choke = RopeStrangleService.class.getDeclaredMethod("choke", session.getClass(),
                    ServerPlayerEntity.class, ServerPlayerEntity.class, int.class);
            choke.setAccessible(true);
            return (boolean) choke.invoke(null, session, user, victim, elapsed);
        } catch (java.lang.reflect.InvocationTargetException failure) {
            throw new GameTestException("the choke failed: " + failure.getCause());
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot run the Rope's choke: " + failure);
        }
    }

    private static int whiskeyLayers(ServerPlayerEntity player) {
        StatusEffectInstance whiskey = player.getStatusEffect(ModEffects.WHISKEY_SHIELD);
        return whiskey == null ? 0 : whiskey.getAmplifier() + 1;
    }

    /** The Democracy Shield in the main hand, raised long enough to block, with a full bar. / 主手的民主盾牌，举起足够久可格挡，体力满。 */
    private static void raiseShield(ServerPlayerEntity player) {
        if (player.isUsingItem()) {
            player.clearActiveItem();
        }
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, new ItemStack(SparkDlcItems.democracyShield()));
        player.setCurrentHand(Hand.MAIN_HAND);
        try {
            Field left = LivingEntity.class.getDeclaredField("itemUseTimeLeft");
            left.setAccessible(true);
            left.setInt(player, player.getActiveItem().getMaxUseTime(player) - 10);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot age the item use of the test player: " + failure);
        }
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(player);
        stamina.setMaxSprintTime(200);
        stamina.setSprintingTicks(200.0F);
        stamina.setExhausted(false);
    }

    private static void lowerShield(ServerPlayerEntity player) {
        player.clearActiveItem();
        player.getInventory().setStack(0, ItemStack.EMPTY);
        PlayerStaminaComponent.KEY.get(player).reset();
    }

    // ---- Harness (see ShieldHitGameTest) / 测试支架（见 ShieldHitGameTest） ----

    private record Kill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier reason) {
    }

    /**
     * A faked running round around a fresh attacker and a fresh victim, recording every committed death. Nothing global
     * is touched before {@link #begin}; {@link #restore} puts back the round status, the roles, profiles and deaths of
     * both players, the psycho counter, the health-mode switch, the round clock and the bodies.
     * 围绕一名新建攻击者与一名新建受害者伪造的进行中对局，记录每一次落定的死亡。在 {@link #begin} 之前不触碰任何全局状态；
     * {@link #restore} 会恢复对局状态、两名玩家的身份、档案与死亡记录、狂暴计数、血量模式开关、对局时钟与尸体。
     */
    private static final class Round {
        final ServerWorld world;
        final GameWorldComponent game;
        final HealthModeComponent mode;
        final ServerPlayerEntity attacker;
        final ServerPlayerEntity victim;
        final BodyHealthComponent body;
        final Vec3d feet;
        private final GameTimeComponent clock;
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;
        private final int psychosBefore;

        Round(TestContext context, String name) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            psychosBefore = game.getPsychosActive();
            attacker = newPlayer(context, name + "_attacker");
            victim = newPlayer(context, name + "_victim");
            feet = stand(context, victim);
            body = BodyHealthComponent.KEY.get(victim);
            attacker.getInventory().selectedSlot = 0;
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            startRecording();
        }

        void begin(boolean healthMode, Role attackerRole, Role victimRole) {
            mode.setEnabled(healthMode);
            game.addRole(attacker, attackerRole);
            game.addRole(victim, victimRole);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            check(game.isRunning() && GameFunctions.isPlayerPlayingAndAlive(attacker)
                    && GameFunctions.isPlayerPlayingAndAlive(victim), "the faked round counts both players as alive");
        }

        void reassign(ServerPlayerEntity player, Role role) {
            game.addRole(player, role);
            RoleAssigned.EVENT.invoker().assignRole(player, role);
        }

        void hold(ItemStack stack) {
            attacker.getInventory().setStack(0, stack);
            check(ItemStack.areEqual(attacker.getMainHandStack(), stack), "the attacker holds " + stack);
        }

        /** Puts the attacker's eyes in front of the victim, looking at {@code targetUp} above its soles. / 把攻击者的眼睛放在受害者前方，看向其脚底之上 {@code targetUp} 处。 */
        void aim(double targetUp) {
            double eyeUp = 28 * PX;
            Vec3d eyes = new Vec3d(feet.x - STRIKE_DISTANCE, feet.y + eyeUp, feet.z + 2 * PX);
            attacker.setPosition(eyes.x, eyes.y - attacker.getStandingEyeHeight(), eyes.z);
            attacker.setYaw(STRIKER_YAW);
            attacker.setHeadYaw(STRIKER_YAW);
            // A positive pitch looks down. / 俯仰角为正表示向下看。
            attacker.setPitch((float) Math.toDegrees(Math.atan2(eyeUp - targetUp, STRIKE_DISTANCE)));
        }

        /** A CQCM mask on the victim's head: a body-armour piece over the head. / 受害者头上的 CQCM 面罩：头部的部位护甲。 */
        ItemStack wearMask() {
            ItemStack mask = new ItemStack(SparkDlcItems.cqcmMask());
            victim.equipStack(EquipmentSlot.HEAD, mask);
            check(victim.getEquippedStack(EquipmentSlot.HEAD) == mask && mask.getDamage() == 0, "the mask is worn");
            return mask;
        }

        List<Kill> kills() {
            return KILLS;
        }

        /** The victim died once, by {@code killer} for {@code reason} (the very object). / 受害者死亡一次，凶手为 {@code killer}、死因为 {@code reason}（同一对象）。 */
        void checkKilledBy(ServerPlayerEntity killer, Identifier reason, String what) {
            check(game.isPlayerDead(victim.getUuid()), what + ": the victim is dead");
            check(!KILLS.isEmpty() && KILLS.get(0).victim() == victim && KILLS.get(0).killer() == killer
                            && KILLS.get(0).reason() == reason,
                    what + ": killed by " + killer.getName().getString() + " with " + reason + ": " + KILLS);
        }

        /** Brings a dead player back into the round, whole and where it stood. / 让死亡的玩家回到对局，状态完整并站回原位。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            bodiesOf(player).forEach(Entity::discard);
            player.changeGameMode(GameMode.SURVIVAL);
            if (player == victim) {
                player.setPosition(feet);
                player.setYaw(VICTIM_YAW);
                player.setHeadYaw(VICTIM_YAW);
                player.bodyYaw = VICTIM_YAW;
            }
            player.setVelocity(Vec3d.ZERO);
            BodyHealthComponent.KEY.get(player).restoreAll();
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the revived player is alive");
            KILLS.clear();
        }

        List<PlayerBodyEntity> bodiesOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            return world.getEntitiesByClass(PlayerBodyEntity.class, new Box(feet, feet).expand(16.0),
                    corpse -> uuid.equals(corpse.getPlayerUuid()));
        }

        void restore() {
            stopRecording();
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            for (ServerPlayerEntity player : List.of(attacker, victim)) {
                game.getRoles().remove(player.getUuid());
                game.getGameProfiles().remove(player.getUuid());
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
                bodiesOf(player).forEach(Entity::discard);
            }
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
        }
    }

    /**
     * Records every death Wathe commits while a {@link Round} is open. The listener is registered once and stays; it
     * does nothing outside a round of this class.
     * 在 {@link Round} 打开期间记录 Wathe 落定的每一次死亡。监听器只注册一次并一直保留；在本类的对局之外不做任何事。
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

    /** See {@code BodyDamageGameTest#newPlayer}. / 见 {@code BodyDamageGameTest#newPlayer}。 */
    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-melee-body-" + name).getBytes(StandardCharsets.UTF_8));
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

        /** Where a test that asks what a player was sent collects it; nothing otherwise. / 需要查看玩家收到了什么的测试在此收集；否则不收集。 */
        static @Nullable List<Packet<?>> heard;

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
            if (heard != null) {
                heard.add(packet);
            }
        }
    }

    /**
     * Stands the player in the test structure, facing west, far enough inside it that an attacker two blocks to the
     * west still stands in its air (the tomahawk asks for a clear line of sight).
     * 让玩家站在测试结构中，面朝西；位置足够靠内，使西侧两格处的攻击者仍处于结构内的空气中（战术斧要求视线畅通）。
     */
    private static Vec3d stand(TestContext context, ServerPlayerEntity player) {
        Vec3d feet = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
        player.setPosition(feet);
        player.setYaw(VICTIM_YAW);
        player.setHeadYaw(VICTIM_YAW);
        player.bodyYaw = VICTIM_YAW;
        player.setPitch(0.0F);
        return feet;
    }

    private static int[] pool(BodyHealthComponent body) {
        int[] actual = new int[BodyPart.values().length];
        for (BodyPart part : BodyPart.values()) {
            actual[part.ordinal()] = body.health(part);
        }
        return actual;
    }

    private static void checkPool(BodyHealthComponent body, String what, int... expected) {
        int[] actual = pool(body);
        check(Arrays.equals(actual, expected), what + ": expected " + Arrays.toString(expected) + " but was "
                + Arrays.toString(actual));
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
