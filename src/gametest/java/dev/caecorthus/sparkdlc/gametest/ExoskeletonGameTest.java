package dev.caecorthus.sparkdlc.gametest;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.HealthModeComponent;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.ExoskeletonRules;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.ExoskeletonRules.FitResult;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.ExoskeletonService;
import dev.caecorthus.sparkdlc.role.civilian.orthopedist.OrthopedistPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterInjuryState;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.hunter.HunterRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameTimeComponent;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheAttributes;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.GameMessageS2CPacket;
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
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Exoskeleton as leg equipment (owner 2026-12-04, "外骨骼改为腿部装备。穿戴一次即可获得全部效果"): a holder of any
 * role wears it from the hand and has its whole effect (three times the base maximum stamina) one server tick later,
 * until it is taken off; only a living player of a running round gets it; any holder puts it on another player whose
 * legs are free, and a refusal moves nothing; worn, it halves the Hunter's fracture time. The expected numbers are the
 * owner's, written out here, not read from the rules under test. The harness is {@code AnyHolderFiveItemsGameTest}'s:
 * real server players that never join but are in the world, a faked round, the components' {@code serverTick()}
 * called directly, and a {@code finally} that puts every global back.
 * 作为腿部装备的外骨骼（所有者 2026-12-04：「外骨骼改为腿部装备。穿戴一次即可获得全部效果」）：任何职业的持有者都能从手上穿上它，
 * 一个服务端刻后获得全部效果（三倍基础体力上限），直到脱下为止；只有进行中对局里的存活玩家才获得效果；任何持有者都能把它穿到
 * 腿部槽空着的其他玩家身上，被拒绝时什么都不移动；穿着时猎人造成的骨折时间减半。期望数值是所有者给出的，在此写明，而非取自被测
 * 规则。测试支架沿用 {@code AnyHolderFiveItemsGameTest}：从未加入但位于世界中的真实服务端玩家、伪造的对局、直接调用组件的
 * {@code serverTick()}，并在 {@code finally} 中把所有全局状态恢复原状。
 */
public final class ExoskeletonGameTest implements FabricGameTest {
    private static final String FITTED = "message.sparkdlc.exoskeleton.fitted_target";
    private static final String RECEIVED = "message.sparkdlc.exoskeleton.received";
    private static final String ALREADY_WORN = "message.sparkdlc.exoskeleton.already_worn";
    private static final String LEGS_TAKEN = "message.sparkdlc.exoskeleton.legs_taken";
    private static final String OUT_OF_RANGE = "message.sparkdlc.exoskeleton.out_of_range";

    // ---- Rules / 规则 ----

