package dev.caecorthus.sparkdlc.gametest;

import dev.caecorthus.sparkdlc.attack.api.DeathCause;
import dev.caecorthus.sparkdlc.role.killer.assassin.AssassinGuessRules;
import dev.caecorthus.sparkdlc.role.killer.assassin.AssassinMisfireComponent;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.assassin.AssassinPlayerComponent;
import org.agmas.noellesroles.packet.AssassinGuessRoleC2SPacket;

import static dev.caecorthus.sparkdlc.gametest.JotaroTestStage.check;

/**
 * An Assassin may assassinate another Assassin (owner 2026-12-14: "刺客现在可以刺杀刺客"), through NoellesRoles' own guess
 * receiver with every mixin of the mod on it, in both damage modes: naming the role kills the other Assassin and spends
 * one guess with the short cooldown of a correct guess; a wrong role is a miss like any other (the first one of the
 * round forgiven, the next one the misfire that kills the guesser). Before the change NoellesRoles dropped every guess
 * at an Assassin before it cost anything.
 * 刺客可以刺杀其他刺客（所有者 2026-12-14），走 NoellesRoles 自己的猜测收包函数及本模组挂在其上的全部 mixin，两种伤害模式都测：
 * 报出“刺客”会杀死对方并消耗一次次数，冷却为猜对后的短冷却；报错身份与其他猜错一样（本局第一次被宽恕，下一次反噬杀死猜测者）。
 * 改动之前，NoellesRoles 会在产生任何消耗之前丢弃所有针对刺客的猜测。
 */
