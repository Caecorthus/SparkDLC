package dev.caecorthus.sparkdlc.client.input.gun;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.client.config.SparkDlcClientSettings;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.agmas.noellesroles.ModItems;
import org.jetbrains.annotations.Nullable;

/**
 * Routes the trigger of the four covered guns to the left button while the client setting says so, and leaves every
 * other item and click untouched (owner 2026-12-05): the revolver and the derringer (Wathe), the Hunter's double-barrel
 * shotgun and the Demon Hunter's pistol. A left click calls the item's own client-side {@code use}, so the shot, its
 * hand particle, its pitch kick, the per-gun reach and the empty-derringer rule stay exactly the item's; the right button
 * is blocked only at {@code interactItem}, after the block and entity interactions had their turn, so a right click on a
 * door opens it instead of shooting.
 * 客户端设置打开时，把该设置覆盖的四把枪的扳机改到左键，其余物品与点击一概不碰（所有者 2026-12-05）：左轮与德林加（Wathe）、
 * 猎人霰弹枪与猎魔枪。左键调用物品自己的客户端 {@code use}，因此射击、手上火花、抬枪后坐、各枪自己的射程以及空膛德林加的规则
 * 都仍是物品自己的；右键只在 {@code interactItem} 处被拦，即方块与实体交互都已经试过之后，所以对着门右键会开门而不是开枪。
 */
public final class GunFireController {
    private GunFireController() {
    }

    /**
     * Whether this stack is one of the four guns the setting covers. The list is explicit on purpose: every other gun in
     * the game keeps the button behaviour it ships with.
     * 该物品是否属于设置覆盖的四把枪。名单刻意写成显式列表：其余任何枪械都保留它自带的开火按键。
     */
    public static boolean isCoveredGun(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        return stack.isOf(WatheItems.REVOLVER)
                || stack.isOf(WatheItems.DERRINGER)
                || stack.isOf(SparkDlcItems.doubleBarrelShotgun())
                || stack.isOf(ModItems.DEMON_HUNTER_PISTOL);
    }

    public static boolean leftClickEnabled() {
        return SparkDlcClientSettings.leftClickGunFire();
    }

    /**
     * Fires on a left click when the switch is on. Returns true when the click was consumed, so the caller cancels the
     * attack: a covered gun must not swing at, mine or hit anything with the left button in this mode.
     * 开关打开时在左键开火。返回 true 表示这次点击已被消费，调用方随即取消攻击：该模式下被覆盖的枪既不挥击、不挖也不打人。
     */
    public static boolean fireOnLeftClick(MinecraftClient client) {
        ClientPlayerEntity player = client == null ? null : client.player;
        if (player == null || client.world == null || client.interactionManager == null || client.currentScreen != null) {
            return false;
        }
        if (player.isSpectator() || !GunFireModeRules.leftClickFires(leftClickEnabled(), isCoveredGun(player.getMainHandStack()))) {
            return false;
        }
        // The item's own client-side use: identical to what a right click ran in the former versions.
        // 物品自己的客户端 use：与旧版本右键跑的是同一条路径。
        player.getMainHandStack().use(client.world, player, Hand.MAIN_HAND);
        return true;
    }

    /** Whether a right click must be left to the doors: only when the switch is on and a covered gun is in the main hand. / 右键是否必须留给门：仅当开关打开且主手是覆盖的枪。 */
    public static boolean suppressesRightClickItemUse(@Nullable PlayerEntity player) {
        if (player == null) {
            return false;
        }
        return GunFireModeRules.suppressesRightClickFire(leftClickEnabled(), isCoveredGun(player.getMainHandStack()));
    }
}
