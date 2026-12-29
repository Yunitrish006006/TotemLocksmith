package dev.totem.locksmith.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.totem.core.api.v1.client.observer.*;
import dev.totem.locksmith.domain.KeyUses;
import dev.totem.locksmith.domain.KeyMaterial;
import net.minecraft.client.input.CharacterEvent;
import dev.totem.locksmith.gametest.mixin.client.KeyTestLayout;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.item.Items;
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

import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/** Captures the real 26.4 Locksmith management screen in Traditional Chinese. */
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

            var provider = context.computeOnClient(client -> ObserverScreenProviders.discover().get("locksmith_management"));
            var initial = context.computeOnClient(client -> provider.capture(screen, 1).orElseThrow());
            context.runOnClient(client -> click(screen, 130, 42));
            context.waitTicks(2);
            context.takeScreenshot("locksmith-management-zh-tw-members");

            context.runOnClient(client -> click(screen, 205, 42));
            context.waitTicks(2);
            context.takeScreenshot("locksmith-management-zh-tw-keys");
            context.runOnClient(client -> screen.mouseScrolled(150, 135, 0, -1));
            context.waitTicks(2);
            context.takeScreenshot("locksmith-management-zh-tw-keys-scrolled");
            var stops = new AtomicInteger();
            context.runOnClient(client -> {
                if (!screen.observerTab().equals("KEYS")) throw new AssertionError("Key tab did not open");
                var next = provider.capture(screen, 2).orElseThrow();
                if (new String(next.ownerPayload(), java.nio.charset.StandardCharsets.UTF_8).contains("倉庫鑰匙"))
                    throw new AssertionError("Key label was sent to Observer");
                var handle = provider.create(new ObserverScreenContext(client.player.getUUID(), "Target", stops::incrementAndGet), initial);
                var view = (LocksmithManagementScreen) handle.screen();
                client.setScreenAndShow(view);
                if (!view.observerTab().equals("ACCESS")) throw new AssertionError("Initial tab mismatch");
                handle.applySnapshot(next);
                handle.applySnapshot(initial);
                handle.applyCursor(new ObserverRemoteCursor(1, 20, 20, 320, 240,
                        new ItemStack(LocksmithItems.bound(KeyMaterial.GOLD))));
                if (!view.getMenu().getCarried().isEmpty()) throw new AssertionError("Private key cursor leaked");
                handle.applyCursor(new ObserverRemoteCursor(2, 72, 43, 320, 240, new ItemStack(Items.APPLE, 3)));
                handle.applyCursor(new ObserverRemoteCursor(1, 0, 0, 320, 240, ItemStack.EMPTY));
                ClientPacketProbe.sends = 0;
                click(view, 25, 42);
                click(view, 230, 71);
                view.keyPressed(new KeyEvent(69, 0, 0, false));
                if (ClientPacketProbe.sends != 0 || stops.get() != 0 || !view.observerTab().equals("KEYS")
                        || view.getMenu().getCarried().getCount() != 3 || provider.capture(view, 3).isPresent()
                        || view.observerSnapshot().keys().stream().anyMatch(key -> key.uses().limited() || !key.label().isEmpty()
                        || !key.keyId().equals(new UUID(0L, 0L))))
                    throw new AssertionError("Observer input, cursor or key redaction failed");
            });
            context.waitTicks(3);
            context.takeScreenshot("locksmith-materials-observer");
            context.runOnClient(client -> {
                ClientPacketProbe.sends = 0;
                client.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
                client.gui.screen().onClose();
                if (stops.get() != 1 || ClientPacketProbe.sends != 0) throw new AssertionError("Observer close failed");
            });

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
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(LocksmithItems.blank(KeyMaterial.COPPER)));
                player.inventoryMenu.broadcastFullState();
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
                click(screen, 205, 42);
                click(screen, 158, 71);
                if (!screen.charTyped(new CharacterEvent('7'))) throw new AssertionError("Could not enter use limit");
                click(screen, 230, 71);
            });
            context.waitFor(client -> client.gui.screen() instanceof LocksmithManagementScreen screen
                    && screen.observerSnapshot().keys().size() == 1
                    && screen.observerSnapshot().keys().getFirst().material() == KeyMaterial.COPPER
                    && screen.observerSnapshot().keys().getFirst().uses().equals(new KeyUses(7, 7)));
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

    private static void click(LocksmithManagementScreen screen, int x, int y) {
        var layout = (KeyTestLayout)(Object)screen;
        var event = new MouseButtonEvent(layout.locksmith$left() + x, layout.locksmith$top() + y,
                new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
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
                                UUID.fromString("30000000-0000-0000-0000-000000000002"), "採礦隊鑰匙", KeyMaterial.COPPER, new KeyUses(3, 16)),
                        new LocksmithManagementOpenData.KeyView(
                                UUID.fromString("30000003-0000-0000-0000-000000000003"), "商店鑰匙", KeyMaterial.GOLD, new KeyUses(512, 512)),
                        new LocksmithManagementOpenData.KeyView(
                                UUID.fromString("30000004-0000-0000-0000-000000000004"), "地獄基地", KeyMaterial.NETHERITE),
                        new LocksmithManagementOpenData.KeyView(
                                UUID.fromString("30000005-0000-0000-0000-000000000005"), "農場鑰匙", KeyMaterial.COPPER, new KeyUses(1, 5))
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
