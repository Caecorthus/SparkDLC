package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomainService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoForm;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadComponent;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadRules;
import dev.caecorthus.sparkdlc.role.civilian.tomatohead.TomatoHeadTransformService;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerComponent;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatNecromancerReviveService;
import dev.caecorthus.sparkdlc.role.killer.catnecromancer.CatReviveWorldComponent;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphMarkPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaConversionService;
import dev.caecorthus.sparkdlc.role.killer.remilia.RemiliaRules;
import dev.caecorthus.sparkdlc.role.killer.remiliaservant.RemiliaServantComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.GhostArt;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostFormComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostForms;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRealmService;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostRules;
import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtMotions;
import dev.caecorthus.sparkdlc.role.killer.sackghost.art.GhostArtUpkeep;
import dev.caecorthus.sparkdlc.role.neutral.pathogen.PathogenReviveService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.api.event.GameEvents;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.MapVariablesWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPsychoComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.agmas.noellesroles.AbilityPlayerComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.packet.AbilityC2SPacket;
import org.agmas.noellesroles.packet.MorphC2SPacket;
import org.agmas.noellesroles.packet.MorphCorpseToggleC2SPacket;
import org.agmas.noellesroles.packet.SwapperC2SPacket;
import org.agmas.noellesroles.recaller.RecallerPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Decree Mage's three "entry" decrees (owner 2026-12-09): 禁止传送, 禁止变身 and 禁止复活, each asked by a feature at
 * its own entry point ({@code DecreeEntryGates}). Every test shows the same three things for an entry it can drive:
 * refused inside the domain with nothing spent, working outside it or once it ended, and never by role. The
 * NoellesRoles receivers (Swapper, Recaller, Morphling) are private lambdas a fake player's packet never reaches, so
 * they are called by reflection: the mixed-in HEAD guard is part of the method that runs.
 *
 * <p>The harness is that of {@code DecreeMageGameTest}: real server players that never join, one server task per test
 * (so the world time stands still and a domain opened here is never seen by another test) and a {@code finally} that
 * puts every global back.</p>
 *
 * 律令法师的三条“入口”律令（所有者 2026-12-09）：禁止传送、禁止变身与禁止复活，由各功能在自己的入口处询问（{@code DecreeEntryGates}）。
 * 每个测试对其能驱动的入口都展示同样三件事：领域内被拒且不消耗任何东西，领域外或领域结束后正常生效，且从不按职业判断。NoellesRoles 的
 * 接收器（交换者、回溯者、变形者）是假玩家的数据包到不了的私有 lambda，因此通过反射调用：混入的 HEAD 守卫就在被执行的方法里。
 *
 * <p>测试支架沿用 {@code DecreeMageGameTest}：从未加入的真实服务端玩家，每个测试一个服务器任务（世界时间静止，这里开启的领域不会被其他
 * 测试看到），并在 {@code finally} 中恢复所有全局状态。</p>
 */
public final class DecreeGatesGameTest implements FabricGameTest {
    private static final float EAST = -90.0F;
    private static final String SWAP_HANDLER = "lambda$registerPackets$4";
    private static final String ABILITY_HANDLER = "lambda$registerPackets$5";
    private static final String MORPH_HANDLER = "lambda$registerPackets$0";

    // ---- 禁止传送 / TELEPORT ----

