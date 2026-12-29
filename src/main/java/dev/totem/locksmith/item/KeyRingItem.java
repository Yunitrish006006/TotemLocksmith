package dev.totem.locksmith.item;

import dev.totem.locksmith.component.LocksmithDataComponents;
import dev.totem.locksmith.registry.LocksmithItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The cursor trades one whole key at a time. Never treat arbitrary nested containers as keys. */
public final class KeyRingItem extends Item {
    public static final int CAPACITY = 8;

    public KeyRingItem(Properties properties) {
        super(properties.stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));
    }

    public static boolean bound(ItemStack stack) {
        return LocksmithItems.isBoundKey(stack) && stack.getCount() == 1
                && stack.has(LocksmithDataComponents.KEY_BINDING)
                && !stack.has(DataComponents.CONTAINER) && !stack.has(DataComponents.BUNDLE_CONTENTS);
    }

    private static boolean validRing(ItemStack stack) {
        if (!stack.is(LocksmithItems.KEY_RING) || stack.getCount() != 1
                || stack.has(DataComponents.BUNDLE_CONTENTS)) return false;
        var contents = stack.get(DataComponents.CONTAINER);
        return contents != null && contents.size() <= CAPACITY && contents.itemCopies().allMatch(KeyRingItem::bound);
    }

    public static boolean equippable(ItemStack stack) {
        return bound(stack) || validRing(stack);
    }

    public static List<ItemStack> keys(ItemStack stack) {
        if (bound(stack)) return List.of(stack);
        return validRing(stack) ? stack.get(DataComponents.CONTAINER).itemCopies().toList() : List.of();
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack ring, ItemStack cursor, Slot slot, ClickAction action,
                                             Player player, SlotAccess carried) {
        if (action != ClickAction.SECONDARY || !slot.allowModification(player) || !validRing(ring)) return false;
        var contents = new ArrayList<>(ring.get(DataComponents.CONTAINER).itemCopies().toList());
        if (cursor.isEmpty()) {
            if (contents.isEmpty() || !carried.set(contents.removeLast())) return true;
        } else {
            if (!bound(cursor) || contents.size() == CAPACITY) return true;
            contents.add(cursor.copy());
            if (!carried.set(ItemStack.EMPTY)) return true;
        }
        ring.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        slot.setChanged();
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> text, TooltipFlag flag) {
        var keys = keys(stack);
        text.accept(Component.translatable("tooltip.totem.locksmith.ring_count", keys.size(), CAPACITY)
                .withStyle(ChatFormatting.GOLD));
        for (var key : keys) {
            text.accept(key.getHoverName().copy().append("  ").append(BoundKeyItem.usesText(key))
                    .withStyle(ChatFormatting.GRAY));
        }
        text.accept(Component.translatable("tooltip.totem.locksmith.ring_use").withStyle(ChatFormatting.GRAY));
    }
}
