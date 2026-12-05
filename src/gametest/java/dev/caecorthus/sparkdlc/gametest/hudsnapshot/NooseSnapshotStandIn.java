package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.impl.event.interaction.FakePlayerNetworkHandler;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.stat.Stat;

/**
 * The other player of the noose scenes: a server player without a client, like Fabric's {@code FakePlayer}, but one
 * that can ride ({@code FakePlayer.startRiding} always refuses, and a Noose victim rides the noose). It reuses Fabric's
 * packet-swallowing network handler, never moves on its own (its tick does nothing, as a {@code FakePlayer}'s; riding
 * still places it under the knot every tick), and takes no damage.
 * 套绳场景中的另一名玩家：与 Fabric 的 {@code FakePlayer} 一样是没有客户端的服务端玩家，但它可以骑乘（{@code FakePlayer.startRiding}
 * 一律拒绝，而套绳受害者正是骑乘在套绳上）。它复用 Fabric 吞掉所有数据包的网络处理器，自己从不移动（tick 什么都不做，与
 * {@code FakePlayer} 相同；骑乘仍会每 tick 把它放到绳结下方），也不受伤害。
 */
final class NooseSnapshotStandIn extends ServerPlayerEntity {
    NooseSnapshotStandIn(ServerWorld world, GameProfile profile) {
        super(world.getServer(), world, profile, SyncedClientOptions.createDefault());
        this.networkHandler = new FakePlayerNetworkHandler(this);
    }

    @Override
    public void tick() {
    }

    @Override
    public void increaseStat(Stat<?> stat, int amount) {
    }

    @Override
    public void resetStat(Stat<?> stat) {
    }

    @Override
    public boolean isInvulnerableTo(DamageSource damageSource) {
        return true;
    }
}