    /** The predicate binds by place, spares nobody inside and tells the actor once. */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTeleportPredicateReadsThePlace(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("dg_tp_mage", SparkDlcRoles.decreeMage(), 1.5, 1.5, null);
            ServerPlayerEntity inside = stage.join("dg_tp_in", WatheRoles.CIVILIAN, 3.5, 3.5, heard);
            ServerPlayerEntity outside = stage.join("dg_tp_out", WatheRoles.KILLER, 3.5, 3.5, null);
            outside.setPosition(mage.getPos().add(0.0, 0.0, 16.0));
            check(!DecreeEntryGates.blocksTeleportOf(mage, inside, outside) && !DecreeEntryGates.blocksTeleportOf()
                    && !DecreeEntryGates.blocksTeleportOf((ServerPlayerEntity) null), "nothing is forbidden before");

            stage.open(mage, Decree.TELEPORT);
            check(DecreeEntryGates.blocksTeleportOf(mage) && DecreeEntryGates.blocksTeleportOf(inside)
                    && !DecreeEntryGates.blocksTeleportOf(outside), "whoever stands inside, the caster included");
            check(DecreeEntryGates.blocksTeleportOf(outside, null, inside), "one bound player is enough");
            check(!DecreeEntryGates.blocksMorph(inside) && !DecreeEntryGates.blocksRevival(inside, stage.world,
                    inside.getPos()), "a TELEPORT domain forbids no morph and no revival");
            check(DecreeEntryGates.refuseTeleport(outside, inside) && !heard.contains(Decrees.BLOCKED_KEY),
                    "moving a bound player is refused; the actor is the one told");
            check(DecreeEntryGates.refuseTeleport(inside) && heard.contains(Decrees.BLOCKED_KEY),
                    "a bound actor is refused and told: " + heard);
            check(!DecreeEntryGates.refuseTeleport(outside, outside), "nobody bound: not refused");

            stage.close(mage);
            check(!DecreeEntryGates.blocksTeleportOf(mage, inside, outside), "and nothing once the domain ended");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * The Echo art is a blink: a bound holder of any role casts neither leg and spends nothing; out of the domain both
     * legs work. The Push still takes its SAN but carries nobody who is bound.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTeleportDecreeStopsTheEchoAndThePush(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> heard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("dg_echo_mage", SparkDlcRoles.decreeMage(), 1.5, 1.5, null);
            ServerPlayerEntity holder = stage.join("dg_echo_holder", WatheRoles.KILLER, 1.5, 4.5, heard);
            ServerPlayerEntity pushed = stage.join("dg_echo_pushed", WatheRoles.CIVILIAN, 1.5, 6.5, null);
            stage.put(holder, 1.5, 4.5, EAST, 0.0F);
            Vec3d origin = holder.getPos();

            stage.open(mage, Decree.TELEPORT);
            hold(holder, GhostArt.ECHO);
            check(!use(holder) && holder.getPos().equals(origin) && !GhostArtUpkeep.echoPending(holder)
                    && untouched(holder, GhostArt.ECHO) && heard.contains(Decrees.BLOCKED_KEY),
                    "a bound holder's Echo does not cast and nothing is spent: " + heard);

            hold(holder, GhostArt.PUSH);
            check(use(holder) && !GhostArtMotions.moving(pushed), "the Push casts but carries no bound target");
            GhostArtUpkeep.clear(holder);
            GhostArtUpkeep.clear(pushed);
            cool(holder);

            stage.close(mage);
            hold(holder, GhostArt.PUSH);
            check(use(holder) && GhostArtMotions.moving(pushed), "without the domain the Push carries its target");
            GhostArtUpkeep.clear(holder);
            GhostArtUpkeep.clear(pushed);
            GhostArtUpkeep.clear(mage);
            cool(holder);

            hold(holder, GhostArt.ECHO);
            check(use(holder) && GhostArtUpkeep.echoPending(holder) && holder.getX() - origin.x > 1.0,
                    "without the domain the Echo blinks ahead: " + (holder.getX() - origin.x));
            Vec3d away = holder.getPos();
            stage.open(mage, Decree.TELEPORT);
            check(!use(holder) && holder.getPos().equals(away) && GhostArtUpkeep.echoPending(holder),
                    "a domain that opened meanwhile refuses the return as well");
            stage.close(mage);
            check(use(holder) && holder.getPos().squaredDistanceTo(origin) < 1.0E-6
                    && !GhostArtUpkeep.echoPending(holder), "and once it ended the Echo returns");
            GhostArtUpkeep.clear(holder);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * NoellesRoles' Swapper and Recaller. A swap with a bound Swapper or a bound target is cancelled whole; a bound
     * Recaller keeps the mark and the coins and may still set a mark. Both work again outside the domain.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theTeleportDecreeStopsTheSwapperAndTheRecaller(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> swapperHeard = new ArrayList<>();
            List<String> recallerHeard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("dg_nr_mage", SparkDlcRoles.decreeMage(), 1.5, 1.5, null);
            ServerPlayerEntity swapper = stage.join("dg_nr_swapper", Noellesroles.SWAPPER, 2.5, 2.5, swapperHeard);
            ServerPlayerEntity first = stage.join("dg_nr_first", WatheRoles.CIVILIAN, 4.5, 2.5, null);
            ServerPlayerEntity second = stage.join("dg_nr_second", WatheRoles.CIVILIAN, 2.5, 5.5, null);
            ServerPlayerEntity recaller = stage.join("dg_nr_recaller", Noellesroles.RECALLER, 5.5, 5.5, recallerHeard);
            Vec3d firstSpot = first.getPos();
            Vec3d secondSpot = second.getPos();
            SwapperC2SPacket swap = new SwapperC2SPacket(first.getUuid(), second.getUuid());

            // The Recaller sets a mark, walks away, and is then bound. / 回溯者记录位置、走开，然后被约束。
            AbilityPlayerComponent ability = AbilityPlayerComponent.KEY.get(recaller);
            RecallerPlayerComponent mark = RecallerPlayerComponent.KEY.get(recaller);
            PlayerShopComponent shop = PlayerShopComponent.KEY.get(recaller);
            shop.setBalance(1000);
            ability.cooldown = 0;
            Vec3d marked = recaller.getPos();
            receive(ABILITY_HANDLER, AbilityC2SPacket.class, new AbilityC2SPacket(), recaller);
            check(mark.placed && shop.getBalance() == 1000, "the first press records the position for free");
            ability.cooldown = 0;
            stage.put(recaller, 5.5, 2.5, 0.0F, 0.0F);
            Vec3d walked = recaller.getPos();

            stage.open(mage, Decree.TELEPORT);
            receive(SWAP_HANDLER, SwapperC2SPacket.class, swap, swapper);
            check(first.getPos().equals(firstSpot) && second.getPos().equals(secondSpot)
                    && swapperHeard.contains(Decrees.BLOCKED_KEY), "a swap inside the domain moves nobody: "
                    + swapperHeard);
            receive(ABILITY_HANDLER, AbilityC2SPacket.class, new AbilityC2SPacket(), recaller);
            check(recaller.getPos().equals(walked) && mark.placed && shop.getBalance() == 1000 && ability.cooldown == 0
                    && recallerHeard.contains(Decrees.BLOCKED_KEY),
                    "a bound Recaller is not taken back; the mark, the coins and the cooldown are untouched: "
                            + recallerHeard);

            // Only one of the three inside: still the whole swap. / 三人中只有一人在领域内：整次交换仍被取消。
            swapper.setPosition(mage.getPos().add(0.0, 0.0, 17.0));
            first.setPosition(mage.getPos().add(0.0, 0.0, 16.0));
            Vec3d farSpot = first.getPos();
            DecreeDomainService.tick(stage.world);
            check(!Decrees.isRestricted(swapper, Decree.TELEPORT) && !Decrees.isRestricted(first, Decree.TELEPORT)
                    && Decrees.isRestricted(second, Decree.TELEPORT), "only the second target is bound now");
            receive(SWAP_HANDLER, SwapperC2SPacket.class, swap, swapper);
            check(first.getPos().equals(farSpot) && second.getPos().equals(secondSpot),
                    "one bound target cancels the swap for both");

            stage.close(mage);
            receive(SWAP_HANDLER, SwapperC2SPacket.class, swap, swapper);
            check(first.getPos().squaredDistanceTo(secondSpot) < 1.0E-6
                    && second.getPos().squaredDistanceTo(farSpot) < 1.0E-6, "without the domain the two are swapped: "
                    + first.getPos() + " " + second.getPos());
            receive(ABILITY_HANDLER, AbilityC2SPacket.class, new AbilityC2SPacket(), recaller);
            check(recaller.getPos().squaredDistanceTo(marked) < 1.0E-6 && shop.getBalance() < 1000,
                    "and the Recaller pays and returns to the mark: " + recaller.getPos() + " " + shop.getBalance());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- 禁止变身 / MORPH ----

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMorphDecreeRestoresAMorphlingOnCastAndEntry(TestContext context) {
        Stage stage = new Stage(context);
        try {
            ServerPlayerEntity mage = stage.join("dg_restore", SparkDlcRoles.decreeMage(), 1.5, 1.5, null);
            ServerPlayerEntity player = stage.join("dg_wearing", Noellesroles.MORPHLING, 1.5, 3.5, null);
            ServerPlayerEntity sample = stage.join("dg_sample", WatheRoles.CIVILIAN, 3.5, 3.5, null);
            MorphlingPlayerComponent morph = MorphlingPlayerComponent.KEY.get(player);
            AbilityPlayerComponent.KEY.get(player).cooldown = 0;
            receive(MORPH_HANDLER, MorphC2SPacket.class, new MorphC2SPacket(sample.getUuid()), player);
            check(morph.getMorphTicks() > 0 && sample.getUuid().equals(morph.disguise), "initial disguise");

            stage.open(mage, Decree.TELEPORT);
            check(morph.getMorphTicks() > 0, "a different decree keeps the disguise");
            stage.close(mage);
            stage.open(mage, Decree.MORPH);
            check(morph.getMorphTicks() < 0 && morph.disguise == null, "the cast restores the original appearance");
            int recovery = morph.getMorphTicks();
            morph.serverTick();
            DecreeDomainService.tick(stage.world);
            check(morph.getMorphTicks() == recovery + 1, "remaining in range never restarts recovery");

            player.setPosition(stage.at(25.5, 3.5));
            DecreeDomainService.tick(stage.world);
            morph.startMorph(sample.getUuid());
            morph.toggleCorpseMode();
            MorphMarkPlayerComponent mark = MorphMarkPlayerComponent.KEY.get(player);
            mark.setPending(player, sample.getUuid(), "sample", "morphling");
            check(mark.activate(), "reagent disguise is active");
            MorphMarkPlayerComponent pending = MorphMarkPlayerComponent.KEY.get(sample);
            pending.setPending(player, player.getUuid(), "morphling", "sample");
            DecreeDomainService.tick(stage.world);
            check(morph.getMorphTicks() > 0 && morph.corpseMode && mark.isActive(), "outside the domain");
            player.setPosition(stage.at(1.5, 3.5));
            DecreeDomainService.tick(stage.world);
            check(morph.getMorphTicks() < 0 && !morph.corpseMode && !mark.isActive(), "entry restores all layers");
            receive("lambda$registerPackets$1", MorphCorpseToggleC2SPacket.class, new MorphCorpseToggleC2SPacket(), player);
            check(!morph.corpseMode && pending.isPending(), "no corpse toggle or loss of untriggered marks");
            stage.close(mage);
            check(morph.getMorphTicks() < 0 && !morph.corpseMode, "ending the decree cannot resume an old look");
            pending.clear();
        } finally {
            stage.restore();
        }
        context.complete();
    }

    /**
     * A bound Tomato Head keeps the coins and the cooldown, a bound Sack Ghost opens no realm, a bound NoellesRoles
     * Morphling starts no morph; a Coroner in a disguise cannot take another one but may always turn back.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theMorphDecreeBlocksNewLooksAndAllowsReturning(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> tomatoHeard = new ArrayList<>();
            List<String> coronerHeard = new ArrayList<>();
            List<String> morphlingHeard = new ArrayList<>();
            List<String> ghostHeard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("dg_mo_mage", SparkDlcRoles.decreeMage(), 1.5, 1.5, null);
            ServerPlayerEntity tomato = stage.join("dg_mo_tomato", SparkDlcRoles.tomatoHead(), 3.5, 1.5, tomatoHeard);
            ServerPlayerEntity coroner = stage.join("dg_mo_coroner", Noellesroles.CORONER, 5.5, 1.5, coronerHeard);
            ServerPlayerEntity morphling = stage.join("dg_mo_morph", Noellesroles.MORPHLING, 1.5, 3.5, morphlingHeard);
            ServerPlayerEntity ghost = stage.join("dg_mo_ghost", SparkDlcRoles.sackGhost(), 3.5, 3.5, ghostHeard);
            ServerPlayerEntity other = stage.join("dg_mo_other", WatheRoles.CIVILIAN, 5.5, 3.5, null);

            PlayerShopComponent shop = PlayerShopComponent.KEY.get(tomato);
            TomatoHeadComponent tomatoState = TomatoHeadComponent.KEY.get(tomato);
            shop.setBalance(500);
            tomatoState.setReadyTick(0L);
            CoronerPlayerComponent disguises = CoronerPlayerComponent.KEY.get(coroner);
            Identifier civilian = WatheRoles.CIVILIAN.identifier();
            UUID bodyA = UUID.randomUUID();
            UUID bodyB = UUID.randomUUID();
            disguises.unlockBody(bodyA, new CoronerPlayerComponent.BodySnapshot(civilian));
            disguises.unlockBody(bodyB, new CoronerPlayerComponent.BodySnapshot(civilian));
            check(CoronerService.selectDisguise(coroner, bodyA) && bodyA.equals(disguises.activeDisguiseUuid()),
                    "the Coroner puts a disguise on before the decree");
            AbilityPlayerComponent.KEY.get(morphling).cooldown = 0;
            MorphlingPlayerComponent morph = MorphlingPlayerComponent.KEY.get(morphling);
            MorphC2SPacket morphRequest = new MorphC2SPacket(other.getUuid());

            stage.open(mage, Decree.MORPH);
            check(DecreeEntryGates.blocksMorph(tomato) && !DecreeEntryGates.blocksTeleportOf(tomato),
                    "a MORPH domain forbids morphs and nothing else");
            TomatoHeadTransformService.tryUse(tomato);
            check(shop.getBalance() == 500 && tomatoState.readyTick() == 0L && !TomatoForm.isInForm(tomato)
                    && tomatoHeard.contains(Decrees.BLOCKED_KEY),
                    "a bound Tomato Head does not transform and keeps coins and cooldown: " + tomatoHeard);
            check(!CoronerService.selectDisguise(coroner, bodyB) && bodyA.equals(disguises.activeDisguiseUuid())
                    && coronerHeard.contains(Decrees.BLOCKED_KEY), "a bound Coroner takes no other disguise");
            check(CoronerService.selectDisguise(coroner, coroner.getUuid()) && !disguises.hasActiveDisguise(),
                    "but may always turn back to oneself");
            check(!CoronerService.selectDisguise(coroner, bodyA) && !disguises.hasActiveDisguise(),
                    "and cannot put the first one on again inside the domain");
            receive(MORPH_HANDLER, MorphC2SPacket.class, morphRequest, morphling);
            check(morph.getMorphTicks() == 0 && AbilityPlayerComponent.KEY.get(morphling).cooldown == 0
                    && morphlingHeard.contains(Decrees.BLOCKED_KEY),
                    "a bound Morphling starts no morph and no cooldown: " + morphlingHeard);
            SackGhostComponent ghostState = SackGhostComponent.KEY.get(ghost);
            ghostState.setStage(SackGhostRules.REALM_STAGE);
            SackGhostRealmService.tryOpen(ghost);
            check(!ghostState.realmOpen() && !SackGhostForms.has(ghost, SackGhostFormComponent.REALM)
                    && ghostState.realmCooldown() == 0, "a bound Sack Ghost opens no realm: " + ghostHeard);

            stage.close(mage);
            TomatoHeadTransformService.tryUse(tomato);
            check(shop.getBalance() == 500 - TomatoHeadRules.TRANSFORM_COST && TomatoForm.isInForm(tomato),
                    "without the domain the Tomato Head transforms");
            check(CoronerService.selectDisguise(coroner, bodyB) && bodyB.equals(disguises.activeDisguiseUuid()),
                    "the Coroner disguises again");
            receive(MORPH_HANDLER, MorphC2SPacket.class, morphRequest, morphling);
            check(morph.getMorphTicks() > 0 && other.getUuid().equals(morph.disguise),
                    "and the Morphling morphs: " + morph.getMorphTicks());
            TomatoHeadTransformService.end(tomato, false);
            morph.stopMorph();
            CoronerService.selectDisguise(coroner, coroner.getUuid());
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- 禁止复活 / REVIVAL ----

    /**
     * The Cat Necromancer's revival and the T-Virus (in a Civilian's hand): refused at the click and again at the
     * accepted answer while the reviver is bound, and refused by the corpse's place alone when the reviver stands
     * outside; nothing is spent. Once the domain ended, the same revival goes through.
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRevivalDecreeStopsRevivalsByPlace(TestContext context) {
        Stage stage = new Stage(context);
        try {
            List<String> necroHeard = new ArrayList<>();
            List<String> userHeard = new ArrayList<>();
            ServerPlayerEntity mage = stage.join("dg_rv_mage", SparkDlcRoles.decreeMage(), 1.5, 1.5, null);
            ServerPlayerEntity necro = stage.join("dg_rv_necro", SparkDlcRoles.catNecromancer(), 5.5, 4.5, necroHeard);
            ServerPlayerEntity user = stage.join("dg_rv_user", WatheRoles.CIVILIAN, 5.5, 5.5, userHeard);
            ServerPlayerEntity deadA = stage.join("dg_rv_dead_a", WatheRoles.CIVILIAN, 4.5, 4.5, null);
            ServerPlayerEntity deadB = stage.join("dg_rv_dead_b", WatheRoles.CIVILIAN, 4.5, 5.5, null);
            stage.game.setStartingKillerCount(2);
            GameFunctions.killPlayer(deadA, true, null, GameConstants.DeathReasons.GUN);
            GameFunctions.killPlayer(deadB, true, null, GameConstants.DeathReasons.GUN);
            PlayerBodyEntity bodyA = stage.bodyOf(deadA);
            PlayerBodyEntity bodyB = stage.bodyOf(deadB);
            CatReviveWorldComponent pool = CatReviveWorldComponent.KEY.get(stage.world);
            pool.clear();
            pool.add();
            ItemStack dose = new ItemStack(SparkDlcItems.tVirus());
            user.getInventory().setStack(0, dose);

            // Everyone inside. / 所有人都在领域内。
            stage.open(mage, Decree.REVIVAL);
            check(DecreeEntryGates.blocksRevival(necro, stage.world, bodyA.getPos())
                    && DecreeEntryGates.blocksRevival(null, stage.world, bodyA.getPos())
                    && !DecreeEntryGates.blocksMorph(necro), "a REVIVAL domain forbids revivals and nothing else");
            check(CatNecromancerReviveService.tryRevive(necro, bodyA) == ActionResult.FAIL
                    && necroHeard.contains(Decrees.BLOCKED_KEY), "the click is refused: " + necroHeard);
            check(acceptedCatRevival(necro, bodyA) == ActionResult.FAIL && pool.available() == 1
                    && CatNecromancerComponent.KEY.get(necro).reviveReadyTick() == 0L
                    && stage.game.isPlayerDead(deadA.getUuid()) && !bodyA.isRemoved(),
                    "so is an answer that arrives inside the domain; no revive and no cooldown is spent");
            check(!PathogenReviveService.useTVirus(user, bodyB, dose) && userHeard.contains(Decrees.BLOCKED_KEY),
                    "the T-Virus is refused in any hand: " + userHeard);
            check(!acceptedVirusRevival(user, bodyB, dose) && dose.getCount() == 1
                    && stage.game.isPlayerDead(deadB.getUuid()) && !bodyB.isRemoved(), "and the dose is kept");

            // The corpses inside, the revivers outside but within reach of them: the mage stands 14.5 blocks west of
            // the corpses' column, the revivers one block east of it.
            // 尸体在领域内，复活者在领域外但仍够得着：法师站在尸体所在列以西 14.5 格，复活者在其以东一格。
            stage.close(mage);
            mage.setPosition(bodyA.getX() - 14.5, bodyA.getY(), bodyA.getZ());
            stage.open(mage, Decree.REVIVAL);
            check(!Decrees.isRestricted(necro, Decree.REVIVAL) && !Decrees.isRestricted(user, Decree.REVIVAL)
                    && DecreeDomainService.isRestrictedAt(stage.world, bodyA.getPos(), Decree.REVIVAL)
                    && DecreeDomainService.isRestrictedAt(stage.world, bodyB.getPos(), Decree.REVIVAL),
                    "the revivers stand outside, the corpses lie inside");
            check(CatNecromancerReviveService.tryRevive(necro, bodyA) == ActionResult.FAIL
                    && acceptedCatRevival(necro, bodyA) == ActionResult.FAIL && pool.available() == 1
                    && stage.game.isPlayerDead(deadA.getUuid()), "a corpse inside the domain is not raised");
            check(!acceptedVirusRevival(user, bodyB, dose) && dose.getCount() == 1
                    && stage.game.isPlayerDead(deadB.getUuid()), "nor by the T-Virus");

            // 蕾米莉亚's servant: the rise is put off while the corpse lies in the domain. / 蕾米莉亚的仆从：尸体在领域内时站起被暂缓。
            long now = stage.world.getTime();
            RemiliaServantComponent rise = RemiliaServantComponent.KEY.get(deadA);
            rise.setRiseTick(now);
            remiliaTick(stage.world);
            check(rise.riseTick() == now + RemiliaRules.SERVANT_RISE_RETRY_TICKS && stage.game.isPlayerDead(
                    deadA.getUuid()), "the servant's rise waits for the domain: " + (rise.riseTick() - now));
            rise.setRiseTick(0L);

            stage.close(mage);
            check(acceptedCatRevival(necro, bodyA) == ActionResult.SUCCESS && pool.available() == 0
                    && GameFunctions.isPlayerPlayingAndAlive(deadA) && bodyA.isRemoved(),
                    "once the domain ended the Cat Necromancer raises the dead");
            check(acceptedVirusRevival(user, bodyB, dose) && dose.isEmpty()
                    && GameFunctions.isPlayerPlayingAndAlive(deadB) && bodyB.isRemoved(), "and so does the T-Virus");
        } finally {
            CatReviveWorldComponent.KEY.get(stage.world).clear();
            stage.restore();
        }
        context.complete();
    }

    // ---- Helpers / 辅助 ----

    /**
     * Runs one of NoellesRoles' packet receivers for {@code player}, as Fabric would on the server thread. The
     * receivers are private lambdas; the HEAD guards under test are mixed into them.
     * 以 {@code player} 的身份执行 NoellesRoles 的一个数据包接收器，等同于 Fabric 在服务端线程上的调用。接收器是私有 lambda；被测的
     * HEAD 守卫就混入其中。
     */
    private static <P> void receive(String handler, Class<P> payloadType, P payload, ServerPlayerEntity player) {
        ServerPlayNetworking.Context context = new ServerPlayNetworking.Context() {
            @Override
            public MinecraftServer server() {
                return player.getServer();
            }

            @Override
            public ServerPlayerEntity player() {
                return player;
            }

            @Override
            public PacketSender responseSender() {
                throw new GameTestException("no receiver under test answers its sender");
            }
        };
        try {
            Method method = Noellesroles.class.getDeclaredMethod(handler, payloadType,
                    ServerPlayNetworking.Context.class);
            method.setAccessible(true);
            method.invoke(null, payload, context);
        } catch (InvocationTargetException e) {
            throw new GameTestException(handler + " threw: " + e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("NoellesRoles has no " + handler + "; read the number again from the jar: " + e);
        }
    }

    private static ActionResult acceptedCatRevival(ServerPlayerEntity user, PlayerBodyEntity body) {
        try {
            Method handle = CatNecromancerReviveService.class.getDeclaredMethod("handle", ServerPlayerEntity.class,
                    PlayerBodyEntity.class, boolean.class);
            handle.setAccessible(true);
            return (ActionResult) handle.invoke(null, user, body, true);
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("CatNecromancerReviveService.handle is gone; update this test: " + e);
        }
    }

    private static boolean acceptedVirusRevival(ServerPlayerEntity user, PlayerBodyEntity body, ItemStack dose) {
        try {
            Method handle = PathogenReviveService.class.getDeclaredMethod("handleTVirus", ServerPlayerEntity.class,
                    PlayerBodyEntity.class, ItemStack.class, boolean.class);
            handle.setAccessible(true);
            return (boolean) handle.invoke(null, user, body, dose, true);
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("PathogenReviveService.handleTVirus is gone; update this test: " + e);
        }
    }

    private static void remiliaTick(ServerWorld world) {
        try {
            Method tick = RemiliaConversionService.class.getDeclaredMethod("tick", ServerWorld.class);
            tick.setAccessible(true);
            tick.invoke(null, world);
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("RemiliaConversionService.tick is gone; update this test: " + e);
        }
    }

    private static boolean use(ServerPlayerEntity holder) {
        return holder.interactionManager.interactItem(holder, holder.getWorld(), holder.getMainHandStack(),
                Hand.MAIN_HAND).isAccepted();
    }

    private static void hold(ServerPlayerEntity holder, GhostArt art) {
        holder.getInventory().selectedSlot = 0;
        holder.getInventory().setStack(0, new ItemStack(SparkDlcItems.ghostArt(art)));
    }

    private static boolean untouched(ServerPlayerEntity holder, GhostArt art) {
        return holder.getMainHandStack().isOf(SparkDlcItems.ghostArt(art)) && holder.getMainHandStack().getCount() == 1
                && !holder.getItemCooldownManager().isCoolingDown(SparkDlcItems.ghostArt(art));
    }

    private static void cool(ServerPlayerEntity holder) {
        for (GhostArt art : GhostArt.values()) {
            holder.getItemCooldownManager().remove(SparkDlcItems.ghostArt(art));
        }
    }

    /**
     * One faked running round on a stone floor, with Wathe's play area around the structure (the arts keep every
     * landing inside it). Everything it changes is put back in {@link #restore}.
     * 一场石头地板上的伪造对局，Wathe 的游戏区域围绕测试结构（诡物把每个落点都限制在其中）。它改动的一切都在 {@link #restore} 中恢复。
     */
    private static final class Stage {
        final TestContext context;
        final ServerWorld world;
        final GameWorldComponent game;
        private final Map<UUID, ServerPlayerEntity> online;
        private final List<ServerPlayerEntity> playerList;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final int startingKillersBefore;
        private final int psychosBefore;
        private final MapVariablesWorldComponent map;
        private final Box playAreaBefore;

        Stage(TestContext context) {
            this.context = context;
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            online = onlinePlayers(world);
            playerList = playerList(world);
            statusBefore = game.getGameStatus();
            startingKillersBefore = game.getStartingKillerCount();
            psychosBefore = game.getPsychosActive();
            map = MapVariablesWorldComponent.KEY.get(world);
            playAreaBefore = map.getPlayArea();
            map.setPlayArea(new Box(context.getAbsolutePos(BlockPos.ORIGIN)).expand(16.0));
            for (int x = 0; x < 8; x++) {
                for (int z = 0; z < 8; z++) {
                    context.setBlockState(x, 1, z, Blocks.STONE);
                }
            }
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            check(DecreeDomainService.activeDomains().isEmpty(), "no domain is left over from another test");
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
        }

        /** Feet on the floor at the structure's (x, z). / 脚踩地板，位于结构的 (x, z)。 */
        Vec3d at(double x, double z) {
            return context.getAbsolute(new Vec3d(x, 2.0, z));
        }

        void put(ServerPlayerEntity player, double x, double z, float yaw, float pitch) {
            Vec3d spot = at(x, z);
            player.refreshPositionAndAngles(spot.x, spot.y, spot.z, yaw, pitch);
            player.setHeadYaw(yaw);
            player.setVelocity(Vec3d.ZERO);
        }

        ServerPlayerEntity join(String name, Role role, double x, double z, @Nullable List<String> heard) {
            ServerPlayerEntity player = newPlayer(world, name, heard);
            put(player, x, z, 0.0F, 0.0F);
            game.addRole(player, role);
            cast.add(player);
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            online.put(player.getUuid(), player);
            playerList.add(player);
            check(GameFunctions.isPlayerPlayingAndAlive(player), "the faked round counts " + name + " as alive");
            return player;
        }

        /** Opens the mage's domain for its usual time. / 以通常时长开启法师的领域。 */
        void open(ServerPlayerEntity mage, Decree decree) {
            DecreeDomainService.open(mage, decree, world.getTime() + decree.durationTicks());
        }

        /** Ends the mage's domain and frees everyone. / 结束法师的领域并解除所有人的约束。 */
        void close(ServerPlayerEntity mage) {
            DecreeDomainService.end(mage.getUuid());
            DecreeDomainService.tick(world);
            check(DecreeDomainService.activeDomains().isEmpty(), "the domain ended");
        }

        PlayerBodyEntity bodyOf(ServerPlayerEntity player) {
            UUID uuid = player.getUuid();
            List<PlayerBodyEntity> bodies = world.getEntitiesByClass(PlayerBodyEntity.class, area(),
                    corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid()));
            check(bodies.size() == 1, "one corpse of " + player.getGameProfile().getName() + ": " + bodies.size());
            return bodies.get(0);
        }

        private Box area() {
            return new Box(context.getAbsolutePos(BlockPos.ORIGIN)).expand(24.0);
        }

        void restore() {
            // Ends every domain of this world and frees its players while they are still there.
            // 在玩家仍在场时结束本世界的所有领域并解除约束。
            GameEvents.ON_FINISH_FINALIZE.invoker().onFinishFinalize(world, game);
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                DecreeDomainService.end(uuid);
                GhostArtUpkeep.clear(player);
                // A revived Cat Killer runs Wathe's psycho mode: unlisted first, so its end finds nobody to kill.
                // 被复活的猫娘杀手处于 Wathe 狂暴中：先移出在线名单，使狂暴结束时找不到可杀的人。
                online.remove(uuid, player);
                playerList.remove(player);
                PlayerPsychoComponent psycho = PlayerPsychoComponent.KEY.get(player);
                if (psycho.getPsychoTicks() > 0) {
                    psycho.stopPsycho();
                }
                world.getEntitiesByClass(PlayerBodyEntity.class, area(),
                        corpse -> !corpse.isRemoved() && uuid.equals(corpse.getPlayerUuid())).forEach(Entity::discard);
                online.remove(uuid, player);
                playerList.remove(player);
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            DecreeDomainService.tick(world);
            map.setPlayArea(playAreaBefore);
            game.setStartingKillerCount(startingKillersBefore);
            if (game.getPsychosActive() != psychosBefore) {
                game.setPsychosActive(psychosBefore);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
        }
    }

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
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-decree-gates-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; keeps the translation key of every chat or action-bar line. / 不发送；记下每条文本的翻译键。 */
    private static final class ListeningNetworkHandler extends ServerPlayNetworkHandler {
        private final @Nullable List<String> heard;

        ListeningNetworkHandler(ServerPlayerEntity player, @Nullable List<String> heard) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                    ConnectedClientData.createDefault(player.getGameProfile(), false));
            this.heard = heard;
        }

        @Override
        public void send(Packet<?> packet, @Nullable PacketCallbacks callbacks) {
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
