package dev.totem.locksmith.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.totem.core.api.v1.client.observer.*;
import dev.totem.locksmith.component.KeyBinding;
import dev.totem.locksmith.domain.KeyUses;
import dev.totem.locksmith.domain.KeyMaterial;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.ArrayList;
import dev.totem.locksmith.component.LocksmithDataComponents;
import dev.totem.locksmith.item.KeyRingItem;
import dev.totem.locksmith.menu.KeySlot;
import dev.totem.locksmith.registry.LocksmithItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import dev.totem.locksmith.gametest.mixin.client.KeyTestLayout;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import java.util.UUID;

@SuppressWarnings("UnstableApiUsage")
public final class KeyRingClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {

        boolean remnant = FabricLoader.getInstance().isModLoaded("totem-remnant");
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SURVIVAL);
                var inventory = player.getInventory();
                inventory.clearContent();
                inventory.setItem(9, new ItemStack(LocksmithItems.KEY_RING));
                var key = new ItemStack(LocksmithItems.bound(KeyMaterial.NETHERITE));
                key.set(LocksmithDataComponents.KEY_BINDING, new KeyBinding(UUID.randomUUID(), UUID.randomUUID(), 1));
                inventory.setItem(10, key);
                for (var material : KeyMaterial.values()) {
                    int col = material.ordinal();
                    inventory.setItem(11 + col, new ItemStack(LocksmithItems.blank(material)));
                    var sample = new ItemStack(LocksmithItems.bound(material));
                    sample.set(LocksmithDataComponents.KEY_BINDING, new KeyBinding(UUID.randomUUID(), UUID.randomUUID(), 1));
                    if (material.defaultUses() > 0) sample.set(LocksmithDataComponents.KEY_USES,
                            new KeyUses(material.defaultUses() * (col + 1) / 4, material.defaultUses()));
                    inventory.setItem(20 + col, sample);
                }
                if (remnant) {
                    var pack = BuiltInRegistries.ITEM.getValue(Identifier.parse("totem:remnant/backpack_standard"));
                    player.setItemSlot(EquipmentSlot.BODY, new ItemStack(pack));
                    player.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.ELYTRA));
                }
                player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                player.inventoryMenu.broadcastFullState();
            });
            context.waitFor(c -> !c.player.isCreative() && c.player.getInventory().getItem(10).is(LocksmithItems.bound(KeyMaterial.NETHERITE)));
            context.runOnClient(c -> c.setScreenAndShow(new InventoryScreen(c.player)));
            context.waitForScreen(InventoryScreen.class);
            picture(context, "keys-empty");
            click(context, 34, 92, InputConstants.MOUSE_BUTTON_LEFT);
            context.runOnClient(c -> {
                if (!c.player.inventoryMenu.getCarried().is(LocksmithItems.bound(KeyMaterial.NETHERITE)))
                    throw new AssertionError("Key pickup failed " + c.player.inventoryMenu.getCarried() + " source " + c.player.inventoryMenu.getSlot(10).getItem());
            });
            click(context, 16, 92, InputConstants.MOUSE_BUTTON_RIGHT);
            context.runOnClient(c -> {
                if (KeyRingItem.keys(c.player.inventoryMenu.getSlot(9).getItem()).size() != 1)
                    throw new AssertionError("Key insertion failed");
            });
            click(context, 16, 92, InputConstants.MOUSE_BUTTON_LEFT);
            click(context, 85, 52, InputConstants.MOUSE_BUTTON_LEFT);
            picture(context, "keys-equipped");
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                if (KeyRingItem.keys(KeySlot.of(player).getItem()).size() != 1 || !player.inventoryMenu.getCarried().isEmpty()
                        || !player.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE)
                        || remnant && (!player.getItemBySlot(EquipmentSlot.SADDLE).is(Items.ELYTRA)
                        || player.getItemBySlot(EquipmentSlot.BODY).isEmpty()))
                    throw new AssertionError("Key slot did not coexist with worn gear");
            });
            if (!remnant) observe(context);
            context.setScreen(() -> null);
            world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().setGameMode(GameType.CREATIVE));
            context.waitFor(c -> c.player.isCreative());
            context.runOnClient(c -> c.setScreenAndShow(new CreativeModeInventoryScreen(c.player, c.level.enabledFeatures(), false)));
            context.waitForScreen(CreativeModeInventoryScreen.class);
            click(context, 179, 148, InputConstants.MOUSE_BUTTON_LEFT);
            picture(context, "keys-creative");
            click(context, 160, 18, InputConstants.MOUSE_BUTTON_LEFT);
            click(context, 17, 62, InputConstants.MOUSE_BUTTON_LEFT);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                if (KeySlot.of(player).hasItem() || KeyRingItem.keys(player.getInventory().getItem(9)).size() != 1)
                    throw new AssertionError("Creative key removal lost the ring");
            });
            click(context, 17, 62, InputConstants.MOUSE_BUTTON_LEFT);
            click(context, 160, 18, InputConstants.MOUSE_BUTTON_LEFT);
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                if (KeyRingItem.keys(KeySlot.of(player).getItem()).size() != 1 || !player.getInventory().getItem(9).isEmpty())
                    throw new AssertionError("Creative key equip did not reach server");
            });
            if (!remnant) observe(context);
            context.setScreen(() -> null);
        }
    }

    private static void observe(ClientGameTestContext context) {
        var stops = new AtomicInteger();
        var variant = context.computeOnClient(c -> {
            var provider = ObserverScreenProviders.discover().get("locksmith_inventory");
            var initial = provider.capture(c.gui.screen(), 1).orElseThrow();
            boolean creative = initial.variant().equals("creative_inventory");
            if (initial.slots().size() != (creative ? 41 : 46) || initial.slots().stream().anyMatch(
                    item -> item.is(LocksmithItems.KEY_RING) || LocksmithItems.isBoundKey(item) || item.has(LocksmithDataComponents.KEY_BINDING)))
                throw new AssertionError("Private key captured");
            c.setScreenAndShow(null);
            var local = c.player.containerMenu;
            var handle = provider.create(new ObserverScreenContext(c.player.getUUID(), "Target", stops::incrementAndGet), initial);
            c.setScreenAndShow(handle.screen());
            var view = (AbstractContainerScreen<?>)handle.screen();
            int chest = creative ? 1 : 6;
            if (!view.getMenu().getSlot(chest).getItem().is(Items.DIAMOND_CHESTPLATE))
                throw new AssertionError("Missing initial equipment");
            var changed = new ArrayList<>(initial.slots());
            changed.set(chest, new ItemStack(Items.IRON_CHESTPLATE));
            handle.applySnapshot(new ObserverScreenSnapshot(initial.familyId(), initial.variant(), 1, 2, initial.title(),
                    changed, initial.data(), initial.metadata(), initial.ownerPayload()));
            handle.applySnapshot(initial);
            handle.applyCursor(new ObserverRemoteCursor(2, 80, 40, 320, 240, new ItemStack(Items.APPLE, 3)));
            handle.applyCursor(new ObserverRemoteCursor(1, 0, 0, 320, 240, ItemStack.EMPTY));
            var layout = (KeyTestLayout)view;
            var click = new MouseButtonEvent(layout.locksmith$left() + (creative ? 160 : 85),
                    layout.locksmith$top() + (creative ? 18 : 52), new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
            ClientPacketProbe.sends = 0;
            view.mouseClicked(click, false);
            view.mouseDragged(click, 3, 3);
            view.mouseReleased(click);
            view.mouseScrolled(80, 70, 0, -1);
            view.keyPressed(new KeyEvent(69, 0, 0, false));
            view.charTyped(new CharacterEvent('x'));
            if (ClientPacketProbe.sends != 0 || stops.get() != 0 || c.player.containerMenu != local
                    || !view.getMenu().getSlot(chest).getItem().is(Items.IRON_CHESTPLATE)
                    || view.getMenu().getCarried().getCount() != 3 || provider.capture(view, 3).isPresent()
                    || !KeySlot.of(c.player).hasItem() || view.getMenu().slots.stream().anyMatch(
                            slot -> slot.getItem().is(LocksmithItems.KEY_RING)))
                throw new AssertionError("Observer input or snapshot isolation failed");
            return initial.variant();
        });
        picture(context, "keys-observer-" + variant);
        context.runOnClient(c -> {
            ClientPacketProbe.sends = 0;
            c.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
            c.gui.screen().onClose();
            if (stops.get() != 1 || ClientPacketProbe.sends != 0) throw new AssertionError("Observer close failed");
        });
    }

    private static void picture(ClientGameTestContext context, String name) {
        context.getInput().setCursorPos(15, 15);
        context.runOnClient(c -> c.gui.toastManager().clear());
        context.waitTicks(6);
        context.takeScreenshot(name);
    }

    private static void click(ClientGameTestContext context, int x, int y, int button) {
        int[] pos = context.computeOnClient(c -> {
            var layout = (KeyTestLayout)c.gui.screen();
            var window = c.getWindow();
            return new int[]{
                    (int)Math.round((layout.locksmith$left() + x) * (double)window.getScreenWidth() / window.getGuiScaledWidth()),
                    (int)Math.round((layout.locksmith$top() + y) * (double)window.getScreenHeight() / window.getGuiScaledHeight())};
        });
        context.getInput().setCursorPos(pos[0], pos[1]);
        context.waitTicks(2);
        context.getInput().pressMouse(button);
        context.waitTicks(5);
    }
}
