package dev.caecorthus.sparkdlc.client.navigation;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.role.civilian.bear.smoke.occlusion.SmokeOutlineMask;
import dev.caecorthus.sparkdlc.client.sabotage.BlackoutSightClient;
import dev.caecorthus.sparkdlc.navigation.NavigationStatus;
import dev.caecorthus.sparkdlc.navigation.NavigationWorld;
import dev.caecorthus.sparkdlc.navigation.TaskNavigationPackets;
import dev.caecorthus.sparkdlc.role.civilian.blind.BlindRules;
import dev.doctor4t.wathe.block_entity.BeveragePlateBlockEntity;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.OutlineVertexConsumerProvider;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.jetbrains.annotations.Nullable;

/**
 * The owner-only x-ray silhouette of the navigation goal: the bed's two real halves and the food or drink tray
 * with its contents, drawn through the vanilla entity-outline pipeline — the shared outline vertex consumers, the
 * same outline framebuffer, the same blur post chain, the same composite — so the result reads exactly like a
 * glowing entity and the BEAR smoke mask occludes it the same way. Nothing is ever written to the world: no
 * glowing flags, no block changes, no extra entities. Only the local player ever sees any of this; the server
 * sends the goal to the owner alone.
 * 导航目标的仅本人可见穿墙剪影：床的真实两半与食饮托盘连同其内容物，经原版实体描边管线绘制——共享的描边顶点
 * 消费者、同一个描边帧缓冲、同一个模糊后处理链、同一个合成——因此效果与发光实体完全一致，BEAR 烟雾遮罩也以
 * 同样方式遮挡它。世界绝不写入：不设发光标记、不改方块、不生成额外实体。只有本地玩家看得到这一切；服务端
 * 本就只把目标发给本人。
 *
 * <p>The vertex plumbing matters. The shared {@link OutlineVertexConsumerProvider} pairs every outline-capable
 * layer with the plain world buffer, which is exactly right for entities — they render once either way. A block
 * model already rendered by the terrain pass must not write into the plain buffer at all: that pass is already
 * flushed when we run, and anything added now would draw a frame late as a duplicated render. The renderers are
 * therefore fed through a wrapping provider ({@link OutlineOnlyProvider}) that translates whatever layer a
 * renderer asks for into its outline counterpart before touching the shared provider: entity-style layers through
 * their own {@code affectedOutline} mapping (the same mapping vanilla uses for glowing entities), terrain layers
 * — which vanilla never outlines — onto the block-atlas outline layer, and anything untextured onto nothing at
 * all. Only outline-layer vertices ever exist, all of them tagged with the silhouette colour, and the smoke depth
 * hook inside {@code RenderLayer#draw} bounds and depth-tags these draws exactly like entity outlines.</p>
 * 顶点管线是关键所在。共享的 {@link OutlineVertexConsumerProvider} 会把每个可描边图层与普通世界缓冲配对——这对实体
 * 完全正确，因为实体本来就只画一次。而地形渲染已经画过的方块模型绝不能再写入普通缓冲：我们运行时那一批早已冲刷，
 * 现在写入的内容会晚一帧画出来，成为重复渲染。因此渲染器经由一个包装 provider（{@link OutlineOnlyProvider}）供给，
 * 它先把渲染器请求的任意图层翻译成其描边对应层再交给共享 provider：实体风格图层走它们自己的 {@code affectedOutline}
 * 映射（与原版为发光实体所用的映射相同），地形图层——原版从不为它们描边——映射到方块图集的描边层，无纹理图层
 * 直接丢弃。只有描边层顶点存在，全部带上剪影颜色；{@code RenderLayer#draw} 内的烟雾深度钩子会像对待实体描边一样
 * 为这些绘制求界并写入剪影深度。
 *
 * <p>Three seams inside {@code WorldRenderer#render}, all non-cancellable {@code @Inject}s without captured locals —
 * Wathe's {@code @Local} and NoellesRoles' {@code CAPTURE_FAILHARD} share the method and must not notice us:</p>
 * <ul>
 *   <li>HEAD: remembers the pass's camera position and tick counter, decides whether a block silhouette exists
 *   this frame.</li>
 *   <li>right after the entity outlines are flushed ({@code OutlineVertexConsumerProvider#draw}): renders the
 *   goal's real models through the shared outline consumers wrapped as above, then flushes them.</li>
 *   <li>at the destroyProgress boundary, after the (conditional) post chain: when no entity was outlined this
 *   frame vanilla skips the chain entirely, so the silhouette would sit in the framebuffer unblurred and never
 *   composite. Then this module runs the chain itself, bracketed by the same smoke-mask calls the smoke mixin
 *   makes around vanilla's own invocation, and rebinds the main framebuffer exactly as vanilla does. When an
 *   entity outline did run the chain, nothing here repeats it.</li>
 * </ul>
 * {@code WorldRenderer#render} 内的三条接缝，均为不可取消且不捕获局部变量的 {@code @Inject}——Wathe 的 {@code @Local}
 * 与 NoellesRoles 的 {@code CAPTURE_FAILHARD} 都在同一个方法里，绝不能察觉到我们的存在：HEAD 记录本次渲染的相机位置与
 * tick 计数，判断本帧是否存在方块剪影；实体描边冲刷完毕（{@code OutlineVertexConsumerProvider#draw}）之后，立即把目标
 * 的真实模型按上述方式经共享描边消费者渲染并冲刷；destroyProgress 边界、（有条件的）后处理链之后：当本帧没有任何
 * 实体被描边时，原版会整个跳过后处理链，剪影将留在帧缓冲中既不模糊也永不合成。此时本模块自行运行后处理链，并以
 * 烟雾 Mixin 在原版调用两侧所用的同一组烟雾遮罩调用包住它，随后与原版完全一致地重新绑定主帧缓冲。实体描边确实
 * 运行过后处理链时，这里绝不重复。
 */