public final class AssassinGuessGameTest implements FabricGameTest {
    private static final boolean[] MODES = {false, true};

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void namingAnAssassinKillsThem(TestContext context) {
        for (boolean pool : MODES) {
            String mode = pool ? " (health mode)" : " (classic mode)";
            try (JotaroTestStage stage = new JotaroTestStage(context, pool ? "agh" : "agc", pool)) {
                ServerPlayerEntity hunter = stage.join("hunter", Noellesroles.ASSASSIN, 1.5, 1.5, 0.0F, null);
                ServerPlayerEntity prey = stage.join("prey", Noellesroles.ASSASSIN, 4.5, 1.5, 0.0F, null);
                stage.join("civ", WatheRoles.CIVILIAN, 1.5, 4.5, 0.0F, null);
                AssassinPlayerComponent guesses = ready(hunter);
                ready(prey);
                int before = guesses.getGuessesRemaining();

                guess(hunter, prey, Noellesroles.ASSASSIN.identifier());

                DeathCause cause = DeathCause.last(prey);
                check(stage.game.isPlayerDead(prey.getUuid()) && GameFunctions.isPlayerPlayingAndAlive(hunter),
                        "the named Assassin dies and the guesser lives" + mode);
                check(cause != null && Noellesroles.DEATH_REASON_ASSASSINATED.equals(cause.rawReason())
                                && cause.attacker() == hunter,
                        "the death is an assassination by the guesser" + mode + ": " + cause);
                check(guesses.getGuessesRemaining() == before - 1
                                && guesses.getCooldownTicks() == AssassinGuessRules.CORRECT_GUESS_COOLDOWN_TICKS
                                && AssassinMisfireComponent.KEY.get(hunter).hasFreeMiss(),
                        "a correct guess: one guess spent, the short cooldown, the free miss kept" + mode + ": "
                                + guesses.getGuessesRemaining() + "/" + before + ", " + guesses.getCooldownTicks());
            }
        }
        context.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWrongRoleForAnAssassinIsAMiss(TestContext context) {
        for (boolean pool : MODES) {
            String mode = pool ? " (health mode)" : " (classic mode)";
            try (JotaroTestStage stage = new JotaroTestStage(context, pool ? "awh" : "awc", pool)) {
                ServerPlayerEntity hunter = stage.join("hunter", Noellesroles.ASSASSIN, 1.5, 1.5, 0.0F, null);
                ServerPlayerEntity prey = stage.join("prey", Noellesroles.ASSASSIN, 4.5, 1.5, 0.0F, null);
                stage.join("civ", WatheRoles.CIVILIAN, 1.5, 4.5, 0.0F, null);
                AssassinPlayerComponent guesses = ready(hunter);
                ready(prey);
                int before = guesses.getGuessesRemaining();

                guess(hunter, prey, WatheRoles.CIVILIAN.identifier());
                check(GameFunctions.isPlayerPlayingAndAlive(prey) && GameFunctions.isPlayerPlayingAndAlive(hunter),
                        "the first miss of the round is forgiven: nobody dies" + mode);
                check(guesses.getGuessesRemaining() == before - 1
                                && guesses.getCooldownTicks() == AssassinPlayerComponent.COOLDOWN_TICKS
                                && !AssassinMisfireComponent.KEY.get(hunter).hasFreeMiss(),
                        "the forgiven miss spends a guess, the full cooldown and the free miss" + mode + ": "
                                + guesses.getGuessesRemaining() + "/" + before + ", " + guesses.getCooldownTicks());

                guesses.setCooldown(0);
                guess(hunter, prey, WatheRoles.CIVILIAN.identifier());
                DeathCause cause = DeathCause.last(hunter);
                check(stage.game.isPlayerDead(hunter.getUuid()) && GameFunctions.isPlayerPlayingAndAlive(prey),
                        "the next miss kills the guesser, not the Assassin it named" + mode + ": guesser dead "
                                + stage.game.isPlayerDead(hunter.getUuid()) + ", named Assassin alive "
                                + GameFunctions.isPlayerPlayingAndAlive(prey) + ", guesses "
                                + guesses.getGuessesRemaining() + "/" + before + ", cooldown "
                                + guesses.getCooldownTicks() + ", cause " + cause);
                check(cause != null && Noellesroles.DEATH_REASON_ASSASSIN_MISFIRE.equals(cause.rawReason()),
                        "the guesser dies of the misfire" + mode + ": " + cause);
                check(guesses.getGuessesRemaining() == before - 2, "the fatal miss spends a guess too" + mode);
            }
        }
        context.complete();
    }

    /** An Assassin with three guesses, no cooldown and the round's free miss. / 有三次次数、无冷却且保有本局免死机会的刺客。 */
    private static AssassinPlayerComponent ready(ServerPlayerEntity assassin) {
        AssassinPlayerComponent guesses = AssassinPlayerComponent.KEY.get(assassin);
        guesses.reset();
        // NoellesRoles takes the round's player count here: 12 players, three guesses. / NoellesRoles 在此接收开局人数：12 人，三次。
        guesses.setMaxGuesses(12);
        guesses.setCooldown(0);
        AssassinMisfireComponent.KEY.get(assassin).reset();
        check(guesses.canGuess() && guesses.getGuessesRemaining() == 3
                        && AssassinMisfireComponent.KEY.get(assassin).hasFreeMiss(),
                "the Assassin is ready, with three guesses and its free miss");
        return guesses;
    }

    /** NoellesRoles' own receiver of the guess packet, as the client's packet reaches it. / NoellesRoles 自己的猜测收包函数。 */
    private static void guess(ServerPlayerEntity assassin, ServerPlayerEntity target, Identifier role) {
        JotaroTestStage.invokeStatic(Noellesroles.class, "lambda$registerPackets$6",
                new Class<?>[]{AssassinGuessRoleC2SPacket.class, ServerPlayNetworking.Context.class},
                new AssassinGuessRoleC2SPacket(target.getUuid(), role), new Sender(assassin));
    }

    /** The sender of a faked client packet. / 伪造的客户端数据包的发送者。 */
    private record Sender(ServerPlayerEntity player) implements ServerPlayNetworking.Context {
        @Override
        public MinecraftServer server() {
            return player.getServer();
        }

        @Override
        public PacketSender responseSender() {
            return ServerPlayNetworking.getSender(player);
        }
    }
}
