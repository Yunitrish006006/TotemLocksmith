package dev.totem.locksmith.client;

import dev.totem.locksmith.domain.LockLocation;
import dev.totem.locksmith.domain.LockRecord;
import dev.totem.locksmith.domain.MemberEntry;
import dev.totem.locksmith.domain.MemberRole;
import dev.totem.locksmith.network.LockOutlinePayload.Kind;
import dev.totem.locksmith.persistence.LocksmithSavedData;
import dev.totem.locksmith.registry.LocksmithItems;
import dev.totem.locksmith.service.LocksmithAuthority;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.properties.ChestType;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/** Exercises the production server raycast, private payload and world rendering together. */
@SuppressWarnings("UnstableApiUsage")
public final class LockOutlineClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.getInput().resizeWindow(1280, 720);
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            var target = new AtomicReference<BlockPos>();
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.level();
                BlockPos chest = new BlockPos(player.blockPosition().getX(), 200, player.blockPosition().getZ());
                target.set(chest);
                for (BlockPos floor : BlockPos.betweenClosed(chest.offset(-5, -2, -6), chest.offset(5, -2, 4))) {
                    level.setBlockAndUpdate(floor, Blocks.OAK_PLANKS.defaultBlockState());
                }
                level.setBlockAndUpdate(chest.offset(1, -1, -3), Blocks.OAK_PLANKS.defaultBlockState());
                level.setBlockAndUpdate(chest.below(), Blocks.HOPPER.defaultBlockState()
                        .setValue(HopperBlock.FACING, Direction.EAST));
                level.setBlockAndUpdate(chest.below().east(), Blocks.BARREL.defaultBlockState());
                var facing = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
                level.setBlock(chest, facing.setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
                level.setBlock(chest.west(), facing.setValue(ChestBlock.TYPE, ChestType.LEFT), 2);
                player.connection.teleport(chest.getX() + 1.5, chest.getY(), chest.getZ() - 2.5, 18.4F, 20.0F);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LocksmithItems.PADLOCK, 2));
            });
            context.waitTicks(40);
            capture(context, Kind.AVAILABLE, 4);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                if (!LocksmithAuthority.applyPadlock(player, player.level(), target.get(), InteractionHand.MAIN_HAND)) {
                    throw new AssertionError("Could not lock previewed network");
                }
            });
            capture(context, Kind.OWNER, 4);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var data = LocksmithSavedData.forServer(server);
                var old = data.findAt(LockLocation.of(player.level(), target.get())).orElseThrow();
                var other = LockRecord.create(old.id(), UUID.randomUUID(), "Other", old.rootContainer(),
                        old.containers(), old.connectors()).withMembers(List.of(
                                new MemberEntry(player.getUUID(), "Viewer", MemberRole.MANAGER)));
                if (!data.replace(old, other)) throw new AssertionError("Could not change management role");
            });
            capture(context, Kind.MANAGER, 4);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var data = LocksmithSavedData.forServer(server);
                var old = data.findAt(LockLocation.of(player.level(), target.get())).orElseThrow();
                if (!data.replace(old, old.withMembers(List.of()))) throw new AssertionError("Role removal failed");
            });
            capture(context, Kind.CONFLICT, 1);
            context.runOnClient(client -> client.player.setYRot(135));
            context.waitFor(client -> LockOutlineRenderer.current() == null);
            context.runOnClient(client -> client.player.setYRot(18.4F));
            context.waitFor(client -> LockOutlineRenderer.current() != null);
            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst()
                    .setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
            context.waitFor(client -> LockOutlineRenderer.current() == null);
            context.waitTicks(6);
            checkPixels(context.takeScreenshot("locksmith-outline-idle"), Kind.CLEAR);
        }
        context.waitFor(client -> LockOutlineRenderer.current() == null);
    }

    private static void capture(ClientGameTestContext context, Kind kind, int count) {
        context.waitFor(client -> LockOutlineRenderer.current() != null && LockOutlineRenderer.current().kind() == kind);
        context.runOnClient(client -> {
            client.gui.hud.getChat().clearMessages(false);
            client.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.empty(), false);
            client.gui.toastManager().clear();
        });
        context.waitTicks(8);
        context.runOnClient(client -> {
            var payload = LockOutlineRenderer.current();
            if (payload == null || payload.kind() != kind || payload.positions().size() != count) {
                throw new AssertionError("Wrong outline for " + kind + ": " + payload);
            }
        });
        checkPixels(context.takeScreenshot("locksmith-outline-" + kind.name().toLowerCase(java.util.Locale.ROOT)), kind);
    }

    // A successful packet alone cannot prove that the current graphics backend drew the selection.
    private static void checkPixels(Path screenshot, Kind kind) {
        int color = switch (kind) {
            case AVAILABLE -> 0x55E878;
            case OWNER -> 0xFFC238;
            case MANAGER -> 0x52ABFF;
            case CONFLICT, CLEAR -> 0xFF5555;
        };
        try {
            var image = ImageIO.read(screenshot.toFile());
            int matches = 0;
            for (int y = image.getHeight() / 4; y < image.getHeight() * 3 / 4; y++) {
                for (int x = image.getWidth() / 4; x < image.getWidth() * 3 / 4; x++) {
                    int pixel = image.getRGB(x, y);
                    if (Math.abs((pixel & 255) - (color & 255)) <= 5
                            && Math.abs(((pixel >> 8) & 255) - ((color >> 8) & 255)) <= 5
                            && Math.abs(((pixel >> 16) & 255) - (color >> 16)) <= 5) matches++;
                }
            }
            if (kind == Kind.CLEAR ? matches > 20 : matches < 100) {
                throw new AssertionError("Unexpected outline pixels for " + kind + ": " + matches);
            }
        } catch (IOException error) {
            throw new AssertionError("Could not inspect outline screenshot", error);
        }
    }
}