public final class TaskNavigationOutlines {
    /** Wathe's lobby gold for the silhouette, matching the compass strip and the dust trail. / 剪影用 Wathe 大厅金色。 */
    private static final int GOLD_RED = 0xC5, GOLD_GREEN = 0xA2, GOLD_BLUE = 0x44;
    /**
     * Silhouette colours of the food and drink trays, so several targets on screen tell their tasks apart; the bed
     * keeps the gold. / 进食与饮用托盘的剪影颜色，使同屏的多个目标能按任务区分；床保留金色。
     */
    private static final int EAT_COLOR = 0xA9DF90, DRINK_COLOR = 0x8FCFF0;

    /** Whether this pass carries a block silhouette at all, decided at HEAD. / 本次渲染是否存在方块剪影。 */
    private static boolean armed;
    /** Camera position of the pass, captured at HEAD — parameters of {@code render}, never locals. / 本次渲染的相机位置。 */
    private static double cameraX, cameraY, cameraZ;
    /** The pass's tick counter, for the manual post chain's frame duration. / 本次渲染的 tick 计数器。 */
    private static @Nullable RenderTickCounter passTickCounter;
    /** Geometry reached the outline target this pass. / 本帧几何已写入描边目标。 */
    private static boolean drew;
    /** Vanilla executed the post chain itself this pass (an entity was outlined). / 原版本帧已自行运行后处理链。 */
    private static boolean chainRan;
    /** The per-pass translation provider for the contents; stateless, so one instance serves every frame. / 内容物用的逐帧翻译 provider。 */
    private static final OutlineOnlyProvider OUTLINE_ONLY = new OutlineOnlyProvider();

    /**
     * Extra block-position glow sources beside the navigation's own bed and tray targets, in registration order. A
     * provider is queried at most once per frame on the render thread, answers plain block positions — the real
     * baked model of each is drawn through the same entity-outline post chain, in the provider's colour — and is
     * removed after a single failure, so a broken provider neither spams nor poisons the pass. Registration happens
     * once at client start-up and deliberately survives every session reset; only positions move per frame.
     * 导航自身床与托盘目标之外的额外线框方块 glow 来源，按注册顺序。provider 每帧最多在渲染线程被询问一次，
     * 回答普通方块位置——每个位置的真实烘焙模型经同一实体描边后处理链以其颜色绘制——失败一次即被移除，因此
     * 损坏的 provider 既不刷屏也不毒害本次渲染。注册只在客户端启动时发生一次，有意在会话重置后保留；每帧变化的
     * 只有位置。
     */
    private static final Map<String, ExtraProvider> EXTRA_PROVIDERS = new LinkedHashMap<>();
    /** Positions each provider answered this frame, filled at HEAD and drawn later in the pass. / 各 provider 本帧回答的位置。 */
    private static final List<ExtraFrame> extraFrames = new ArrayList<>();
    /** At most this many positions of one provider are drawn in a frame; the rest are ignored, not queued. / 单个 provider 每帧最多绘制的位置数。 */
    private static final int MAX_EXTRA_POSITIONS = 16;
    /** The native gate of the bed/tray silhouettes, decided at HEAD; extras do not need it. / 床/托盘剪影的原生门槛。 */
    private static boolean nativeArmed;

    private record ExtraProvider(String id, Supplier<List<BlockPos>> targets, int color) {
    }

    private record ExtraFrame(ExtraProvider provider, List<BlockPos> positions) {
    }

    /**
     * Registers one extra glow source: {@code targets} answers the positions to silhouette this frame (empty for
     * none), each drawn as the real baked model of the block actually present there, in {@code color} (0xRRGGBB).
     * The provider must be cheap — it runs on the render thread once per frame at most — must never create entities
     * or load chunks, and stays fully client-side. A duplicate id is a wiring error and fails fast at start-up.
     * 注册一个额外的 glow 来源：{@code targets} 回答本帧要成剪影的位置（空表示没有），每个位置按该处实际存在方块的
     * 真实烘焙模型以 {@code color}（0xRRGGBB）绘制。provider 必须廉价——每帧最多在渲染线程运行一次——绝不创建实体
     * 或加载区块，且完全停留在客户端。重复的 id 属于接线错误，在启动时立即失败。
     */
    public static void registerExtraTargets(String id, Supplier<List<BlockPos>> provider, int color) {
        if (id == null || id.isEmpty() || provider == null) {
            throw new IllegalArgumentException("Invalid outline target provider");
        }
        if (EXTRA_PROVIDERS.putIfAbsent(id, new ExtraProvider(id, provider, color & 0xFFFFFF)) != null) {
            throw new IllegalStateException("Duplicate outline target provider " + id);
        }
    }

