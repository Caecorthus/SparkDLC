package dev.caecorthus.sparkdlc.mixin.wathe;

import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsShop;
import dev.caecorthus.sparkdlc.item.m67.M67ShopService;
import dev.caecorthus.sparkdlc.item.staticrope.StaticRopeService;
import dev.caecorthus.sparkdlc.role.civilian.bartender.BartenderShopService;
import dev.caecorthus.sparkdlc.role.killer.bomber.drone.DroneShopService;
import dev.caecorthus.sparkdlc.role.civilian.perfumer.PerfumerShopService;
import dev.caecorthus.sparkdlc.sabotage.SabotageShopFilter;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.doctor4t.wathe.util.ShopEntry;
import dev.doctor4t.wathe.util.ShopUtils;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = ShopUtils.class, remap = false)
public abstract class FinalShopEntriesMixin {
    // Append after all provider listeners (including list-clearing shops), respecting their final grenade
    // permissions. The Bartender buff first rewrites the Bartender list in place (prices, spices after the
    // special spice), then the Perfumer kit (real Perfumer only), then M67, then the bomb drone (real Bomber only);
    // purchases resolve by index, so every step must give the same answer on client and server. Also feeds
    // round-start stock (initializeShopsForPlayers).
    // The tablet is no longer sold (granted by TabletShopService), so it never appears here.
    // 在提供方所有监听器（包括会清空列表的商店）之后追加，遵守最终的手雷购买权限。先由酒保增强就地改写酒保列表
    // （价格、特调香料后的两种调料），再追加调香师道具（仅真实调香师），然后 M67，最后炸弹无人机（仅真实炸弹客）；
    // 购买按下标解析，因此每一步在客户端与服务端必须结果一致。
    // 开局库存初始化同样经过此处。平板已不再出售（由 TabletShopService 发放），因此不会出现在这里。
    @ModifyReturnValue(method = "getShopEntriesForPlayer", at = @At("RETURN"))
    private static List<ShopEntry> sparkdlc$appendM67(
            List<ShopEntry> original, @Local(argsOnly = true) PlayerEntity player
    ) {
        // The blackout entry goes first: lights sabotage now lives in the tablet. / 先移除停电条目：灯光破坏已移到平板。
        // The static rope deployer goes last (every killer but a Conscience one), so no earlier index moves.
        // 包芯静力绳放置器排在最后（除带善良者外的所有杀手），此前的下标都不变。
        // The Handcuffs go after it (every Team Jiahao and police role), again moving no earlier index.
        // 手铐排在它之后（所有嘉豪阵营与警职职业），同样不改变此前的下标。
        return HandcuffsShop.appendToFinalEntries(player, StaticRopeService.appendToFinalEntries(player,
                DroneShopService.appendToFinalEntries(player, M67ShopService.appendToFinalEntries(player,
                        PerfumerShopService.appendToFinalEntries(player, BartenderShopService.applyToFinalEntries(
                                SabotageShopFilter.withoutBlackout(original)))))));
    }
}