    /**
     * The owner's numbers and the verdicts: 3 armour and 100 durability, twice the base stamina added (three times in
     * all), fractures at double speed, an effect only when worn by a living participant, and the fitting verdicts in
     * the order their messages are chosen.
     * 所有者给出的数值与判定：3 点护甲、100 耐久，额外增加两倍基础体力（共三倍），骨折两倍速消退，只有存活参与者穿着时才生效，
     * 以及给他人穿上时按提示选择顺序给出的判定。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void theRulesAreTheOwnersNumbers(TestContext context) {
        check(ExoskeletonRules.ARMOR == 3.0F && ExoskeletonRules.DURABILITY == 100, "3 armour and 100 durability");
        check(ExoskeletonRules.staminaBonus(true) == 2.0D && ExoskeletonRules.staminaBonus(false) == 0.0D,
                "worn, twice the base maximum is added; otherwise nothing");
        check(ExoskeletonRules.fractureTickStep(true) == 2 && ExoskeletonRules.fractureTickStep(false) == 1,
                "a wearer's fractures run down two ticks per tick, anyone else's one");
        check(ExoskeletonRules.takesEffect(true, true) && !ExoskeletonRules.takesEffect(true, false)
                        && !ExoskeletonRules.takesEffect(false, true) && !ExoskeletonRules.takesEffect(false, false),
                "only worn by a living participant");

        check(ExoskeletonRules.fitResult(true, true, 9.0D, true, false, true) == FitResult.FIT,
                "3 blocks away, in sight, legs free: fitted");
        check(ExoskeletonRules.fitResult(false, true, 1.0D, true, false, true) == FitResult.UNAVAILABLE
                        && ExoskeletonRules.fitResult(true, false, 1.0D, true, false, true) == FitResult.UNAVAILABLE,
                "an inactive user or target");
        check(ExoskeletonRules.fitResult(true, true, 9.01D, true, false, true) == FitResult.OUT_OF_RANGE
                        && ExoskeletonRules.fitResult(true, true, 1.0D, false, false, true) == FitResult.OUT_OF_RANGE,
                "beyond 3 blocks, or out of sight");
        check(ExoskeletonRules.fitResult(true, true, 1.0D, true, true, false) == FitResult.ALREADY_WORN,
                "a target that wears one already");
        check(ExoskeletonRules.fitResult(true, true, 1.0D, true, false, false) == FitResult.LEGS_TAKEN,
                "a target with other leggings");
        check(ExoskeletonRules.fitResult(false, true, 100.0D, false, true, false) == FitResult.UNAVAILABLE
                        && ExoskeletonRules.fitResult(true, true, 100.0D, false, true, false) == FitResult.OUT_OF_RANGE,
                "the verdicts come in order: unavailable, out of range, already worn, legs taken");
        context.complete();
    }

    // ---- Worn from the hand / 从手上穿上 ----

    /**
     * A Civilian right-clicks it in hand: it is on the legs, the hand is empty, and one server tick later the stamina
     * modifier is there; taken off, it is gone one tick later; over other leggings, it swaps with them as vanilla does.
     * 平民手持右键：外骨骼穿在腿上、手中变空，一个服务端刻后体力修饰符出现；脱下后一刻消失；腿上已有其他护腿时，按原版方式互换。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aCivilianWearsTheExoskeletonFromTheHand(TestContext context) {
        wearsItFromTheHand(context, "wear_civilian", WatheRoles.CIVILIAN);
        context.complete();
    }

    /** The same for a killer. / 杀手同样如此。 */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillerWearsTheExoskeletonFromTheHand(TestContext context) {
        wearsItFromTheHand(context, "wear_killer", WatheRoles.KILLER);
        context.complete();
    }

    private static void wearsItFromTheHand(TestContext context, String name, Role role) {
        Stage stage = new Stage(context, true);
        try {
            ServerPlayerEntity wearer = stage.join(name, role, 0.0, 0.0, null);
            stage.begin();
            check(!stage.game.isRole(wearer, SparkDlcRoles.orthopedist()), "the wearer is no Orthopedist");
            OrthopedistPlayerComponent ticker = OrthopedistPlayerComponent.KEY.get(wearer);
            ticker.serverTick();
            checkStamina(wearer, false, name + ", nothing worn");

            Item exoskeleton = SparkDlcItems.exoskeleton();
            ItemStack held = new ItemStack(exoskeleton);
            hold(wearer, held);
            check(wearer.getPreferredEquipmentSlot(held) == EquipmentSlot.LEGS, "the Exoskeleton goes on the legs");
            check(rightClick(stage, wearer).isAccepted(), "the right-click of a " + name + " is accepted");
            check(wearer.getEquippedStack(EquipmentSlot.LEGS).isOf(exoskeleton) && ExoskeletonService.isWorn(wearer),
                    "a " + name + " wears it on the legs");
            check(wearer.getMainHandStack().isEmpty(), "the hand of a " + name + " is empty");
            check(ExoskeletonService.takesEffect(wearer), "it takes effect for a " + name);
            checkStamina(wearer, false, "not before the next server tick");
            ticker.serverTick();
            checkStamina(wearer, true, name + ", one server tick after putting it on");
            ticker.serverTick();
            checkStamina(wearer, true, name + ", the tick after");

            // Taken off into the inventory: the effect ends one server tick later.
            // 脱下放回背包：效果在一个服务端刻后结束。
            ItemStack worn = wearer.getEquippedStack(EquipmentSlot.LEGS);
            wearer.equipStack(EquipmentSlot.LEGS, ItemStack.EMPTY);
            wearer.getInventory().setStack(1, worn);
            check(!ExoskeletonService.isWorn(wearer) && !ExoskeletonService.takesEffect(wearer),
                    "in the inventory it is not worn");
            ticker.serverTick();
            checkStamina(wearer, false, name + ", one server tick after taking it off");

            // Over iron leggings: vanilla's swap, the leggings come to the hand, nothing is lost.
            // 腿上穿着铁护腿时：原版互换，护腿回到手中，不丢失任何物品。
            ItemStack leggings = new ItemStack(Items.IRON_LEGGINGS);
            wearer.equipStack(EquipmentSlot.LEGS, leggings);
            wearer.getInventory().setStack(1, ItemStack.EMPTY);
            hold(wearer, worn);
            check(rightClick(stage, wearer).isAccepted(), "the right-click over leggings is accepted");
            ItemStack inHand = wearer.getMainHandStack();
            check(ExoskeletonService.isWorn(wearer) && inHand.isOf(Items.IRON_LEGGINGS) && inHand.getCount() == 1,
                    "the Exoskeleton and the leggings swapped places: " + inHand + " in the hand");
            ticker.serverTick();
            checkStamina(wearer, true, name + ", worn again");
        } finally {
            stage.restore();
        }
    }