    /**
     * A fully opaque white texture used as the outline layer's texture for the solid-fill pass of the block models.
     * The {@code rendertype_outline} fragment shader discards wherever the sampled alpha is exactly zero, and the
     * axis-aligned fence rails of Wathe's drink tray sample rows of their texture sheet that are alpha-zero leftover
     * padding — invisible in the world because the cutout terrain shader discards the same fragments there into
     * dark-on-dark metal, but each hole in the outline target is an edge island the post chain's sobel pass expands
     * into moving golden specks across the silhouette. The RGB of the outline is the modulator times the vertex
     * colour — never the texture — so a texture that can never sample zero alpha fills exactly those holes without
     * touching the outline pipeline or the real model. Only axis-aligned quads go through this fill pass: they are
     * the tray's solid box and fence rails, which define their shape in geometry alone. Tilted quads — the round
     * platter's contour rim and the tray's angled handles — keep the vanilla alpha-preserving pass, so every
     * intentional texture cutout (the transparent corners of the round platter, the handle notches) survives in the
     * silhouette exactly as it does in the world.
     * 方块模型实心填充通道的描边层所用的全不透明白色纹理。{@code rendertype_outline} 片元着色器在采样 alpha 恰为零处
     * 丢弃，而 Wathe 饮品托盘轴对齐的围栏面采样其纹理贴图中 alpha 为零的残留填充行——世界渲染中不可见，因为 cutout
     * 地形着色器在同样的深色金属上丢弃同样的片元，但描边目标中的每个空洞都是后处理链 sobel 程扩展成剪影上移动金色
     * 小点的边缘孤岛。描边的 RGB 是调制器乘顶点色——从来不是纹理——因此一张永远不会采样到零 alpha 的纹理在不触碰
     * 描边管线与真实模型的前提下恰好填掉这些空洞。只有轴对齐四边形走这个填充通道：它们是托盘的实心盒体与围栏，
     * 形状完全由几何定义。倾斜四边形——圆果盘的轮廓边缘与托盘的斜把手——保持原版 alpha 保留通道，因此每个有意的
     * 纹理镂空（圆盘的透明角、把手缺口）都与世界中一样保留在剪影里。
     */
    private static final Identifier OUTLINE_FILL_TEXTURE = Identifier.of("sparkdlc", "textures/navigation/outline_fill.png");
    /** Memoised by vanilla per identifier; built once here, the construction touches neither GL nor the texture manager. / 原版按标识符记忆化。 */
    private static final RenderLayer FILL_OUTLINE_LAYER = RenderLayer.getOutline(OUTLINE_FILL_TEXTURE);
    /**
     * The fill views of the platters drawn, one per block state: the food and the drink target are different blocks
     * and both draw every frame, so a single slot would rebuild both views each frame. A view is reused while the
     * block render manager still returns the same baked model for its state: a resource reload bakes new models, so
     * the identity test drops a view of the old ones. Render thread only.
     * 已绘制托盘的填充视图，每种方块状态一份：进食与饮用目标是不同的方块且每帧都绘制，单槽位会让两份视图每帧各重建
     * 一次。方块渲染管理器仍为该状态返回同一烘焙模型时复用视图；资源重载会烘焙新模型，因此身份比较会丢弃旧模型的
     * 视图。仅在渲染线程使用。
     */
    private static final Map<BlockState, AxisAlignedQuadsModel> FILL_MODELS = new IdentityHashMap<>();
    /** More states than this (a tray cycling through many states) drops the views. / 状态数超过此值时丢弃全部视图。 */
    private static final int MAX_FILL_MODELS = 16;

    private TaskNavigationOutlines() {
    }

    /** Drops every per-pass flag and the fill view with the session; the pipeline itself is stateless. / 随会话丢弃逐帧状态与填充视图。 */
    public static void reset() {
        armed = false;
        nativeArmed = false;
        drew = false;
        chainRan = false;
        passTickCounter = null;
        extraFrames.clear();
        FILL_MODELS.clear();
    }

