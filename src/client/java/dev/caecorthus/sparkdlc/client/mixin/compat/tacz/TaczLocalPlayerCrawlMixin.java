package dev.caecorthus.sparkdlc.client.mixin.compat.tacz;

import dev.caecorthus.sparkdlc.client.compat.tacz.TaczLocalCrawl;
import dev.caecorthus.sparkdlc.client.item.staticrope.PowerAscenderClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * TACZ Refabricated's prone position (its crawl) is not available while the local player's power ascender is clipped
 * onto a static rope (owner 2026-12-05, to keep the two from fighting over the body: the rope steers a standing
 * player, the crawl forces the swimming pose). Every way in, the crawl key and the controller button alike, ends in
 * {@code LocalPlayerCrawl.crawl(true)}; here that call does nothing while clipped, with no message: the key is simply
 * dead. {@code crawl(false)} always passes, so standing up is never blocked. A crawl that was already on when the
 * player clipped on is ended by {@code PowerAscenderClient}, and the server enforces the same rule by itself.
 *
 * <p>The same refusal holds in a round of a mode without prone ({@code compat.tacz.TaczCrawlModes}: murder, owner
 * 2026-12-07); there a crawl already on is ended by {@code TaczCrawl}'s client tick.
 * 不能趴下的模式的对局中（{@code compat.tacz.TaczCrawlModes}：谋杀模式，所有者 2026-12-07）同样拒绝；已有的趴下由
 * {@code TaczCrawl} 的客户端 tick 结束。</p>
 *
 * <p>Not a public API of TACZ: {@code @Pseudo}, {@code remap = false}, {@code require = 0}. Without TACZ, or with a
 * renamed seam, nothing is applied.</p>
 *
 * 本地玩家的动力爬绳器扣在静力绳上时，TACZ Refabricated 的趴下（它的 crawl）不可用（所有者 2026-12-05，避免两者争抢身体：绳索驱动的
 * 是站立的玩家，趴下则强制游泳姿态）。所有入口（趴下键与手柄按键）最终都调用 {@code LocalPlayerCrawl.crawl(true)}；扣绳期间这里让
 * 该调用什么都不做，也不给提示：按键直接无效。{@code crawl(false)} 始终放行，因此起身永远不会被拦。扣绳之前就已趴下的情况由
 * {@code PowerAscenderClient} 结束，服务端也会独立执行同一条规则。
 *
 * <p>并非 TACZ 的公开 API：{@code @Pseudo}、{@code remap = false}、{@code require = 0}。没有 TACZ 或接缝改名时什么都不应用。</p>
 */
@Pseudo
@Mixin(targets = "com.tacz.guns.client.gameplay.LocalPlayerCrawl", remap = false)
public abstract class TaczLocalPlayerCrawlMixin {
    @Inject(method = "crawl(Z)V", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void sparkdlc$noCrawlOnStaticRope(boolean isCrawl, CallbackInfo ci) {
        if (isCrawl && (PowerAscenderClient.isClipped() || TaczLocalCrawl.forbiddenByMode())) {
            ci.cancel();
        }
    }
}