    // ---- Who gets the effect / 谁获得效果 ----

    /**
     * Worn outside a round, by a player outside a running round, or by a dead participant (a spectator still has it on
     * the legs), the Exoskeleton gives nothing; alive again it gives the effect, and the end of the round takes it.
     * 在对局之外、由进行中对局之外的玩家、或由已死亡的参与者（旁观者腿上仍穿着它）穿着时，外骨骼不提供任何效果；复活后重新生效，
     * 对局结束则失效。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void onlyALivingPlayerOfARunningRoundGetsTheEffect(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity wearer = stage.join("effect_wearer", WatheRoles.CIVILIAN, -1.0, 0.0, null);
            ServerPlayerEntity outsider = stage.join("effect_outsider", null, 1.0, 0.0, null);
            wearer.equipStack(EquipmentSlot.LEGS, new ItemStack(SparkDlcItems.exoskeleton()));
            outsider.equipStack(EquipmentSlot.LEGS, new ItemStack(SparkDlcItems.exoskeleton()));

            tickOrthopedist(wearer, outsider);
            check(ExoskeletonService.isWorn(wearer) && !ExoskeletonService.takesEffect(wearer),
                    "worn before the round, no effect");
            checkStamina(wearer, false, "before the round");
            checkStamina(outsider, false, "an outsider before the round");

            stage.begin();
            tickOrthopedist(wearer, outsider);
            check(ExoskeletonService.takesEffect(wearer) && !ExoskeletonService.takesEffect(outsider),
                    "in the round only the participant gets the effect");
            checkStamina(wearer, true, "a living participant");
            checkStamina(outsider, false, "a player outside the running round");

            GameFunctions.killPlayer(wearer, false, null, GameConstants.DeathReasons.GUN);
            check(stage.game.isPlayerDead(wearer.getUuid()) && wearer.isSpectator(), "the wearer is dead and spectating");
            check(ExoskeletonService.isWorn(wearer) && !ExoskeletonService.takesEffect(wearer),
                    "the dead wearer still has it on, without effect");
            tickOrthopedist(wearer);
            checkStamina(wearer, false, "one server tick after the death");

            stage.revive(wearer);
            tickOrthopedist(wearer);
            checkStamina(wearer, true, "alive again");

            stage.game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            check(!ExoskeletonService.takesEffect(wearer), "no effect once the round is over");
            tickOrthopedist(wearer);
            checkStamina(wearer, false, "one server tick after the round ended");
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Fitted onto another player / 给其他玩家穿上 ----

    /**
     * A killer right-clicks a Civilian with it: on the target's legs with the wear it had, one spent from the hand, and
     * the target gets the effect. A target that wears one already, a target in iron leggings and a target 4 blocks
     * away are refused, and nothing moves: the leggings stay on, the Exoskeleton stays in the hand.
     * 杀手手持外骨骼右键平民：外骨骼带着原有磨损穿到目标腿上，手中扣除一件，目标获得效果。已穿着一件的目标、穿着铁护腿的目标、
     * 4 格之外的目标都会被拒绝，且什么都不移动：护腿留在腿上，外骨骼留在手中。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aKillerFitsTheExoskeletonOntoAnotherPlayer(TestContext context) {
        Stage stage = new Stage(context, true);
        try {
            List<String> heard = new ArrayList<>();
            List<String> told = new ArrayList<>();
            ServerPlayerEntity fitter = stage.join("fit_killer", WatheRoles.KILLER, -1.0, 0.0, heard);
            ServerPlayerEntity bare = stage.join("fit_bare", WatheRoles.CIVILIAN, 1.0, 0.0, told);
            ServerPlayerEntity legged = stage.join("fit_legged", WatheRoles.CIVILIAN, 0.0, 1.0, null);
            ServerPlayerEntity far = stage.join("fit_far", WatheRoles.CIVILIAN, 3.0, 0.0, null);
            stage.begin();
            check(!stage.game.isRole(fitter, SparkDlcRoles.orthopedist()), "the fitter is no Orthopedist");
            Item exoskeleton = SparkDlcItems.exoskeleton();

            ItemStack first = new ItemStack(exoskeleton);
            first.setDamage(17);
            hold(fitter, first);
            ActionResult fit = fitOnto(stage, fitter, bare);
            check(fit.isAccepted(), "a killer fits it onto a civilian 2 blocks away: " + fit + ", heard " + heard);
            ItemStack fitted = bare.getEquippedStack(EquipmentSlot.LEGS);
            check(fitted.isOf(exoskeleton) && fitted.getCount() == 1 && fitted.getDamage() == 17,
                    "the target wears it, with the wear it had: " + fitted + " at " + fitted.getDamage());
            check(first.isEmpty() && fitter.getMainHandStack().isEmpty(), "one was spent from the fitter's hand");
            check(heard.contains(FITTED) && told.contains(RECEIVED), "both were told: " + heard + " " + told);
            OrthopedistPlayerComponent.KEY.get(bare).serverTick();
            checkStamina(bare, true, "the fitted civilian");

            // A second one onto the same legs. / 再给同一双腿穿一件。
            heard.clear();
            ItemStack second = new ItemStack(exoskeleton);
            hold(fitter, second);
            check(!fitOnto(stage, fitter, bare).isAccepted(), "a target that wears one already is refused");
            check(bare.getEquippedStack(EquipmentSlot.LEGS) == fitted && fitter.getMainHandStack() == second
                            && second.getCount() == 1,
                    "nothing moved on the refusal for an Exoskeleton worn already");
            check(heard.contains(ALREADY_WORN), "the fitter was told it is worn already: " + heard);

            // Iron leggings are never taken off. / 铁护腿永远不会被替人脱下。
            heard.clear();
            ItemStack leggings = new ItemStack(Items.IRON_LEGGINGS);
            legged.equipStack(EquipmentSlot.LEGS, leggings);
            check(!fitOnto(stage, fitter, legged).isAccepted(), "a target in iron leggings is refused");
            check(legged.getEquippedStack(EquipmentSlot.LEGS) == leggings && fitter.getMainHandStack() == second
                            && second.getCount() == 1,
                    "the leggings stay on and nothing was spent");
            check(heard.contains(LEGS_TAKEN), "the fitter was told the legs are taken: " + heard);

            heard.clear();
            check(!fitOnto(stage, fitter, far).isAccepted(), "a target 4 blocks away is refused");
            check(far.getEquippedStack(EquipmentSlot.LEGS).isEmpty() && fitter.getMainHandStack() == second
                            && second.getCount() == 1,
                    "nothing moved on the refusal for range");
            check(heard.contains(OUT_OF_RANGE), "the fitter was told it is out of range: " + heard);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- The Hunter's fractures / 猎人的骨折 ----

    /**
     * The Hunter's fracture tick asks {@link ExoskeletonService#takesEffect}: a wearing participant's layer lasts half
     * as long, one put on mid-fracture halves only the time that is left, and a wearer outside the round heals at the
     * plain speed. Health mode is off, where a trap adds fracture layers.
     * 猎人的骨折计时询问 {@link ExoskeletonService#takesEffect}：穿着外骨骼的参与者每层骨折只持续一半时间，骨折期间穿上只让剩余
     * 时间减半，对局之外的穿戴者以普通速度恢复。血量模式关闭，此时捕兽夹添加骨折层。
     */
    @GameTest(templateName = EMPTY_STRUCTURE)
    public void aWornExoskeletonHalvesTheHuntersFractureTime(TestContext context) {
        Stage stage = new Stage(context, false);
        try {
            ServerPlayerEntity wearer = stage.join("fracture_wearer", WatheRoles.CIVILIAN, -1.0, 0.0, null);
            ServerPlayerEntity plain = stage.join("fracture_plain", WatheRoles.CIVILIAN, 1.0, 0.0, null);
            ServerPlayerEntity outsider = stage.join("fracture_outsider", null, 0.0, 1.0, null);
            stage.begin();
            wearer.equipStack(EquipmentSlot.LEGS, new ItemStack(SparkDlcItems.exoskeleton()));
            outsider.equipStack(EquipmentSlot.LEGS, new ItemStack(SparkDlcItems.exoskeleton()));
            check(ExoskeletonService.takesEffect(wearer) && !ExoskeletonService.takesEffect(plain)
                            && ExoskeletonService.isWorn(outsider) && !ExoskeletonService.takesEffect(outsider),
                    "only the wearing participant has the effect");

            // A layer lasts the Hunter's own time; worn, half of it. / 每层持续猎人自己的时长；穿着时为一半。
            int layer = HunterRules.FRACTURE_LAYER_TICKS;
            int half = layer / 2;
            check(layer % 2 == 0, "a fracture layer of " + layer + " ticks halves evenly");
            for (ServerPlayerEntity player : List.of(wearer, plain, outsider)) {
                check(HunterPlayerComponent.KEY.get(player).applyTrapInjury() == HunterInjuryState.FractureApplication.ADDED,
                        "with health mode off a trap adds a fracture layer");
            }
            tickHunter(half - 1, wearer, plain, outsider);
            checkLayers(1, "one tick before half the time", wearer, plain, outsider);
            tickHunter(1, wearer, plain, outsider);
            checkLayers(0, "the wearer, at half the time", wearer);
            checkLayers(1, "the others, at half the time", plain, outsider);

            // Put on with half the layer left: that half runs down twice as fast.
            // 剩一半时穿上：剩下的一半以两倍速度消退。
            plain.equipStack(EquipmentSlot.LEGS, new ItemStack(SparkDlcItems.exoskeleton()));
            tickHunter(half / 2 - 1, plain, outsider);
            checkLayers(1, "one tick before three quarters of the time", plain, outsider);
            tickHunter(1, plain, outsider);
            checkLayers(0, "put on halfway, at three quarters of the time", plain);
            checkLayers(1, "the outsider, at three quarters of the time", outsider);
            tickHunter(half / 2, outsider);
            checkLayers(0, "the outsider, at the whole time", outsider);
        } finally {
            stage.restore();
        }
        context.complete();
    }

