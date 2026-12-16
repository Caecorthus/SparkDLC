package dev.caecorthus.sparkdlc.merchant;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.block.vending.VendingMachineService;
import dev.caecorthus.sparkdlc.block.vending.VendingPayment;
import dev.caecorthus.sparkdlc.net.BuyFromMerchantC2SPacket;
import dev.caecorthus.sparkdlc.net.MerchantViewS2CPacket;
import dev.caecorthus.sparkdlc.net.SaveMerchantC2SPacket;
import dev.caecorthus.sparkdlc.net.VendingMachineViewS2CPacket;
import dev.caecorthus.sparkdlc.round.interaction.MapInteractionLock;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * A merchant on the server: the click that opens its shop or its editor, the purchase and the save. Who may edit and
 * buy, what a purchase costs and how the goods are handed over are the vending machine's rules
 * ({@link VendingMachineService}); this class only finds the mob again and checks that the player reaches it.
 * 服务端的商人：打开商店或编辑界面的那次点击、购买与保存。谁能编辑与购买、购买如何扣费、货品如何交付，都是售货机的规则
 * （{@link VendingMachineService}）；本类只负责重新找到该生物并校验玩家够得到它。
 */
public final class MerchantService {
    /** Extra reach past the entity interaction range, as for the vending machine. / 实体交互距离之外的额外距离，与售货机相同。 */
    public static final double REACH_SLACK = 1.0;

    /** After the default phase: every lock on a player's clicks answers first. / 在默认阶段之后：对玩家点击的所有锁定都先作答。 */
    private static final Identifier SHOP_PHASE = SparkDLC.id("merchant_shop");

    private MerchantService() {
    }

    public static void register() {
        UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, SHOP_PHASE);
        UseEntityCallback.EVENT.register(SHOP_PHASE, MerchantService::onUseEntity);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(MerchantService::allowDamage);
        MapInteractionLock.registerGameplayEntity(MerchantComponent::isMerchant);
        MerchantReplay.register();
    }

    /**
     * Both sides. A click on a merchant is always taken, so neither vanilla trading nor the dialog of an NPC mod
     * opens. On the client the accepted main hand sends the {@code interactAt} packet alone; the server opens a
     * screen for that packet (the one with a hit result) and swallows the plain {@code interact} one, so one click
     * opens one screen. Only an editor who sneaks with an item in hand reaches the mob itself, for an NPC mod's wand
     * or a name tag.
     * 两端都会执行。对商人的点击总会被接下，因此原版交易与 NPC 模组自己的对话都不会打开。客户端上被接受的主手点击只发送
     * {@code interactAt} 数据包；服务端为这个数据包（带命中结果的那个）打开界面，并吞掉普通的 {@code interact} 数据包，因此一次点击
     * 只打开一个界面。只有手持物品潜行的编辑者才会点到生物本身，供 NPC 模组的魔杖或命名牌使用。
     */
    private static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity,
                                            @Nullable EntityHitResult hit) {
        if (player.isSpectator() || !MerchantComponent.isMerchant(entity)) {
            return ActionResult.PASS;
        }
        boolean editing = player.isSneaking() && VendingMachineService.mayEdit(player);
        if (editing && !player.getMainHandStack().isEmpty()) {
            return ActionResult.PASS;
        }
        if (player instanceof ServerPlayerEntity user && hand == Hand.MAIN_HAND && hit != null) {
            send(user, (MobEntity) entity, editing
                    ? VendingMachineViewS2CPacket.Mode.OPEN_EDITOR : VendingMachineViewS2CPacket.Mode.OPEN_SHOP, null);
        }
        return ActionResult.SUCCESS;
    }

    /**
     * Nothing in a round hurts a merchant. An NPC mod may decide about damage by its own settings instead of the
     * vanilla invulnerable flag a binding sets, so the rule of that flag is asked again here, with its exceptions: a
     * creative player, the void and {@code /kill}.
     * 对局中的任何东西都伤不了商人。NPC 模组可能按自己的设置、而不是绑定时设置的原版无敌标记来决定是否受伤，因此这里再次按该标记的规则
     * 判断，例外也与之相同：创造模式玩家、虚空与 {@code /kill}。
     */
    private static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
        return !MerchantComponent.isMerchant(entity) || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.isSourceCreativePlayer();
    }

    /** Opens the editor of {@code mob}; false when {@code player} may not edit it or does not reach it. / 打开 {@code mob} 的编辑界面；{@code player} 无权编辑或够不到它时返回 false。 */
    public static boolean openEditor(ServerPlayerEntity player, MobEntity mob) {
        if (!VendingMachineService.mayEdit(player) || reachable(player, mob.getId()) == null) {
            return false;
        }
        send(player, mob, VendingMachineViewS2CPacket.Mode.OPEN_EDITOR, null);
        return true;
    }

    public static void save(ServerPlayerEntity player, SaveMerchantC2SPacket payload) {
        MobEntity mob = reachable(player, payload.entityId());
        if (mob != null && VendingMachineService.mayEdit(player)) {
            VendingMachineService.savePage(player, MerchantComponent.KEY.get(mob), payload.start(), payload.total(),
                    payload.page());
        }
    }

    /** One purchase, answered with a refreshed shop view that carries the result. / 一次购买，以携带结果的刷新商店视图作答。 */
    public static void buy(ServerPlayerEntity player, BuyFromMerchantC2SPacket payload) {
        MobEntity mob = reachable(player, payload.entityId());
        if (mob == null) {
            return;
        }
        VendingMachineService.Result result = VendingMachineService.purchase(player, MerchantComponent.KEY.get(mob),
                payload.slot(), payload.expected());
        if (result.success() && !VendingMachineService.buysForFree(player)) {
            MerchantReplay.record(player, payload.slot(), payload.expected());
        }
        send(player, mob, VendingMachineViewS2CPacket.Mode.REFRESH_SHOP, result.notice());
    }

    /** The living merchant with this network id in the player's own world and within reach, or null. / 玩家所在世界中、够得到的、该网络 id 的存活商人；没有则为 null。 */
    @Nullable
    private static MobEntity reachable(ServerPlayerEntity player, int entityId) {
        return player.getServerWorld().getEntityById(entityId) instanceof MobEntity mob && mob.isAlive()
                && MerchantComponent.isMerchant(mob) && player.canInteractWithEntity(mob, REACH_SLACK) ? mob : null;
    }

    private static void send(ServerPlayerEntity player, MobEntity mob, VendingMachineViewS2CPacket.Mode mode,
                             @Nullable Text notice) {
        ServerPlayNetworking.send(player, new MerchantViewS2CPacket(mob.getId(), mode,
                MerchantComponent.KEY.get(mob).offers(), VendingPayment.balances(player), Optional.ofNullable(notice)));
    }
}
