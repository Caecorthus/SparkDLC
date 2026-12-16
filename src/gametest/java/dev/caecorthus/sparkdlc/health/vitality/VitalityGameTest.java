package dev.caecorthus.sparkdlc.health.vitality;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.health.medical.MedicalCheck;
import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import dev.caecorthus.sparkdlc.health.medical.MedicalTreatments;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * The life that is one number behind a recovering shield ({@link VitalityService}) in the pool's landing
 * ({@link BodyDamageService#land}, step 4b) and at the medical items, on a server player that never joins, as in
 * {@code WardGameTest}; the shield's recovery is driven by the component's own tick.
 * 挡在可恢复护盾之后的单一生命（{@link VitalityService}）在血量池落点（{@link BodyDamageService#land} 第 4b 步）与医疗物品处的表现；
 * 与 {@code WardGameTest} 一样使用从未加入的服务端玩家；护盾恢复由组件自身的 tick 驱动。
 */
public final class VitalityGameTest implements FabricGameTest {
    private static final Set<BodyPart> CHEST = EnumSet.of(BodyPart.CHEST);

    /** The shield takes a hit first and the HP the rest; no part is touched. / 护盾先承受受击，其余由血量承受；不触碰任何部位。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShieldTakesAHitFirstAndThePartsStayWhole(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "shield");
        VitalityService.start(player, 300, 200);
        check(hit(player, 150) == AttackOutcome.WOUNDED, "a hit the shield took whole is a wound");
        checkLife(player, 300, 50, "150 of the shield");
        check(hit(player, 120) == AttackOutcome.WOUNDED, "the rest of a hit wounds");
        checkLife(player, 230, 0, "50 of the shield, then 70 HP");
        checkWhole(player);
        context.complete();
    }

    /** Armour lessens nothing and is not worn by the hit. / 护甲不减免任何伤害，也不会被这一击损耗。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void armourDoesNothing(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "armour");
        player.equipStack(EquipmentSlot.CHEST, new ItemStack(SparkDlcItems.bodyguardVest()));
        VitalityService.start(player, 300, 0);
        // 5 vanilla points are 50 body points. / 5 点原版伤害即 50 点部位伤害。
        BodyDamageService.damageThroughArmor(player, CHEST, 5.0F, player.getDamageSources().cactus(), null,
                GameConstants.DeathReasons.VANILLA_DEATH);
        checkLife(player, 250, 0, "all 50 points went through the vest");
        check(player.getEquippedStack(EquipmentSlot.CHEST).getDamage() == 0, "the vest is not worn");
        context.complete();
    }

    /** One point left is alive, none is the kill; the forecast agrees with the landing. / 剩一点仍存活，归零即击杀；预判与落点一致。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theLifeEndsExactlyAtZero(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "zero");
        VitalityService.start(player, 100, 50);
        check(!BodyDamageService.wouldBeLethal(chestHit(player, 149)), "149 of 150 points are not lethal");
        check(BodyDamageService.wouldBeLethal(chestHit(player, 150)), "150 of 150 points are");
        int[] kills = new int[1];
        check(BodyDamageService.land(chestHit(player, 149), () -> kills[0]++) == AttackOutcome.WOUNDED && kills[0] == 0,
                "one HP left is no kill");
        checkLife(player, 1, 0, "149 of 150 points");
        check(BodyDamageService.land(chestHit(player, 1), () -> kills[0]++) == AttackOutcome.LETHAL && kills[0] == 1,
                "the last HP is the kill, once");
        check(VitalityService.hpOf(player) == 0, "no HP is left");
        context.complete();
    }

    /**
     * A kill that leaves the player alive gives the HP from before the hit back, and not the shield.
     * 未能杀死玩家的击杀会还回受击前的血量，但不还护盾。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillTakenBackRestoresTheHpAndNotTheShield(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "taken-back");
        inHealthModeRound(player, () -> {
            VitalityService.start(player, 100, 50);
            check(BodyDamageService.land(chestHit(player, 70), () -> { }) == AttackOutcome.WOUNDED, "20 HP gone");
            VitalityComponent.KEY.get(player).recoverShield();
            check(BodyDamageService.land(chestHit(player, 400), () -> { }) == AttackOutcome.KILL_TAKEN_BACK,
                    "a kill that did nothing is taken back");
            checkLife(player, 80, 0, "the HP from before the hit, the shield spent");
            checkWhole(player);
        });
        context.complete();
    }

    /**
     * The shield starts to come back on the tick the delay ends and not before, a hit starts the delay again, and the
     * HP never comes back. / 护盾恰在延迟结束的那一 tick 开始恢复，不会更早；受击使延迟重新计时；血量永不恢复。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theShieldComesBackAfterTheDelayAndTheHpNever(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "recovery");
        VitalityService.start(player, 100, 200);
        hit(player, 230);
        pass(player, VitalityRules.SHIELD_DELAY_TICKS - 1);
        checkLife(player, 70, 0, "nothing comes back within the delay");
        pass(player, 1);
        int step = VitalityRules.shieldStep(200);
        checkLife(player, 70, step, "the first step");
        hit(player, step);
        pass(player, VitalityRules.SHIELD_DELAY_TICKS - 1);
        checkLife(player, 70, 0, "the hit started the delay again");
        pass(player, VitalityRules.SHIELD_REFILL_TICKS + 1);
        checkLife(player, 70, 200, "full again after the refill time, and no HP");
        context.complete();
    }

    /** Wathe's {@code ResetPlayer} puts the player back on the parts. / Wathe 的 {@code ResetPlayer} 使玩家恢复为九个部位。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aResetEndsIt(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "reset");
        VitalityService.start(player, 300, 200);
        ResetPlayer.EVENT.invoker().onReset(player);
        check(!VitalityService.active(player), "the reset ends the life");
        hit(player, 30);
        check(BodyHealthComponent.KEY.get(player).health(BodyPart.CHEST) == BodyPart.CHEST.maxHealth() - 30,
                "the next hit lands on the parts");
        context.complete();
    }

    /** A life never outlives its round in a player's save. / 生命绝不会在玩家存档中活得比对局更久。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aLifeIsNotSaved(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "saved");
        VitalityService.start(player, 300, 200);
        NbtCompound tag = new NbtCompound();
        VitalityComponent.KEY.get(player).writeToNbt(tag, context.getWorld().getRegistryManager());
        check(tag.isEmpty(), "nothing is written: " + tag);
        context.complete();
    }

    /**
     * Every medical item is refused and kept, the doses that treat no wound included; the same stimulant works again
     * once the life is the nine parts. / 每种医疗物品都会被拒绝且不消耗，不治疗伤势的药剂也包括在内；生命恢复为九个部位后，同一支
     * 兴奋剂又能使用。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void noMedicalItemWorksOnIt(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, "medical");
        inHealthModeRound(player, () -> {
            VitalityService.start(player, 300, 200);
            hit(player, 250);
            for (MedicalKind kind : MedicalKind.values()) {
                ItemStack stack = new ItemStack(SparkDlcItems.medicalItem(kind));
                player.setStackInHand(Hand.MAIN_HAND, stack);
                stack.use(player.getWorld(), player, Hand.MAIN_HAND);
                check(!player.isUsingItem(), kind + " starts no use in the hand");
                check(MedicalTreatments.apply(player, stack, kind, BodyPart.CHEST) == MedicalCheck.VITALITY,
                        kind + " is refused on the figure");
                check(stack.getCount() == 1 && stack.getDamage() == 0, kind + " is not spent");
            }
            check(player.getStatusEffects().isEmpty(), "no dose took effect");
            checkLife(player, 250, 0, "nothing healed");

            VitalityService.end(player);
            ItemStack stimulant = new ItemStack(SparkDlcItems.medicalItem(MedicalKind.STIMULANT));
            check(MedicalTreatments.apply(player, stimulant, MedicalKind.STIMULANT, null).ok(),
                    "a player of nine parts may take it");
        });
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    private static BodyHit chestHit(ServerPlayerEntity player, int points) {
        return BodyHit.of(player, player.getDamageSources().generic(), null, GameConstants.DeathReasons.VANILLA_DEATH)
                .unarmored(CHEST, points).build();
    }

    private static AttackOutcome hit(ServerPlayerEntity player, int points) {
        return BodyDamageService.land(chestHit(player, points));
    }

    private static void pass(ServerPlayerEntity player, int ticks) {
        for (int i = 0; i < ticks; i++) {
            VitalityComponent.KEY.get(player).recoverShield();
        }
    }

    /** Runs {@code body} with {@code player} alive in a faked running round in health mode. / 在伪造的、血量模式的进行中对局里执行。 */
    private static void inHealthModeRound(ServerPlayerEntity player, Runnable body) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        HealthModeComponent mode = HealthModeComponent.KEY.get(player.getServer().getScoreboard());
        GameWorldComponent.GameStatus statusBefore = game.getGameStatus();
        boolean modeBefore = mode.isEnabled();
        try {
            mode.setEnabled(true);
            game.addRole(player, WatheRoles.CIVILIAN);
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            body.run();
        } finally {
            game.setGameStatus(statusBefore);
            game.getRoles().remove(player.getUuid());
            game.getGameProfiles().remove(player.getUuid());
            mode.setEnabled(modeBefore);
        }
    }

    private static ServerPlayerEntity newPlayer(TestContext context, String name) {
        ServerWorld world = context.getWorld();
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-vitality-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new DeafNetworkHandler(player);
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

    private static void checkLife(ServerPlayerEntity player, int hp, int shield, String what) {
        VitalityComponent life = VitalityComponent.KEY.get(player);
        check(life.hp() == hp && life.shield() == shield, what + ": expected " + hp + " HP and a shield of " + shield
                + " but was " + life.hp() + " and " + life.shield());
    }

    private static void checkWhole(ServerPlayerEntity player) {
        BodyHealthComponent body = BodyHealthComponent.KEY.get(player);
        check(body.totalHealth() == body.totalMaxHealth(), "the nine parts stay whole: " + body.totalHealth());
    }

    private static void check(boolean condition, String what) {
        if (!condition) {
            throw new GameTestException(what);
        }
    }
}