    // ---- Drivers / 驱动 ----

    /**
     * The right-click's real entry: the server's use-item handling, Fabric's use-item event first, which puts the
     * returned stack in the hand.
     * 右键的真实入口：服务端的使用物品处理，先经过 Fabric 的使用物品事件，并把返回的物品堆放回手中。
     */
    private static ActionResult rightClick(Stage stage, ServerPlayerEntity player) {
        return player.interactionManager.interactItem(player, stage.world, player.getMainHandStack(), Hand.MAIN_HAND);
    }

    /**
     * A right-click on {@code target} as the interact packets carry it: Fabric's use-entity event, which must leave it
     * alone, then vanilla's {@code PlayerEntity.interact}, which hands it to the held item's {@code useOnEntity}.
     * 按交互数据包的方式右键 {@code target}：先经过 Fabric 的使用实体事件（必须放行），再经过原版的
     * {@code PlayerEntity.interact}，由它交给手中物品的 {@code useOnEntity}。
     */
    private static ActionResult fitOnto(Stage stage, ServerPlayerEntity user, ServerPlayerEntity target) {
        ActionResult event = UseEntityCallback.EVENT.invoker().interact(user, stage.world, Hand.MAIN_HAND, target,
                new EntityHitResult(target));
        check(event == ActionResult.PASS, "no use-entity listener takes the right-click on a player: " + event);
        // As Entity: with a player argument Java would pick Entity.interact(PlayerEntity, Hand), the target side.
        // 以 Entity 传入：参数是玩家时 Java 会选中 Entity.interact(PlayerEntity, Hand)，即被交互一方的回调。
        return user.interact((Entity) target, Hand.MAIN_HAND);
    }