    /**
     * {@code WorldRenderer#render} HEAD: remembers what the silhouette pass needs (camera position and the tick
     * counter — both method parameters, never captured locals) and decides whether the goal is a block target in a
     * drawable state this frame. Nothing is armed while the entity-outline framebuffer is missing: vanilla leaves
     * both it and the {@code entity_outline} post chain null when that shader fails to load, and an outline layer
     * drawn then would bind the missing framebuffer. Unarmed, the later steps of the pass do nothing.
     * {@code WorldRenderer#render} HEAD：记录剪影渲染所需的内容（相机位置与 tick 计数器——都是方法参数，绝非捕获的局部
     * 变量），并判断本帧目标是否处于可绘制的方块目标状态。实体描边帧缓冲缺失时不进入就绪状态：{@code entity_outline}
     * 着色器加载失败时，原版会把它与该后处理链都留为 null，此时绘制描边图层会绑定不存在的帧缓冲。未就绪时本次渲染的
     * 后续步骤什么都不做。
     */
    public static void beginPass(Camera camera, RenderTickCounter tickCounter) {
        armed = false;
        nativeArmed = false;
        drew = false;
        chainRan = false;
        extraFrames.clear();
        passTickCounter = tickCounter;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.worldRenderer == null || client.worldRenderer.getEntityOutlinesFramebuffer() == null) {
            return;
        }
        if (!visuallyOpen(client)) {
            return;
        }
        // Every extra source answers here, once per frame, so the visibility decision and the draw itself read the
        // same positions. / 每个额外来源都在这里回答，每帧一次，因此可见性判断与绘制本身读取同一批位置。
        if (!EXTRA_PROVIDERS.isEmpty()) {
            List<String> broken = null;
            for (ExtraProvider provider : EXTRA_PROVIDERS.values()) {
                List<BlockPos> positions;
                try {
                    positions = provider.targets().get();
                } catch (RuntimeException failure) {
                    if (broken == null) broken = new ArrayList<>();
                    broken.add(provider.id());
                    dev.caecorthus.sparkdlc.SparkDLC.LOGGER.warn("Outline target provider {} failed and is removed", provider.id(), failure);
                    continue;
                }
                if (positions != null && !positions.isEmpty()) {
                    extraFrames.add(new ExtraFrame(provider, positions));
                }
            }
            if (broken != null) {
                for (String id : broken) EXTRA_PROVIDERS.remove(id);
            }
        }
        nativeArmed = nativeVisible(client);
        if (!nativeArmed && extraFrames.isEmpty()) {
            return;
        }
        cameraX = camera.getPos().x;
        cameraY = camera.getPos().y;
        cameraZ = camera.getPos().z;
        armed = true;
    }

    /**
     * The visual gates every silhouette of this module obeys, navigation-owned or not: a living, non-spectator local
     * player looking through their own camera, no blindness, no blackout. Whether any particular target should glow
     * on top of that is the target's own business — extra providers answer positions or none, and the server keeps
     * guidance targets away from players who may not see them.
     * 本模块所有剪影——无论是否属于导航——共同遵守的视觉门槛：存活的非旁观本地玩家、通过自己的相机观察、无失明、
     * 无停电。某个具体目标在此基础上是否应当发光由目标自己决定——额外 provider 回答位置或不回答，服务端也不会把
     * 引导目标发给不该看见它的玩家。
     */
    private static boolean visuallyOpen(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || BlackoutSightClient.isBlackoutActive()) {
            return false;
        }
        return !player.isSpectator()
                && player.isAlive()
                && !player.hasStatusEffect(StatusEffects.BLINDNESS)
                && !BlindRules.isBlind(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))
                && client.getCameraEntity() == player;
    }

    /**
     * The gate of the navigation's own bed and tray silhouettes — exactly what {@code visible} used to require of
     * the whole pass, now scoped to the native targets only: an enabled snapshot in this dimension, in any status
     * but OFF and PAUSED, with at least one bed or tray target. Neither a route nor a fresh projection is required.
     * 导航自身床与托盘剪影的门槛——正是原先 {@code visible} 对整个渲染的要求，现在仅作用于原生目标：快照已开启、
     * 属于当前维度、状态不是 OFF 或 PAUSED、至少有一个床或托盘目标。不要求路线存在，也不要求投影新鲜。
     */
    private static boolean nativeVisible(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null || !NavigationSession.hasSnapshot || !NavigationSession.snapshotEnabled) {
            return false;
        }
        NavigationStatus status = NavigationSession.snapshotStatus;
        if (status == NavigationStatus.OFF || status == NavigationStatus.PAUSED) {
            return false;
        }
        if (NavigationSession.snapshotTargets.stream().noneMatch(target -> isBlockGoal(target.task()))) {
            return false;
        }
        return NavigationSession.snapshotWorld != null
                && NavigationSession.snapshotWorld.equals(world.getRegistryKey().getValue());
    }

    /** Sleep, eat, drink and fixture goals live in blocks; the outside goal is a patch of sky and gets the ground marker. / 方块目标判定。 */
    private static boolean isBlockGoal(int taskOrdinal) {
        PlayerMoodComponent.Task[] types = PlayerMoodComponent.Task.values();
        if (taskOrdinal < 0 || taskOrdinal >= types.length) {
            return false;
        }
        return !NavigationWorld.standingTask(types[taskOrdinal]);
    }

    /**
     * After the entity outlines of this pass are flushed: renders the real models of every confirmed target through
     * the shared outline consumers — the same provider vanilla flushes for glowing entities — with every requested
     * layer translated to its outline counterpart first, so nothing lands in the plain world buffers of an already
     * finished pass. The colour is set per target the way vanilla sets a team colour before its entity render; it is
     * baked into the vertices, so targets of different colours share the one flush.
     * 本次渲染的实体描边冲刷之后：把每个已确认目标的真实模型经共享描边消费者渲染——正是原版为发光实体冲刷的同一个
     * provider——但先把每个被请求的图层翻译成其描边对应层，因此不会有任何东西落入早已结束的正常渲染批次的
     * 普通缓冲。颜色按目标设置，方式与原版在实体渲染前设置队伍颜色相同；颜色写入顶点，因此不同颜色的目标共用
     * 同一次冲刷。
     */
    public static void drawOutlines() {
        if (!armed) return;
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null || BlackoutSightClient.isBlackoutActive()) return;
        OutlineVertexConsumerProvider outlines = client.getBufferBuilders().getOutlineVertexConsumers();
        MatrixStack matrices = new MatrixStack();
        boolean rendered = false;
        Set<BlockPos> drawn = new HashSet<>();
        OUTLINE_ONLY.parent = outlines;
        try {
            if (nativeArmed) {
                List<TaskNavigationPackets.Target> targets = new ArrayList<>(NavigationSession.snapshotTargets);
                // One tray can serve both food and drink; it is drawn once, in the colour of the task the trail follows.
                // 同一个托盘可能同时是进食与饮用目标；它只画一次，颜色取粒子路线当前跟随的任务。
                targets.sort(Comparator.comparing(target -> target.task() != NavigationSession.snapshotTask));
                for (TaskNavigationPackets.Target target : targets) {
                    if (!isBlockGoal(target.task()) || !world.isChunkLoaded(target.goal()) || !drawn.add(target.goal())) continue;
                    PlayerMoodComponent.Task task = PlayerMoodComponent.Task.values()[target.task()];
                    int color = switch (task) {
                        case EAT -> EAT_COLOR;
                        case DRINK -> DRINK_COLOR;
                        default -> GOLD_RED << 16 | GOLD_GREEN << 8 | GOLD_BLUE;
                    };
                    outlines.setColor(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, 255);
                    if (task == PlayerMoodComponent.Task.SLEEP) {
                        rendered |= renderBed(world, client, target.goal(), matrices, OUTLINE_ONLY);
                    } else if (task != PlayerMoodComponent.Task.EAT && task != PlayerMoodComponent.Task.DRINK) {
                        // A StarRailExpress fixture (lectern, note block, toilet, seat): its own baked model.
                        // 残月任务设施（讲台、音符盒、马桶、座位）：画它自己的烘焙模型。
                        rendered |= renderExtraBlock(world, client, target.goal(), matrices, OUTLINE_ONLY, outlines);
                    } else {
                        rendered |= renderPlatter(world, client, target.goal(), matrices, OUTLINE_ONLY, outlines);
                    }
                }
            }
            for (ExtraFrame frame : extraFrames) {
                outlines.setColor(frame.provider().color() >> 16 & 0xFF, frame.provider().color() >> 8 & 0xFF,
                        frame.provider().color() & 0xFF, 255);
                int drawnForProvider = 0;
                for (BlockPos pos : frame.positions()) {
                    if (drawnForProvider >= MAX_EXTRA_POSITIONS) break;
                    if (pos == null || !world.isChunkLoaded(pos) || !drawn.add(pos)) continue;
                    rendered |= renderExtraBlock(world, client, pos, matrices, OUTLINE_ONLY, outlines);
                    drawnForProvider++;
                }
            }
        } finally {
            // A renderer that throws must not leave the next frame writing into a stale provider.
            // 渲染器抛出异常时，也不能让下一帧写入过期的 provider。
            OUTLINE_ONLY.parent = null;
        }
        if (rendered) {
            outlines.draw();
            drew = true;
        }
    }

    /**
     * Both halves of the bed at or around the goal, each by the vanilla block entity renderer — the server's goal
     * is the head half, the foot sits opposite the facing. A half that carries no block entity (a broken or
     * half-loaded bed) is skipped instead of drawn wrong; the other half still shows.
     * 目标处床的两半，各自经由原版方块实体渲染器绘制——服务端的目标是床头半，床尾在朝向的反侧。没有方块实体的一半
     * （损坏或未加载的床）直接跳过而不画错；另一半仍然显示。
     */
    private static boolean renderBed(ClientWorld world, MinecraftClient client, BlockPos goal,
                                     MatrixStack matrices, VertexConsumerProvider provider) {
        BlockState state = world.getBlockState(goal);
        boolean rendered = false;
        if (state.getBlock() instanceof BedBlock) {
            Direction facing = state.get(BedBlock.FACING);
            BlockPos foot = state.get(BedBlock.PART) == BedPart.HEAD ? goal.offset(facing.getOpposite()) : goal;
            BlockPos head = state.get(BedBlock.PART) == BedPart.HEAD ? goal : goal.offset(facing);
            rendered = renderBedHalf(world, client, foot, matrices, provider)
                    | renderBedHalf(world, client, head, matrices, provider);
        }
        return rendered;
    }

    /**
     * One half of the bed, translated exactly like the world pass renders it. Vanilla beds draw through their
     * block entity renderer; Wathe's trimmed beds — the beds of the real maps — are MODEL-rendered baked models
     * whose block entity only ticks, so the baked model is drawn for them instead. Call the renderer directly for
     * visible navigation targets: the dispatcher culls distant beds even in loaded chunks.
     * 床的一半，按世界渲染批次相同的方式平移。原版床经由方块实体渲染器绘制；Wathe 的修剪床——真实地图上的床——
     * 是以烘焙模型按 MODEL 渲染的，其方块实体只负责 tick，因此改为绘制其烘焙模型。导航直接调用渲染器，避免调度器
     * 裁掉已加载区块内较远的床。
     */
    private static boolean renderBedHalf(ClientWorld world, MinecraftClient client, BlockPos pos,
                                         MatrixStack matrices, VertexConsumerProvider provider) {
        BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock)) {
            return false;
        }
        if (state.getRenderType() != net.minecraft.block.BlockRenderType.MODEL) {
            return renderBlockEntity(world, client, pos, matrices, provider);
        }
        matrices.push();
        try {
            matrices.translate(pos.getX() - cameraX, pos.getY() - cameraY, pos.getZ() - cameraZ);
            client.getBlockRenderManager().renderBlockAsEntity(state, matrices, provider,
                    net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE,
                    net.minecraft.client.render.OverlayTexture.DEFAULT_UV);
        } finally {
            matrices.pop();
        }
        return true;
    }

    private static boolean renderBlockEntity(ClientWorld world, MinecraftClient client, BlockPos pos,
                                             MatrixStack matrices, VertexConsumerProvider provider) {
        var entity = world.getBlockEntity(pos);
        var renderer = entity == null ? null : client.getBlockEntityRenderDispatcher().get(entity);
        if (renderer == null) {
            return false;
        }
        matrices.push();
        try {
            matrices.translate(pos.getX() - cameraX, pos.getY() - cameraY, pos.getZ() - cameraZ);
            renderer.render(entity, client.getRenderTickCounter().getTickDelta(false), matrices, provider,
                    net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE,
                    net.minecraft.client.render.OverlayTexture.DEFAULT_UV);
        } finally {
            matrices.pop();
        }
        return true;
    }

    /**
     * The food platter or drink tray: its baked block model as an entity-style render plus its contents through the
     * plate's own block entity renderer, so stored food and bottles silhouette with the tray. {@code outlines} is the
     * shared provider itself, for the fill pass only (see {@link #renderAxisAlignedFill}).
     * 餐盘或饮料托盘：以实体方式渲染其烘焙方块模型，并经由托盘自己的方块实体渲染器绘制内容物，使存放的食物与瓶子
     * 随托盘一起成剪影。{@code outlines} 是共享 provider 本身，仅供填充通道使用（见 {@link #renderAxisAlignedFill}）。
     */
    private static boolean renderPlatter(ClientWorld world, MinecraftClient client, BlockPos goal,
                                         MatrixStack matrices, VertexConsumerProvider provider,
                                         OutlineVertexConsumerProvider outlines) {
        BlockEntity blockEntity = world.getBlockEntity(goal);
        if (!(blockEntity instanceof BeveragePlateBlockEntity)) {
            return false;
        }
        matrices.push();
        matrices.translate(goal.getX() - cameraX, goal.getY() - cameraY, goal.getZ() - cameraZ);
        BlockState state = world.getBlockState(goal);
        client.getBlockRenderManager().renderBlockAsEntity(state, matrices, provider,
                net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE,
                net.minecraft.client.render.OverlayTexture.DEFAULT_UV);
        renderAxisAlignedFill(client, state, matrices, outlines);
        client.getBlockEntityRenderDispatcher().render(blockEntity, 0.0F, matrices, provider);
        matrices.pop();
        return true;
    }

    /**
     * One extra-provider position, drawn from the block actually there in the loaded chunk: its baked model (with the
     * axis-aligned fill pass), its block entity renderer for a block drawn only that way, and for a Wathe room door
     * both, since the moving leaf is a block entity render. No entity is spawned and no stand-in model is used; a block
     * with neither draws nothing.
     * 一个额外 provider 位置，按已加载区块中实际存在的方块绘制：烘焙模型（连同轴对齐填充通道）、只由方块实体渲染的方块用其
     * 渲染器，Wathe 房门两者都画，因为活动门板由方块实体渲染。不生成实体、不替换替身模型；两者皆无的方块不绘制。
     */
    private static boolean renderExtraBlock(ClientWorld world, MinecraftClient client, BlockPos pos,
                                            MatrixStack matrices, VertexConsumerProvider provider,
                                            OutlineVertexConsumerProvider outlines) {
        BlockState state = world.getBlockState(pos);
        // The original quest markers are invisible outside the owner-only outline pass.
        if (state.getBlock() instanceof dev.caecorthus.sparkdlc.compat.mapcontent.task.MapQuestBlock) {
            var box = state.getOutlineShape(world, pos).getBoundingBox();
            matrices.push();
            try {
                matrices.translate(pos.getX() - cameraX + box.minX, pos.getY() - cameraY + box.minY,
                        pos.getZ() - cameraZ + box.minZ);
                matrices.scale((float) box.getLengthX(), (float) box.getLengthY(), (float) box.getLengthZ());
                renderAxisAlignedFill(client, state, matrices, outlines);
            } finally {
                matrices.pop();
            }
            return true;
        }
        if (state.getRenderType() == net.minecraft.block.BlockRenderType.ENTITYBLOCK_ANIMATED) {
            // A fixture drawn only by its block entity (the Jiangnan folk fixtures): that renderer, through the
            // outline-only provider. / 只由方块实体绘制的任务点（江南民俗任务台）：经仅描边 provider 调用其渲染器。
            return renderBlockEntity(world, client, pos, matrices, provider);
        }
        if (state.getRenderType() != net.minecraft.block.BlockRenderType.MODEL) {
            return false;
        }
        matrices.push();
        try {
            matrices.translate(pos.getX() - cameraX, pos.getY() - cameraY, pos.getZ() - cameraZ);
            client.getBlockRenderManager().renderBlockAsEntity(state, matrices, provider,
                    net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE,
                    net.minecraft.client.render.OverlayTexture.DEFAULT_UV);
            renderAxisAlignedFill(client, state, matrices, outlines);
            // Wathe room doors also draw their moving two-block leaf through a block entity renderer.
            if (world.getBlockEntity(pos) instanceof dev.doctor4t.wathe.block_entity.SmallDoorBlockEntity door) {
                client.getBlockEntityRenderDispatcher().render(door, client.getRenderTickCounter().getTickDelta(false), matrices, provider);
            }
        } finally {
            matrices.pop();
        }
        return true;
    }

    /**
     * The solid-fill pass for the baked block model: the same model rendered once more through the fill outline
     * layer, restricted to its axis-aligned quads. The alpha-preserving pass above still draws every quad, so the
     * silhouette is the union of the two: texture-alpha cutouts on tilted contour faces survive verbatim, while the
     * leftover-padding holes inside the solid rails are covered. Colour and tint are irrelevant — the outline
     * vertex consumer replaces them with the silhouette colour — so the tint fields stay white and no block-colour
     * lookup is needed.
     * 烘焙方块模型的实心填充通道：同一模型经填充描边层再渲染一次，仅限其轴对齐四边形。上面的 alpha 保留通道仍然
     * 绘制全部四边形，因此剪影是两者的并集：倾斜轮廓面上的纹理 alpha 镂空原样保留，而实心围栏内部的残留填充
     * 空洞被覆盖。颜色与色调无关紧要——描边顶点消费者会用剪影色替换它们——因此色调保持白色，无需查询方块颜色。
     *
     * <p>The fill consumer is fetched here, right before the one model render that writes into it, and never held
     * across another {@code getBuffer}: the outline provider's plain drawer is one {@code Immediate} over one shared
     * allocator, so asking it for any other layer ends the builder of the layer asked for before, and a consumer kept
     * from earlier would then write into an ended builder ("Not building!").
     * 填充消费者在这里、紧挨着唯一写入它的那次模型渲染之前获取，绝不跨越另一次 {@code getBuffer} 持有：描边 provider
     * 的普通绘制器是单一共享分配器上的一个 {@code Immediate}，向它请求任何其他图层都会结束此前所请求图层的构建器，
     * 更早取得并保留的消费者随后就会写入已结束的构建器（"Not building!"）。</p>
     */
    private static void renderAxisAlignedFill(MinecraftClient client, BlockState state,
                                              MatrixStack matrices, OutlineVertexConsumerProvider outlines) {
        net.minecraft.client.render.model.BakedModel model = client.getBlockRenderManager().getModel(state);
        AxisAlignedQuadsModel fill = FILL_MODELS.get(state);
        if (fill == null || fill.delegate != model) {
            if (FILL_MODELS.size() >= MAX_FILL_MODELS) FILL_MODELS.clear();
            fill = new AxisAlignedQuadsModel(model);
            FILL_MODELS.put(state, fill);
        }
        VertexConsumer fillConsumer = outlines.getBuffer(FILL_OUTLINE_LAYER);
        client.getBlockRenderManager().getModelRenderer().render(matrices.peek(), fillConsumer, state,
                fill, 1.0F, 1.0F, 1.0F,
                net.minecraft.client.render.LightmapTextureManager.MAX_LIGHT_COORDINATE,
                net.minecraft.client.render.OverlayTexture.DEFAULT_UV);
    }

    /**
     * A baked-model view that filters every quad list down to the quads whose four edges each run along a single
     * coordinate axis. The test is edge-by-edge rather than a face normal because a horizontal quad rotated around
     * the vertical axis keeps an axis-aligned normal while its edges mix two coordinates — exactly the contour
     * rim situation that must never be filled. Every one of the pinned models' rotated elements fails it: the
     * round platter's rim planes tilt around x or z by 22.5° so their width edges mix two axes, and the drink
     * tray's handles rotate the same way around z, while the solid base box and the fence rails of the tray and
     * the trimmed bed boxes are unrotated and pass with mathematically exact zero off-axis components. Degenerate
     * zero-area slivers (the thin planes' edge faces) cannot satisfy the test for all four edges and fall out on
     * the alpha side, where they rasterise nothing anyway. Vertex positions are float bits at ints 0/1/2 of each
     * 8-int vertex of the quad's vertex data. Each face's filtered list is built on first use and kept: the model
     * renderer reseeds its random to 42 before every {@code getQuads}, so a list never differs between frames, and
     * one view serves one block state (see {@link #FILL_MODELS}).
     * 一个把每个四边形列表过滤为只剩四条边各自只沿一个坐标轴的四边形的烘焙模型视图。逐边测试而非面法线，因为绕竖直
     * 轴旋转的水平四边形保持轴对齐的法线，而它的边却混合两个坐标——正是绝不能被填充的轮廓边缘情形。pinned 模型的
     * 每个旋转元素都无法通过它：圆果盘的边缘面片绕 x 或 z 倾斜 22.5°，其宽度边混合两个轴；饮品托盘的把手同样绕 z
     * 旋转；而托盘的实心底座盒与围栏以及修剪床的盒体都未旋转，以数学上精确的零离轴分量通过。退化的零面积细条
     * （薄片的边缘面）无法满足全部四条边的测试而落在 alpha 一侧，反正它们也不产生任何片元。顶点位置是每个 8-int
     * 顶点 int 0/1/2 处的浮点位。每个面的过滤列表在首次使用时构建并保留：模型渲染器在每次 {@code getQuads} 前都把随机数
     * 重新设为种子 42，因此列表在各帧之间不会不同；一个视图只服务于一种方块状态（见 {@link #FILL_MODELS}）。
     */
    private static final class AxisAlignedQuadsModel implements net.minecraft.client.render.model.BakedModel {
        /**
         * Off-axis components of a rotated edge are on the order of sin(22.5°) times the edge length (~0.29 in
         * block units), while unrotated edges bake to exact zeros — three orders of magnitude separate the two,
         * so this tolerance's exact value cannot matter. / 旋转边的离轴分量约 sin(22.5°) 倍边长，未旋转边精确为零。 */
        private static final float OFF_AXIS_TOLERANCE = 1.0E-4F;
        private final net.minecraft.client.render.model.BakedModel delegate;
        /** Filtered quads per face, index {@code Direction#ordinal}, the unculled list last. / 每个面的过滤结果。 */
        @SuppressWarnings("unchecked")
        private final java.util.List<net.minecraft.client.render.model.BakedQuad>[] filtered =
                new java.util.List[Direction.values().length + 1];

        private AxisAlignedQuadsModel(net.minecraft.client.render.model.BakedModel delegate) {
            this.delegate = delegate;
        }

        @Override
        public java.util.List<net.minecraft.client.render.model.BakedQuad> getQuads(@Nullable BlockState state,
                @Nullable Direction face, net.minecraft.util.math.random.Random random) {
            int index = face == null ? filtered.length - 1 : face.ordinal();
            java.util.List<net.minecraft.client.render.model.BakedQuad> cached = filtered[index];
            if (cached != null) {
                return cached;
            }
            java.util.List<net.minecraft.client.render.model.BakedQuad> quads = delegate.getQuads(state, face, random);
            java.util.List<net.minecraft.client.render.model.BakedQuad> kept = new java.util.ArrayList<>(quads.size());
            for (net.minecraft.client.render.model.BakedQuad quad : quads) {
                if (isAxisAligned(quad.getVertexData())) {
                    kept.add(quad);
                }
            }
            cached = java.util.List.copyOf(kept);
            filtered[index] = cached;
            return cached;
        }

        private static boolean isAxisAligned(int[] vertexData) {
            if (vertexData.length < 32) {
                return false;
            }
            for (int vertex = 0; vertex < 4; vertex++) {
                int from = vertex * 8;
                int to = (vertex + 1) % 4 * 8;
                float ex = Math.abs(Float.intBitsToFloat(vertexData[to]) - Float.intBitsToFloat(vertexData[from]));
                float ey = Math.abs(Float.intBitsToFloat(vertexData[to + 1]) - Float.intBitsToFloat(vertexData[from + 1]));
                float ez = Math.abs(Float.intBitsToFloat(vertexData[to + 2]) - Float.intBitsToFloat(vertexData[from + 2]));
                if (!isSingleAxis(ex, ey, ez)) {
                    return false;
                }
            }
            return true;
        }

        /** One component may be anything (including zero); the other two must both vanish. / 允许一个分量任意，其余两个必须为零。 */
        private static boolean isSingleAxis(float ex, float ey, float ez) {
            int offAxis = 0;
            if (ex > OFF_AXIS_TOLERANCE) {
                offAxis++;
            }
            if (ey > OFF_AXIS_TOLERANCE) {
                offAxis++;
            }
            if (ez > OFF_AXIS_TOLERANCE) {
                offAxis++;
            }
            return offAxis <= 1;
        }

        @Override
        public boolean useAmbientOcclusion() {
            return delegate.useAmbientOcclusion();
        }

        @Override
        public boolean hasDepth() {
            return delegate.hasDepth();
        }

        @Override
        public boolean isSideLit() {
            return delegate.isSideLit();
        }

        @Override
        public boolean isBuiltin() {
            return delegate.isBuiltin();
        }

        @Override
        public net.minecraft.client.texture.Sprite getParticleSprite() {
            return delegate.getParticleSprite();
        }

        @Override
        public net.minecraft.client.render.model.json.ModelTransformation getTransformation() {
            return delegate.getTransformation();
        }

        @Override
        public net.minecraft.client.render.model.json.ModelOverrideList getOverrides() {
            return delegate.getOverrides();
        }
    }

    /**
     * Vanilla ran its own post chain this frame — the injection sits on the chain's invocation, which only exists
     * inside vanilla's "an entity was outlined" branch. / 原版本帧已自行运行后处理链——该注入位于链的调用点上，
     * 而调用点只存在于原版“有实体被描边”的分支内。
     */
    public static void noteChainRan() {
        chainRan = true;
    }

    /**
     * At the destroyProgress boundary, after the conditional post chain: when the silhouette was drawn but no
     * entity outline ran the chain, runs it now exactly as vanilla would — blur pass, then the main framebuffer
     * re-bound — with the smoke mask bracketing the invocation the same way the smoke mixin brackets vanilla's
     * own. The mask hooks are no-ops without smoke, so a smoke-free frame costs nothing extra.
     * destroyProgress 边界、有条件的后处理链之后：剪影已绘制而实体描边未运行链时，按原版的方式补运行——模糊
     * 后处理、随后重新绑定主帧缓冲——并以烟雾 Mixin 包住原版调用的同一方式让烟雾遮罩包住这次调用。没有烟时
     * 遮罩钩子是空操作，因此无烟的帧不产生额外开销。
     *
     * <p>The chain's passes leave a viewport the size of the outline target (the window), and the re-bind does not
     * set one. Vanilla's own invocation has the same effect, but it sits in {@code render}'s bytecode, where the
     * scope's picture-in-picture pass puts its lens viewport back after every {@code beginWrite}; this call does not,
     * so the viewport found here is saved and restored around it — the window's in the main pass, the lens's in the
     * lens pass.
     * 后处理链的各个通道会留下描边目标（窗口）大小的视口，而重新绑定并不设置视口。原版自己的调用效果相同，但它位于
     * {@code render} 的字节码中，瞄准镜画中画渲染会在其中每次 {@code beginWrite} 之后恢复镜内视口；这里的调用不在其中，
     * 因此在调用前后保存并恢复此处的视口——主渲染中是窗口视口，镜内渲染中是镜内视口。</p>
     */
    public static void finishOutlines(net.minecraft.client.gl.PostEffectProcessor postProcessor) {
        if (!drew || chainRan) {
            return;
        }
        drew = false;
        MinecraftClient client = MinecraftClient.getInstance();
        var framebuffer = client.worldRenderer.getEntityOutlinesFramebuffer();
        RenderTickCounter tickCounter = passTickCounter;
        if (postProcessor == null || framebuffer == null || tickCounter == null || client.getFramebuffer() == null) {
            return;
        }
        int viewportX = GlStateManager.Viewport.getX();
        int viewportY = GlStateManager.Viewport.getY();
        int viewportWidth = GlStateManager.Viewport.getWidth();
        int viewportHeight = GlStateManager.Viewport.getHeight();
        SmokeOutlineMask.beforeOutlinePost(framebuffer);
        postProcessor.render(tickCounter.getLastFrameDuration());
        SmokeOutlineMask.afterOutlinePost(framebuffer);
        client.getFramebuffer().beginWrite(false);
        RenderSystem.viewport(viewportX, viewportY, viewportWidth, viewportHeight);
    }

    /**
     * The layer translation at the heart of the silhouette: whatever a renderer asks for, only the matching
     * outline layer is ever fetched from the shared provider. Entity-style layers carry their own
     * {@code affectedOutline} mapping — the exact mapping vanilla itself would apply for a glowing entity, cull
     * preserved. Terrain layers have no such mapping because vanilla never outlines terrain, so they fall back to
     * the block-atlas outline layer, which is the correct texture for baked block models and item models alike.
     * Anything else (lines, text, glint) is dropped: an untextured layer cannot silhouette meaningfully.
     * 剪影核心的图层翻译：无论渲染器请求什么，从共享 provider 中取出的永远只有对应的描边层。实体风格图层自带
     * {@code affectedOutline} 映射——与原版为发光实体应用的映射完全一致，剔除方向保留。地形图层没有这样的映射，
     * 因为原版从不为地形描边，因此回落到方块图集的描边层——对烘焙方块模型与物品模型而言这都是正确的纹理。其余
     * 图层（线条、文本、闪光）直接丢弃：无纹理图层无法形成有意义的剪影。
     */
    private static final class OutlineOnlyProvider implements VertexConsumerProvider {
        private @Nullable OutlineVertexConsumerProvider parent;

        @Override
        public VertexConsumer getBuffer(RenderLayer layer) {
            if (layer == null || parent == null) {
                return NoopConsumer.INSTANCE;
            }
            RenderLayer outline = layer.getAffectedOutline().orElse(null);
            if (outline == null && !layer.isOutline() && isTexturedBlockLayer(layer)) {
                outline = RenderLayer.getOutline(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE);
            }
            if (outline == null) {
                return NoopConsumer.INSTANCE;
            }
            return parent.getBuffer(outline);
        }

        /**
         * Terrain and entity-render layers of the block atlas: everything a baked block model or item model can
         * legally request. Recognised by vertex format (they all share the block format) rather than by identity,
         * because there is no public accessor for a layer's texture — the fallback only re-points the texture,
         * which is the same atlas in every one of these cases.
         * 方块图集的地形与实体渲染图层：烘焙方块模型或物品模型可能合法请求的全部图层。按顶点格式（它们共用方块格式）
         * 而非身份识别，因为图层纹理没有公开访问器——回落只是重定向纹理，而所有这些情况下纹理都是同一图集。
         */
        private static boolean isTexturedBlockLayer(RenderLayer layer) {
            return layer.getVertexFormat() == net.minecraft.client.render.VertexFormats.POSITION_COLOR_TEXTURE_LIGHT_NORMAL
                    || layer.getVertexFormat() == net.minecraft.client.render.VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
        }
    }

    /**
     * A consumer that swallows vertices whole: renderers keep their code path, the vertices go nowhere.
     * 完整吞掉顶点的消费者：渲染器保持原有代码路径，顶点不去任何地方。
     */
    private static final class NoopConsumer implements VertexConsumer {
        private static final NoopConsumer INSTANCE = new NoopConsumer();

        @Override
        public VertexConsumer vertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer texture(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlay(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer light(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }
    }
}
