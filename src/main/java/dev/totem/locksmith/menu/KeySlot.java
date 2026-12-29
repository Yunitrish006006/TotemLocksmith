package dev.totem.locksmith.menu;

import dev.totem.locksmith.item.KeyRingItem;
import net.minecraft.resources.Identifier;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Private to this inventory menu, including when the menu belongs to a detached Observer inventory. */
public final class KeySlot extends Slot {
    public static final int X = 77, Y = 44;
    public static final int CREATIVE_X = 152, CREATIVE_Y = 10;
    private static final Identifier ICON = Identifier.fromNamespaceAndPath("totem", "container/slot/key");

    public KeySlot() {
        super(new SimpleContainer(1), 0, X, Y, Section.EQUIPMENT);
    }

    public static KeySlot of(Player player) {
        var slots = player.inventoryMenu.slots;
        if (slots.getLast() instanceof KeySlot keys) return keys;
        for (var slot : slots) if (slot instanceof KeySlot keys) return keys;
        throw new IllegalStateException("Missing Locksmith key slot");
    }

    @Override public boolean mayPlace(ItemStack stack) { return KeyRingItem.equippable(stack); }
    @Override public int getMaxStackSize() { return 1; }
    @Override public Identifier getNoItemIcon() { return ICON; }
}