    private static void tickOrthopedist(ServerPlayerEntity... players) {
        for (ServerPlayerEntity player : players) {
            OrthopedistPlayerComponent.KEY.get(player).serverTick();
        }
    }

    private static void tickHunter(int ticks, ServerPlayerEntity... players) {
        for (int tick = 0; tick < ticks; tick++) {
            for (ServerPlayerEntity player : players) {
                HunterPlayerComponent.KEY.get(player).serverTick();
            }
        }
    }

    private static void hold(ServerPlayerEntity player, ItemStack stack) {
        player.getInventory().selectedSlot = 0;
        player.getInventory().setStack(0, stack);
        check(player.getMainHandStack() == stack, "the player holds " + stack);
    }

    // ---- Checks / 检查 ----

    /**
     * With {@code bonus}, the one Exoskeleton modifier on Wathe's max sprint time: +2 of the base
     * ({@code ADD_MULTIPLIED_BASE}), three times the base in all; without, no such modifier.
     * {@code bonus} 为真时，Wathe 体力上限属性上恰有外骨骼的那一个修饰符：基础值的 +2（{@code ADD_MULTIPLIED_BASE}），合计为
     * 基础值的三倍；为假时没有该修饰符。
     */
    private static void checkStamina(ServerPlayerEntity player, boolean bonus, String what) {
        EntityAttributeInstance stamina = player.getAttributeInstance(WatheAttributes.MAX_SPRINT_TIME);
        check(stamina != null, what + ": a player has Wathe's max sprint time");
        EntityAttributeModifier modifier = stamina.getModifier(ExoskeletonService.STAMINA_MODIFIER_ID);
        if (!bonus) {
            check(modifier == null, what + ": no Exoskeleton stamina expected, but " + modifier);
            return;
        }
        check(modifier != null && modifier.value() == 2.0D
                        && modifier.operation() == EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE,
                what + ": the Exoskeleton stamina is " + modifier + ", expected +2 of the base");
        check(stamina.getValue() == stamina.getBaseValue() * 3.0D,
                what + ": the maximum is " + stamina.getValue() + " for a base of " + stamina.getBaseValue());
    }

