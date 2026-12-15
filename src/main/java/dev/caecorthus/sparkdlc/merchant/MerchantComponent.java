package dev.caecorthus.sparkdlc.merchant;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.block.vending.VendingOffer;
import dev.caecorthus.sparkdlc.block.vending.VendingStock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;

import java.util.List;

/**
 * A mob that keeps a shop: whether it is bound, and the goods it sells ({@link VendingOffer}, saved as a vending
 * machine saves them). It sits on every {@link MobEntity}, so a vanilla villager and an NPC of any other mod are bound
 * the same way, and it is part of the entity's own NBT, so a copy of the map carries its merchants. An unbound mob
 * saves nothing. Only the bound flag is synced: the click has to be answered on the client too, while the goods are
 * sent with the screen that shows them.
 * <p>
 * 经营商店的生物：它是否已绑定，以及它出售的货品（{@link VendingOffer}，存档形式与售货机相同）。它挂在每个 {@link MobEntity}
 * 上，因此原版村民与任何其他模组的 NPC 用同一种方式绑定；它属于实体自身的 NBT，因此地图副本会带上商人。未绑定的生物什么都不保存。
 * 只同步是否已绑定：点击在客户端也需要作答，而货品随显示它的界面一起发送。
 */
public final class MerchantComponent implements AutoSyncedComponent, VendingStock {
    public static final ComponentKey<MerchantComponent> KEY = ComponentRegistry.getOrCreate(
            SparkDLC.id("merchant"), MerchantComponent.class);

    private static final String STILLED_KEY = "stilled";
    private static final String SHIELDED_KEY = "shielded";

    private final MobEntity mob;
    private boolean bound;
    private List<VendingOffer> offers = List.of();
    /** The binding turned the mob's AI off / made it invulnerable, so unbinding undoes it. / 是绑定关闭了生物的 AI / 让它无敌，因此解除绑定时撤销。 */
    private boolean stilled;
    private boolean shielded;

    public MerchantComponent(MobEntity mob) {
        this.mob = mob;
    }

    /** Both sides. / 两端均可调用。 */
    public static boolean isMerchant(@Nullable Entity entity) {
        return entity instanceof MobEntity mob && KEY.get(mob).bound;
    }

    /**
     * Server: makes the mob a merchant that stays where it stands: it never despawns and nothing in a round can hurt
     * it. A vanilla mob also loses its AI, and with it falling and being pushed; another mod's NPC keeps its own.
     * 服务端：让该生物成为留在原地的商人：不会消失，对局中的任何东西都伤不了它。原版生物还会失去 AI，也就不再下落或被推动；
     * 其他模组的 NPC 保留自己的 AI。
     */
    void bind() {
        if (bound) {
            return;
        }
        bound = true;
        mob.setPersistent();
        if (mob instanceof WanderingTraderEntity trader) {
            // Its own timer removes a naturally spawned trader whatever else keeps it. / 自然生成的流浪商人会被它自己的计时器移除，与持久化无关。
            trader.setDespawnDelay(0);
        }
        shielded = !mob.isInvulnerable();
        mob.setInvulnerable(true);
        stilled = !mob.isAiDisabled() && Registries.ENTITY_TYPE.getId(mob.getType()).getNamespace()
                .equals(Identifier.DEFAULT_NAMESPACE);
        if (stilled) {
            mob.setAiDisabled(true);
        }
        KEY.sync(mob);
    }

    /** Server: an ordinary mob again, its goods gone. / 服务端：恢复为普通生物，货品清空。 */
    void unbind() {
        bound = false;
        offers = List.of();
        if (shielded) {
            mob.setInvulnerable(false);
        }
        if (stilled) {
            mob.setAiDisabled(false);
        }
        shielded = false;
        stilled = false;
        KEY.sync(mob);
    }

    @Override
    public List<VendingOffer> offers() {
        return offers;
    }

    @Override
    public void setOffers(List<VendingOffer> offers) {
        this.offers = VendingOffer.normalize(offers);
    }

    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        buf.writeBoolean(bound);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        bound = buf.readBoolean();
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (bound) {
            VendingOffer.writeList(tag, offers, registryLookup);
            tag.putBoolean(STILLED_KEY, stilled);
            tag.putBoolean(SHIELDED_KEY, shielded);
        }
    }

    /** Cardinal Components only calls this for a mob whose data has the component, so it is a merchant's. / Cardinal Components 只对数据中带有该组件的生物调用这里，因此它是商人的数据。 */
    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        bound = true;
        offers = VendingOffer.readList(tag, registryLookup);
        stilled = tag.getBoolean(STILLED_KEY);
        shielded = tag.getBoolean(SHIELDED_KEY);
    }
}
