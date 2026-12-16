package dev.totem.locksmith.client;

import dev.totem.locksmith.domain.AccessMode;
import dev.totem.locksmith.domain.AutomationMode;
import dev.totem.locksmith.domain.LockLocation;
import dev.totem.locksmith.domain.MemberRole;
import dev.totem.locksmith.menu.LocksmithManagementMenu;
import dev.totem.locksmith.menu.LocksmithManagementMenuOpener;
import dev.totem.locksmith.menu.LocksmithManagementOpenData;
import dev.totem.locksmith.menu.LocksmithMenus;
import dev.totem.locksmith.persistence.LockMarkerAttachments;
import dev.totem.locksmith.persistence.LocksmithSavedData;
import dev.totem.locksmith.registry.LocksmithItems;
import dev.totem.locksmith.service.LocksmithAuthority;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.lang.reflect.Field;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/** Captures the real 26.2 Locksmith management screen in Traditional Chinese. */
@SuppressWarnings({"UnstableApiUsage", "unchecked", "rawtypes"})
public final class LocksmithManagementVisualGameTest implements FabricClientGameTest {
    private static final UUID LOCK_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");

    @Override
    public void runTest(ClientGameTestContext context) {
        context.getInput().resizeWindow(1280, 720);
        selectTraditionalChinese(context);

        try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
            singleplayer.getConnection().waitForChunksRender();
            verifyServerOpenedScreen(context, singleplayer);
            // Let the advancement toast from the real lock fixture clear before captures.
            context.waitTicks(120);
            LocksmithManagementScreen screen = context.computeOnClient(client -> {
                if (client.player == null) {
                    throw new IllegalStateException("Client GameTest did not provide a player");
                }
                LocksmithManagementMenu menu = new LocksmithManagementMenu(
                        LocksmithMenus.MANAGEMENT,
                        0,
                        client.player.getInventory(),
                        snapshot()
                );
                LocksmithManagementScreen created = new LocksmithManagementScreen(
                        menu,
                        client.player.getInventory(),
                        Component.translatable("gui.totem.locksmith.management.title")
                );
                client.setScreenAndShow(created);
                return created;
            });
            context.waitForScreen(LocksmithManagementScreen.class);
            context.waitTicks(3);
            context.takeScreenshot("locksmith-management-zh-tw-access");

            context.runOnClient(client -> selectTab(screen, "MEMBERS"));
            context.waitTicks(2);
            context.takeScreenshot("locksmith-management-zh-tw-members");

            context.runOnClient(client -> selectTab(screen, "KEYS"));
            context.waitTicks(2);
            context.takeScreenshot("locksmith-management-zh-tw-keys");

            context.runOnClient(client -> client.setScreenAndShow(null));
        }
    }

    private static void verifyServerOpenedScreen(ClientGameTestContext context, TestSingleplayerContext singleplayer) {
        AtomicReference<BlockPos> position = new AtomicReference<>();
        AtomicReference<BlockState> previousBlock = new AtomicReference<>();
        AtomicReference<ItemStack> previousHand = new AtomicReference<>();
        AtomicReference<UUID> lockId = new AtomicReference<>();
        try {
            singleplayer.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.level();
                BlockPos chest = new BlockPos(player.blockPosition().getX(), 200, player.blockPosition().getZ());
                level.getChunkAt(chest);
                position.set(chest);
                previousBlock.set(level.getBlockState(chest));
                previousHand.set(player.getMainHandItem().copy());
                if (!previousBlock.get().isAir()) throw new AssertionError("Menu test position is not empty");
                level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LocksmithItems.PADLOCK));
                if (!LocksmithAuthority.applyPadlock(player, level, chest, InteractionHand.MAIN_HAND)) {
                    throw new AssertionError("Could not create the menu test lock");
                }
                var record = LocksmithSavedData.forServer(server).findAt(LockLocation.of(level, chest)).orElseThrow();
                lockId.set(record.id());
                if (!LocksmithManagementMenuOpener.open(player, record)) {
                    throw new AssertionError("Server refused to open the management menu");
                }
            });
            context.waitForScreen(LocksmithManagementScreen.class);
            context.runOnClient(client -> {
                var screen = (LocksmithManagementScreen) client.gui.screen();
                var data = screen.getMenu().snapshot();
                if (!data.lockId().equals(lockId.get()) || !data.ownerActor()
                        || client.player == null || screen.getMenu() != client.player.containerMenu) {
                    throw new AssertionError("Server-opened screen has the wrong menu or lock snapshot");
                }
            });
        } finally {
            context.runOnClient(client -> client.setScreenAndShow(null));
            singleplayer.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.level();
                player.closeContainer();
                if (lockId.get() != null) LocksmithSavedData.forServer(server).remove(lockId.get());
                if (position.get() != null && previousBlock.get() != null && previousBlock.get().isAir()) {
                    var blockEntity = level.getBlockEntity(position.get());
                    if (blockEntity != null) LockMarkerAttachments.clear(blockEntity);
                    level.setBlockAndUpdate(position.get(), previousBlock.get());
                }
                if (previousHand.get() != null) player.setItemInHand(InteractionHand.MAIN_HAND, previousHand.get());
            });
        }
    }

    private static void selectTab(LocksmithManagementScreen screen, String name) {
        try {
            Field field = LocksmithManagementScreen.class.getDeclaredField("tab");
            field.setAccessible(true);
            Class<? extends Enum> type = (Class<? extends Enum>) field.getType();
            field.set(screen, Enum.valueOf(type, name));
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not select Locksmith visual-test tab " + name, exception);
        }
    }

    private static void selectTraditionalChinese(ClientGameTestContext context) {
        AtomicReference<CompletableFuture<Void>> reload = new AtomicReference<>();
        context.runOnClient(client -> {
            client.options.languageCode = "zh_tw";
            client.getLanguageManager().setSelected("zh_tw");
            reload.set(client.reloadResourcePacks());
        });
        context.waitFor(client -> reload.get() != null && reload.get().isDone());
        String translated = context.computeOnClient(client ->
                Component.translatable("gui.totem.locksmith.management.title").getString());
        if (!"鎖具管理".equals(translated)) {
            throw new IllegalStateException("Traditional Chinese Locksmith GUI resources were not loaded: " + translated);
        }
    }

    private static LocksmithManagementOpenData snapshot() {
        return new LocksmithManagementOpenData(
                LOCK_ID,
                7L,
                "Yunitrish006006",
                true,
                false,
                true,
                AccessMode.PRIVATE.ordinal(),
                AutomationMode.TRUSTED.ordinal(),
                3,
                2,
                List.of(
                        new LocksmithManagementOpenData.MemberView(
                                UUID.fromString("20000000-0000-0000-0000-000000000001"),
                                "Alex",
                                MemberRole.MANAGER.ordinal()),
                        new LocksmithManagementOpenData.MemberView(
                                UUID.fromString("20000000-0000-0000-0000-000000000002"),
                                "Steve",
                                MemberRole.USER.ordinal()),
                        new LocksmithManagementOpenData.MemberView(
                                UUID.fromString("20000000-0000-0000-0000-000000000003"),
                                "BlockedPlayer",
                                MemberRole.BLOCKED.ordinal())
                ),
                List.of(
                        new LocksmithManagementOpenData.KeyView(
                                UUID.fromString("30000000-0000-0000-0000-000000000001"), "倉庫鑰匙"),
                        new LocksmithManagementOpenData.KeyView(
                                UUID.fromString("30000000-0000-0000-0000-000000000002"), "採礦隊鑰匙")
                ),
                List.of(
                        new LocksmithManagementOpenData.PlayerView(
                                UUID.fromString("40000000-0000-0000-0000-000000000001"), "Builder"),
                        new LocksmithManagementOpenData.PlayerView(
                                UUID.fromString("40000000-0000-0000-0000-000000000002"), "Miner")
                )
        );
    }
}