    private static void checkLayers(int expected, String what, ServerPlayerEntity... players) {
        for (ServerPlayerEntity player : players) {
            int layers = HunterPlayerComponent.KEY.get(player).getFractureLayers();
            check(layers == expected, what + ": " + player.getGameProfile().getName() + " has " + layers
                    + " fracture layers, expected " + expected);
        }
    }

    // ---- Harness (see AnyHolderFiveItemsGameTest) / 测试支架（见 AnyHolderFiveItemsGameTest） ----

    /**
     * A faked round and its cast; it runs from {@link #begin}. Everything it changes is put back in {@link #restore}:
     * the round status, the roles, profiles and deaths of its players, the health-mode switch and the round clock, and
     * its players leave the world.
     * 一场伪造的对局及其参与者，自 {@link #begin} 起进行。它改动的一切都在 {@link #restore} 中恢复：对局状态、其玩家的身份、档案
     * 与死亡记录、血量模式开关与对局时钟，其玩家也会离开世界。
     */
    private static final class Stage {
        final ServerWorld world;
        final GameWorldComponent game;
        /** Feet of a player at the middle of the test structure. / 位于测试结构中央的玩家脚底位置。 */
        final Vec3d centre;
        private final HealthModeComponent mode;
        private final GameTimeComponent clock;
        private final List<ServerPlayerEntity> cast = new ArrayList<>();
        private final GameWorldComponent.GameStatus statusBefore;
        private final boolean modeBefore;
        private final int timeBefore;

