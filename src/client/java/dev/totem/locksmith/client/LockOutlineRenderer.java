package dev.totem.locksmith.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.totem.core.api.v1.client.world.VoxelUnionOutline;
import dev.totem.locksmith.network.LockOutlinePayload;
import dev.totem.locksmith.registry.LocksmithItems;
import dev.totem.locksmith.topology.FixedContainerTopologyResolver;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Draw server-approved block volumes only while the local crosshair still agrees. */
final class LockOutlineRenderer {
    private static final int TIMEOUT_TICKS = 15;
    private static LockOutlinePayload current;
    private static ClientLevel world;
    private static VoxelUnionOutline outline;
    private static int lineColor;
    private static int remainingTicks;

    private LockOutlineRenderer() {}

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(LockOutlinePayload.TYPE,
                (payload, context) -> accept(context.client(), payload));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clear());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (current != null && (client.level != world || --remainingTicks <= 0 || !visible(client, current))) clear();
        });
        // Use the same depth-tested line pass as the vanilla block selection.
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, hit) -> {
            var client = Minecraft.getInstance();
            if (current == null || hit == null || world != client.level || !visible(client, current)
                    || !current.target().equals(hit.pos())) return true;
            var camera = context.levelState().cameraRenderState.pos;
            var geometry = outline;
            int color = lineColor;
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.linesTranslucent(),
                    (pose, vertices) -> draw(pose, vertices, camera, geometry, color));
            return false;
        });
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer vertices, Vec3 camera,
                             VoxelUnionOutline geometry, int color) {
        for (var segment : geometry.segments()) {
            Vec3 start = segment.from();
            Vec3 end = segment.to();
            float dx = (float) Math.signum(end.x - start.x);
            float dy = (float) Math.signum(end.y - start.y);
            float dz = (float) Math.signum(end.z - start.z);
            // Subtract the camera before converting to floats, including near the world border.
            vertices.addVertex(pose, (float) (start.x - camera.x), (float) (start.y - camera.y),
                    (float) (start.z - camera.z)).setColor(color).setNormal(pose, dx, dy, dz).setLineWidth(3.0F);
            vertices.addVertex(pose, (float) (end.x - camera.x), (float) (end.y - camera.y),
                    (float) (end.z - camera.z)).setColor(color).setNormal(pose, dx, dy, dz).setLineWidth(3.0F);
        }
    }

    private static void accept(Minecraft client, LockOutlinePayload payload) {
        if (payload.kind() == LockOutlinePayload.Kind.CLEAR || !visible(client, payload)) {
            clear();
            return;
        }
        if (client.level != world || !payload.equals(current)) {
            int color = switch (payload.kind()) {
                case AVAILABLE -> 0xFF55E878;
                case OWNER -> 0xFFFFC238;
                case MANAGER -> 0xFF52ABFF;
                case CONFLICT -> 0xFFFF5555;
                case CLEAR -> throw new IllegalStateException("Empty outline");
            };
            try {
                outline = VoxelUnionOutline.of(payload.positions());
            } catch (IllegalArgumentException excessiveVolume) {
                clear();
                return;
            }
            world = client.level;
            current = payload;
            lineColor = color;
        }
        remainingTicks = TIMEOUT_TICKS;
    }

    private static boolean visible(Minecraft client, LockOutlinePayload payload) {
        if (client.level == null || client.player == null || client.gui.screen() != null
                || client.getCameraEntity() != client.player || !LockOutlinePayload.inspecting(client.player)
                || !client.level.dimension().identifier().equals(payload.dimension())
                || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !hit.getBlockPos().equals(payload.target())) return false;
        if (payload.kind() == LockOutlinePayload.Kind.AVAILABLE && !client.player.isHolding(LocksmithItems.PADLOCK)) {
            return false;
        }
        var state = client.level.getBlockState(payload.target());
        return FixedContainerTopologyResolver.isSupportedContainerState(state) || state.is(Blocks.HOPPER);
    }

    static LockOutlinePayload current() {
        return current;
    }

    private static void clear() {
        world = null;
        current = null;
        outline = null;
        remainingTicks = 0;
    }
}
