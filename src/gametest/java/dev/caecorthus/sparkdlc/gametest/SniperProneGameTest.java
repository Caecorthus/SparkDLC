package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStatusComponent;
import dev.caecorthus.sparkdlc.role.jiahao.sniper.SniperComponent;
import dev.caecorthus.sparkdlc.role.jiahao.sniper.SniperProneService;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import org.agmas.noellesroles.silencer.SilencedPlayerComponent;

import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.check;

/**
 * The Sniper's prone skill (owner 2026-12-16): the skill key lies a Sniper down and stands them up with no cooldown,
 * nobody else's request does anything, a stun or a silence only refuses the key, a Sniper with no room to rise stays
 * prone, prone ends with the role and the life, and a kill made prone makes the Sniper glow for 3 s while a kill made
 * standing does not.
 * 狙击手的趴下技能（所有者 2026-12-16）：技能键让狙击手趴下与站起且没有冷却，其他人的请求没有任何效果，眩晕或沉默只拒绝按键，
 * 没有空间起身的狙击手保持趴下，趴下随职业与生命结束，趴着击杀会让狙击手发光 3 秒，站着击杀则不会。
 */
public final class SniperProneGameTest implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theSkillKeyLiesASniperDownAndStandsThemUp(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "snp", false)) {
            ServerPlayerEntity sniper = stage.join("sniper", SparkDlcRoles.sniper(), 1.5, 1.5, 0.0F, null);

            SniperProneService.tryToggle(sniper);
            check(prone(sniper) && sniper.getPose() == EntityPose.SWIMMING,
                    "the first press lies the Sniper down in the crawl pose: " + sniper.getPose());
            sniper.playerTick();
            check(sniper.getPose() == EntityPose.SWIMMING, "and the pose is held on the next tick: " + sniper.getPose());

            SniperProneService.tryToggle(sniper);
            sniper.playerTick();
            check(!prone(sniper) && sniper.getPose() == EntityPose.STANDING,
                    "the second press stands the Sniper up: " + sniper.getPose());

            SniperProneService.tryToggle(sniper);
            check(prone(sniper), "a third press at once lies the Sniper down again: there is no cooldown");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyAFreeSniperMayUseTheKey(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "snr", false)) {
            ServerPlayerEntity sniper = stage.join("sniper", SparkDlcRoles.sniper(), 1.5, 1.5, 0.0F, null);
            ServerPlayerEntity civilian = stage.join("civ", WatheRoles.CIVILIAN, 4.5, 1.5, 0.0F, null);

            SniperProneService.tryToggle(civilian);
            check(!prone(civilian) && civilian.getPose() == EntityPose.STANDING,
                    "a player of another role is refused: " + civilian.getPose());

            SniperProneService.tryToggle(sniper);
            ControlExpertStatusComponent.KEY.get(sniper).stun(20);
            SniperProneService.tryToggle(sniper);
            check(prone(sniper), "a stun refuses the key and leaves a prone Sniper down");
            ControlExpertStatusComponent.KEY.get(sniper).clear();

            SilencedPlayerComponent.KEY.get(sniper).applySilence(civilian.getUuid());
            SniperProneService.tryToggle(sniper);
            check(prone(sniper), "a silence refuses the key too, although the Sniper is no killer");
            SilencedPlayerComponent.KEY.get(sniper).reset();
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aProneSniperWithNoRoomToRiseStaysProne(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "snl", false)) {
            ServerPlayerEntity sniper = stage.join("sniper", SparkDlcRoles.sniper(), 1.5, 1.5, 0.0F, null);
            SniperProneService.tryToggle(sniper);
            BlockPos overhead = sniper.getBlockPos().up();
            BlockState before = stage.world.getBlockState(overhead);
            stage.world.setBlockState(overhead, Blocks.STONE.getDefaultState());
            try {
                SniperProneService.tryToggle(sniper);
                check(prone(sniper), "in a one-block gap the key leaves the Sniper prone, as the crawl pose stays");
            } finally {
                stage.world.setBlockState(overhead, before);
            }
            SniperProneService.tryToggle(sniper);
            check(!prone(sniper), "with room to rise again the key stands the Sniper up");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void proneEndsWithTheRoleAndTheLife(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "sne", false)) {
            ServerPlayerEntity turned = stage.join("turned", SparkDlcRoles.sniper(), 1.5, 1.5, 0.0F, null);
            ServerPlayerEntity shot = stage.join("shot", SparkDlcRoles.sniper(), 4.5, 1.5, 0.0F, null);
            ServerPlayerEntity killer = stage.join("killer", WatheRoles.KILLER, 4.5, 4.5, 0.0F, null);
            SniperProneService.tryToggle(turned);
            SniperProneService.tryToggle(shot);
            check(prone(turned) && prone(shot), "both Snipers lie prone");

            stage.game.addRole(turned, WatheRoles.KILLER);
            RoleAssigned.EVENT.invoker().assignRole(turned, WatheRoles.KILLER);
            check(!prone(turned), "a role assignment stands the player up");

            GameFunctions.killPlayer(shot, true, killer, GameConstants.DeathReasons.KNIFE);
            check(stage.game.isPlayerDead(shot.getUuid()) && !prone(shot), "a dead Sniper is no longer prone");
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillMadeProneMakesTheSniperGlowForThreeSeconds(TestContext context) {
        try (JotaroTestStage stage = new JotaroTestStage(context, "snk", false)) {
            ServerPlayerEntity sniper = stage.join("sniper", SparkDlcRoles.sniper(), 1.5, 1.5, 0.0F, null);
            ServerPlayerEntity first = stage.join("first", WatheRoles.CIVILIAN, 4.5, 1.5, 0.0F, null);
            ServerPlayerEntity second = stage.join("second", WatheRoles.CIVILIAN, 4.5, 4.5, 0.0F, null);

            GameFunctions.killPlayer(first, true, sniper, GameConstants.DeathReasons.KNIFE);
            check(stage.game.isPlayerDead(first.getUuid()) && !sniper.hasStatusEffect(StatusEffects.GLOWING),
                    "a kill made standing does not give the Sniper away");

            SniperProneService.tryToggle(sniper);
            GameFunctions.killPlayer(second, true, sniper, GameConstants.DeathReasons.KNIFE);
            StatusEffectInstance glow = sniper.getStatusEffect(StatusEffects.GLOWING);
            check(stage.game.isPlayerDead(second.getUuid()) && glow != null && glow.getDuration() == 3 * 20,
                    "a kill made prone, with any weapon, makes the Sniper glow for 3 s: " + glow);
            check(prone(sniper), "and the Sniper stays prone");
        }
        context.complete();
    }

    private static boolean prone(ServerPlayerEntity player) {
        return SniperComponent.KEY.get(player).isProne();
    }
}
