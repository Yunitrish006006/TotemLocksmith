package dev.totem.locksmith.client;

import dev.totem.core.api.v1.client.observer.*;
import dev.totem.locksmith.menu.KeySlot;
import dev.totem.locksmith.registry.LocksmithItems;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.client.ClientRecipeBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.*;
import net.minecraft.client.multiplayer.chat.ChatAbilities;
import net.minecraft.client.player.ItemActivation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import com.mojang.authlib.GameProfile;
import net.minecraft.network.chat.Component;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Private equipment is always redacted. When Remnant extends the native inventory it owns
 * the combined projection, which also stops before this slot. Never compete for a screen.
 */
public final class KeyInventoryObserver implements ObserverScreenProvider, Predicate<Screen> {
    private static final String SURVIVAL = "inventory";
    private static final String CREATIVE = "creative_inventory";
    private static final int VANILLA = InventoryMenu.SHIELD_SLOT + 1;

    private static Minecraft client() {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread()) throw new IllegalStateException("Inventory observation requires client thread");
        return mc;
    }

    @Override public String familyId() { return "locksmith_inventory"; }
    @Override public int protocolVersion() { return 1; }
    @Override public Set<String> variants() { return Set.of(SURVIVAL, CREATIVE); }

    @Override public boolean test(Screen screen) {
        var player = client().player;
        if (player == null || screen == null || KeySlot.of(player).index != VANILLA) return false;
        if (screen.getClass() == InventoryScreen.class) return ((InventoryScreen)screen).getMenu() == player.inventoryMenu;
        return screen.getClass() == CreativeModeInventoryScreen.class
                && ((CreativeModeInventoryScreen)screen).isInventoryOpen();
    }

    private static ItemStack visible(ItemStack item) {
        if (item.isEmpty() || item.is(LocksmithItems.BOUND_KEY) || item.is(LocksmithItems.KEY_RING)) return ItemStack.EMPTY;
        return new ItemStack(item.getItem(), Math.min(item.getCount(), item.getMaxStackSize()));
    }

    @Override public Optional<ObserverScreenSnapshot> capture(Screen screen, long sequence) {
        if (!test(screen)) return Optional.empty();
        boolean creative = screen instanceof CreativeModeInventoryScreen;
        int start = creative ? InventoryMenu.ARMOR_SLOT_START : 0;
        var slots = client().player.inventoryMenu.slots.subList(start, VANILLA).stream()
                .map(slot -> visible(slot.getItem())).toList();
        return Optional.of(new ObserverScreenSnapshot(familyId(), creative ? CREATIVE : SURVIVAL,
                protocolVersion(), sequence, Component.translatable("container.inventory"), slots,
                new int[0], Map.of(), new byte[0]));
    }

    private boolean valid(ObserverScreenSnapshot snapshot) {
        return supports(snapshot) && snapshot.slots().size() == VANILLA - firstSlot(snapshot)
                && snapshot.data().length == 0 && snapshot.metadata().isEmpty() && snapshot.ownerPayload().length == 0;
    }

    private static int firstSlot(ObserverScreenSnapshot snapshot) {
        return CREATIVE.equals(snapshot.variant()) ? InventoryMenu.ARMOR_SLOT_START : 0;
    }

    @Override public ObserverScreenHandle create(ObserverScreenContext context, ObserverScreenSnapshot initial) {
        var mc = client();
        if (!valid(initial) || mc.player == null) throw new IllegalArgumentException("Invalid key inventory snapshot");
        var target = new RemotePlayer(mc.level, new GameProfile(context.targetId(), context.targetName()));
        target.setId(-1 - (context.targetId().hashCode() & 0x7ffffffe));
        var state = new State(context.stopObserving());
        Screen view;
        if (CREATIVE.equals(initial.variant())) {
            // Creative's ItemPickerMenu changes its owner's containerMenu. Isolate it from the viewer.
            var owner = new LocalPlayer(mc, mc.level, mc.player.connection, new StatsCounter(), new ClientRecipeBook(),
                    Input.EMPTY, false, ChatAbilities.NO_RESTRICTIONS, new ItemActivation());
            owner.getAbilities().instabuild = true;
            view = new CreativeView(owner, target, state);
        } else {
            view = new SurvivalView(target, state);
        }
        var handle = new ObserverScreenHandle() {
            private long sequence = -1, cursorSequence = -1;
            @Override public Screen screen() { client(); return view; }
            @Override public void applySnapshot(ObserverScreenSnapshot next) {
                client();
                if (state.stopped || !valid(next) || !initial.variant().equals(next.variant())
                        || next.sequence() <= sequence) return;
                var slots = next.slots();
                for (int i = 0; i < slots.size(); i++)
                    target.inventoryMenu.getSlot(firstSlot(next) + i).set(visible(slots.get(i)));
                sequence = next.sequence();
            }
            @Override public void applyCursor(ObserverRemoteCursor cursor) {
                client();
                if (state.stopped || cursor.sequence() <= cursorSequence) return;
                state.cursor = cursor;
                ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)view).getMenu()
                        .setCarried(visible(cursor.carriedStack()));
                cursorSequence = cursor.sequence();
            }
        };
        handle.applySnapshot(initial);
        return handle;
    }

    private static final class State {
        private final Runnable stop;
        private boolean stopped;
        private ObserverRemoteCursor cursor;
        State(Runnable stop) { this.stop = stop; }
        void close() {
            if (!stopped) {
                stopped = true;
                stop.run();
            }
        }
        void pointer(GuiGraphicsExtractor graphics, int width, int height) {
            if (cursor == null) return;
            int x = (int) cursor.screenX(0, width);
            int y = (int) cursor.screenY(0, height);
            graphics.fill(x - 3, y, x + 4, y + 1, 0xFFFFFFFF);
            graphics.fill(x, y - 3, x + 1, y + 4, 0xFFFFFFFF);
        }
        void carried(GuiGraphicsExtractor graphics, AbstractContainerMenu menu, int width, int height) {
            if (cursor == null || menu.getCarried().isEmpty()) return;
            int x = (int) cursor.screenX(0, width) - 8;
            int y = (int) cursor.screenY(0, height) - 8;
            graphics.item(menu.getCarried(), x, y);
            graphics.itemDecorations(client().font, menu.getCarried(), x, y);
        }
    }

    public static final class SurvivalView extends InventoryScreen implements ObserverReadOnlyScreen {
        public final RemotePlayer target;
        private final State state;
        private SurvivalView(RemotePlayer target, State state) {
            super(target);
            this.target = target;
            this.state = state;
        }
        @Override public void extractCarriedItem(GuiGraphicsExtractor graphics) {
            state.carried(graphics, menu, width, height);
        }
        @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
            super.extractRenderState(graphics);
            state.pointer(graphics, width, height);
        }
        @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubled) { return true; }
        @Override public boolean mouseReleased(MouseButtonEvent e) { return true; }
        @Override public boolean mouseDragged(MouseButtonEvent e, double x, double y) { return true; }
        @Override public boolean mouseScrolled(double x, double y, double dx, double dy) { return true; }
        @Override public boolean keyPressed(KeyEvent e) { if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) onClose(); return true; }
        @Override public boolean keyReleased(KeyEvent e) { return true; }
        @Override public boolean charTyped(CharacterEvent e) { return true; }
        @Override public boolean preeditUpdated(PreeditEvent e) { return true; }
        @Override protected void slotClicked(net.minecraft.client.gui.components.inventory.SlotWidget slot, int index, int button, ContainerInput input) { }
        @Override protected void handleSlotStateChanged(int a, int b, boolean c) { }
        @Override public void containerTick() { }
        @Override public void removed() { }
        @Override public void onClose() { state.close(); }
    }

    public static final class CreativeView extends CreativeModeInventoryScreen implements ObserverReadOnlyScreen {
        public final LocalPlayer owner;
        public final RemotePlayer target;
        public final CreativeModeTab tab;
        private final State state;
        private CreativeView(LocalPlayer owner, RemotePlayer target, State state) {
            super(owner, owner.connection.enabledFeatures(), false);
            this.owner = owner;
            this.target = target;
            this.state = state;
            this.tab = CreativeModeTabs.tabs().stream().filter(t -> t.getType() == CreativeModeTab.Type.INVENTORY)
                    .findFirst().orElseThrow();
        }
        @Override public void extractCarriedItem(GuiGraphicsExtractor graphics) {
            state.carried(graphics, menu, width, height);
        }
        @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
            super.extractRenderState(graphics);
            state.pointer(graphics, width, height);
        }
        @Override public boolean mouseClicked(MouseButtonEvent e, boolean doubled) { return true; }
        @Override public boolean mouseReleased(MouseButtonEvent e) { return true; }
        @Override public boolean mouseDragged(MouseButtonEvent e, double x, double y) { return true; }
        @Override public boolean mouseScrolled(double x, double y, double dx, double dy) { return true; }
        @Override public boolean keyPressed(KeyEvent e) { if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) onClose(); return true; }
        @Override public boolean keyReleased(KeyEvent e) { return true; }
        @Override public boolean charTyped(CharacterEvent e) { return true; }
        @Override public boolean preeditUpdated(PreeditEvent e) { return true; }
        @Override protected void slotClicked(net.minecraft.client.gui.components.inventory.SlotWidget slot, int index, int button, ContainerInput input) { }
        @Override protected void handleSlotStateChanged(int a, int b, boolean c) { }
        @Override public void containerTick() { }
        @Override public void removed() { }
        @Override public void onClose() { state.close(); }
    }
}
