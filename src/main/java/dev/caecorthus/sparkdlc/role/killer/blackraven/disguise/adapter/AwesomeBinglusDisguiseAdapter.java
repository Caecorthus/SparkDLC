package dev.caecorthus.sparkdlc.role.killer.blackraven.disguise.adapter;

import dev.doctor4t.wathe.index.WatheItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * Disguise parity surface of Awesome Binglus: good-role money and the kit. NoellesRoles force-disables the role, so
 * it normally never reaches the pool; the adapter still mirrors its kit exactly.
 * Binglus 的伪装对等面：好人职业金币与开局物品。诺艾尔职业会强制禁用该职业，因此通常不会进入列表；适配器仍逐一复刻其
 * 物品。
 */
public final class AwesomeBinglusDisguiseAdapter implements BlackRavenDisguiseAdapter {
    public static final Identifier ROLE_ID = Identifier.of("noellesroles", "awesome_binglus");
    /** NoellesRoles gives sixteen separate default notes. / 诺艾尔职业逐张发放 16 张默认便条。 */
    static final int NOTE_COUNT = 16;

    @Override
    public Identifier roleId() {
        return ROLE_ID;
    }

    /** The copied role has the shared good-role money (owner 2026-12-16). / 被扮演的职业使用好人职业金币（所有者 2026-12-16）。 */
    @Override
    public boolean moneyVisible() {
        return true;
    }

    @Override
    public DisguiseTaskReward taskReward() {
        return DisguiseTaskReward.ROLE_ECONOMY_GOOD_ROLE;
    }

    /** Replica of NoellesRoles' RoleAssigned AWESOME_BINGLUS kit. / 复刻诺艾尔职业 RoleAssigned Binglus 开局物品。 */
    @Override
    public List<ItemStack> firstKit(ServerPlayerEntity player) {
        List<ItemStack> kit = new ArrayList<>(NOTE_COUNT);
        for (int i = 0; i < NOTE_COUNT; i++) {
            kit.add(WatheItems.NOTE.getDefaultStack());
        }
        return List.copyOf(kit);
    }
}
