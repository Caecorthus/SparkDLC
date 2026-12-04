package dev.caecorthus.sparkdlc.role.civilian.orthopedist;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentProvider;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

/**
 * Independent Orthopedist state: owner-private cooldown plus viewer-safe Bone Setting visibility. Every player has
 * this component, so its server tick also keeps the Exoskeleton's stamina modifier in step with the worn item (the
 * wearer can be anyone). Until 2026-12-04 it counted fitted Exoskeleton layers, saved as {@code ExoskeletonLayers};
 * the item in the legs slot replaced them, and that key is no longer read or written.
 * 骨科大夫的独立状态：本人私有冷却，以及可安全同步给骨科大夫观察者的正骨标记。每名玩家都有本组件，因此它的服务端每刻也让外骨骼
 * 的体力修饰符与穿着的物品保持一致（穿戴者可以是任何人）。2026-12-04 之前它记录装上的外骨骼层数，存为
 * {@code ExoskeletonLayers}；腿部槽里的物品取代了层数，该键不再读写。
 */
public final class OrthopedistPlayerComponent
        implements AutoSyncedComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<OrthopedistPlayerComponent> KEY = ComponentRegistry.getOrCreate(
            OrthopedistRules.ROLE_ID,
            OrthopedistPlayerComponent.class
    );

    private final PlayerEntity player;
    private int cooldownTicks;
    private boolean boneSettingActive;
    /**
     * Whether the stamina modifier was last written as in effect; null = not written yet (a new entity, or loaded
     * data), so the next server tick writes it.
     * 上一次写入体力修饰符时是否生效；null 表示尚未写入（新实体或刚读档），下一个服务端刻会写入。
     */
    private Boolean appliedExoskeleton;

    public OrthopedistPlayerComponent(PlayerEntity player) {
        this.player = player;
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    public void setCooldownTicks(int ticks) {
        cooldownTicks = Math.max(0, ticks);
        sync();
    }

    public boolean hasBoneSettingActive() {
        return boneSettingActive;
    }

    public void assignForRole(Role role) {
        setCooldownTicks(isOrthopedist(role) ? OrthopedistRules.INITIAL_COOLDOWN_TICKS : 0);
    }

    public void refreshBoneSettingState() {
        updateBoneSettingState(player.hasStatusEffect(OrthopedistEffects.boneSetting()));
    }

    /**
     * Death, reset and round end, for every player whatever the role. The Exoskeleton is not touched: it is an item,
     * and the server tick takes its modifier off once it no longer takes effect.
     * 死亡、重置与对局结束时对每名玩家执行，与职业无关。不碰外骨骼：它是物品，不再生效后由服务端每刻卸下其修饰符。
     */
    public void clear() {
        cooldownTicks = 0;
        boneSettingActive = false;
        player.removeStatusEffect(OrthopedistEffects.boneSetting());
        sync();
    }

    /**
     * Client-only: forgets observer data synced while the local player acted as an Orthopedist. No sync and no
     * status-effect change; the server copy is untouched and a later sync overwrites this again.
     * 仅客户端：清除本地玩家扮演骨科大夫期间同步来的观察数据。不触发同步、不改动状态效果；服务端数据不受影响，后续同步会再次覆盖。
     */
    public void clearObserverViewOnClient() {
        if (!player.getWorld().isClient) {
            return;
        }
        cooldownTicks = 0;
        boneSettingActive = false;
    }

    @Override
    public void serverTick() {
        if (cooldownTicks > 0) {
            cooldownTicks--;
            if ((cooldownTicks == 0 || cooldownTicks % 20 == 0) && player instanceof ServerPlayerEntity owner
                    && owner.networkHandler != null) {
                // Observers only read the Bone Setting bit, which every write syncs to all (and every new observer gets a
                // full resend); the countdown checkpoint goes to the owner alone.
                // 观察者只读取正骨标记，而每次写入都会同步给所有人（新观察者也会收到补发）；倒计时校准只发给本人。
                KEY.syncWith(owner, (ComponentProvider) owner);
            }
        }
        refreshBoneSettingState();
        tickExoskeleton();
    }

    /**
     * Rewrites the stamina modifier when it is out of step with {@link ExoskeletonService#takesEffect}: put on, taken
     * off, the wearer died or the round ended, and after a load (the temporary modifier is gone, the worn item is back).
     * 体力修饰符与 {@link ExoskeletonService#takesEffect} 不一致时重写：穿上、卸下、穿戴者死亡或对局结束，以及读档之后（临时
     * 修饰符已消失，穿着的物品已恢复）。
     */
    private void tickExoskeleton() {
        boolean inEffect = ExoskeletonService.takesEffect(player);
        if (appliedExoskeleton == null || appliedExoskeleton != inEffect) {
            ExoskeletonService.writeStaminaModifier(player, inEffect);
            appliedExoskeleton = inEffect;
        }
    }

    @Override
    public void clientTick() {
        if (cooldownTicks > 0) {
            cooldownTicks--;
        }
    }

    @Override
    public boolean shouldSyncWith(ServerPlayerEntity recipient) {
        if (recipient == player) {
            return true;
        }
        // Widened by the Black Raven acting overlay; getRole stays raw. / 黑羽鸦扮演覆盖层会放宽此判定；getRole 仍为真实身份。
        return GameWorldComponent.KEY.get(recipient.getWorld()).isRole(recipient, SparkDlcRoles.orthopedist());
    }

    /**
     * Only the component owner receives cooldown data; Orthopedist observers receive the public effect bit only.
     * 只有组件本人会收到冷却；其他骨科大夫观察者仅收到公开的正骨标记。
     */
    @Override
    public void writeSyncPacket(RegistryByteBuf buf, ServerPlayerEntity recipient) {
        boolean includeCooldown = recipient == player;
        buf.writeBoolean(includeCooldown);
        if (includeCooldown) {
            buf.writeVarInt(cooldownTicks);
        }
        buf.writeBoolean(boneSettingActive);
    }

    @Override
    public void applySyncPacket(RegistryByteBuf buf) {
        boolean includesCooldown = buf.readBoolean();
        cooldownTicks = includesCooldown ? Math.max(0, buf.readVarInt()) : 0;
        boneSettingActive = buf.readBoolean();
    }

    @Override
    public void writeToNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        if (cooldownTicks > 0) {
            tag.putInt("CooldownTicks", cooldownTicks);
        }
    }

    @Override
    public void readFromNbt(@NotNull NbtCompound tag, RegistryWrapper.WrapperLookup registryLookup) {
        cooldownTicks = tag.contains("CooldownTicks", NbtElement.NUMBER_TYPE)
                ? Math.max(0, tag.getInt("CooldownTicks"))
                : 0;
        boneSettingActive = false;
        // A former "ExoskeletonLayers" key (fitted layers, before 2026-12-04) is ignored: the worn item replaced it.
        // 旧的 "ExoskeletonLayers" 键（2026-12-04 之前装上的层数）被忽略：穿着的物品取代了它。
        appliedExoskeleton = null;
    }

    private void updateBoneSettingState(boolean active) {
        if (active == boneSettingActive) {
            return;
        }
        boneSettingActive = active;
        sync();
    }

    private void sync() {
        KEY.sync(player);
    }

    private static boolean isOrthopedist(Role role) {
        return role != null && OrthopedistRules.ROLE_ID.equals(role.identifier());
    }
}