        Stage(TestContext context, boolean healthMode) {
            world = context.getWorld();
            game = GameWorldComponent.KEY.get(world);
            mode = HealthModeComponent.KEY.get(world.getServer().getScoreboard());
            clock = GameTimeComponent.KEY.get(world);
            statusBefore = game.getGameStatus();
            modeBefore = mode.isEnabled();
            timeBefore = clock.getTime();
            centre = Vec3d.ofBottomCenter(context.getAbsolutePos(new BlockPos(4, 2, 4)));
            // See BodyDamageGameTest.Round: a test may start inside the fade of Wathe's own stop at server start.
            // 见 BodyDamageGameTest.Round：测试可能在服务器启动时 Wathe 自身停止流程的淡出期间开始。
            if (statusBefore == GameWorldComponent.GameStatus.STOPPING && game.getRoles().isEmpty()) {
                game.setGameStatus(GameWorldComponent.GameStatus.INACTIVE);
            }
            check(!game.isRunning(), "no round runs when a test starts: " + statusBefore);
            mode.setEnabled(healthMode);
        }

        /**
         * A player standing {@code east} / {@code south} of the centre and in the world; with a {@code role} a
         * participant of the round, without one an outsider.
         * 一名站在中央以东 {@code east}、以南 {@code south} 处并位于世界中的玩家；给出 {@code role} 时是对局参与者，否则是局外人。
         */
        ServerPlayerEntity join(String name, @Nullable Role role, double east, double south,
                                @Nullable List<String> heard) {
            ServerPlayerEntity player = newPlayer(world, name, heard);
            player.setPosition(centre.add(east, 0.0, south));
            cast.add(player);
            if (role != null) {
                game.addRole(player, role);
            }
            check(world.spawnEntity(player) && world.getPlayers().contains(player), name + " is in the world");
            return player;
        }

        void begin() {
            game.setGameStatus(GameWorldComponent.GameStatus.ACTIVE);
            for (ServerPlayerEntity player : cast) {
                check(GameFunctions.isPlayerPlayingAndAlive(player) == game.hasAnyRole(player.getUuid()),
                        "the faked round counts exactly its participants as alive");
            }
        }

        /** Brings a killed participant back, in survival. / 让被杀的参与者以生存模式回到对局。 */
        void revive(ServerPlayerEntity player) {
            ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
            player.changeGameMode(GameMode.SURVIVAL);
            check(GameFunctions.isPlayerPlayingAndAlive(player) && !player.isSpectator(), "the player is alive again");
        }

        void restore() {
            for (ServerPlayerEntity player : cast) {
                UUID uuid = player.getUuid();
                game.getRoles().remove(uuid);
                game.getGameProfiles().remove(uuid);
                ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(uuid);
                player.remove(Entity.RemovalReason.DISCARDED);
            }
            if (game.getGameStatus() != statusBefore) {
                game.setGameStatus(statusBefore);
            }
            mode.setEnabled(modeBefore);
            if (clock.getTime() != timeBefore) {
                clock.setTime(timeBefore);
            }
        }
    }

    /**
     * A new server player, connected through a handler that sends nothing; with {@code heard} it also keeps the
     * translation key of every chat or action-bar line it is sent. See {@code BodyDamageGameTest#newPlayer}.
     * 一名新的服务端玩家，经由不发送任何数据的处理器连接；给出 {@code heard} 时还会记下发给它的每条聊天或动作栏文本的翻译键。
     * 见 {@code BodyDamageGameTest#newPlayer}。
     */
    private static ServerPlayerEntity newPlayer(ServerWorld world, String name, @Nullable List<String> heard) {
        UUID uuid = UUID.nameUUIDFromBytes(("sparkdlc-gametest-exoskeleton-" + name).getBytes(StandardCharsets.UTF_8));
        ServerPlayerEntity player = new ServerPlayerEntity(world.getServer(), world, new GameProfile(uuid, name),
                SyncedClientOptions.createDefault());
        new ListeningNetworkHandler(player, heard);
        check(player.networkHandler != null && !player.isSpectator() && !player.isCreative(),
                "a new server player is connected and in survival");
        return player;
    }

    /** Sends nothing; its superclass makes it the player's handler. / 不发送任何数据；其父类会把它设为该玩家的处理器。 */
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
