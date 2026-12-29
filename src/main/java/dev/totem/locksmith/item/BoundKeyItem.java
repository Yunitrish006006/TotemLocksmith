package dev.totem.locksmith.item;

import dev.totem.locksmith.component.KeyBinding;
import dev.totem.locksmith.component.LocksmithDataComponents;
import dev.totem.locksmith.domain.KeyUses;
import net.minecraft.util.Mth;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

public final class BoundKeyItem extends Item {
    public BoundKeyItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> textConsumer,
            TooltipFlag flag
    ) {
        KeyBinding binding = stack.get(LocksmithDataComponents.KEY_BINDING);
        if (binding == null) {
            textConsumer.accept(Component.translatable("tooltip.totem.locksmith.key_unbound")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        textConsumer.accept(Component.translatable("tooltip.totem.locksmith.key_bound")
                .withStyle(ChatFormatting.GRAY));
        textConsumer.accept(usesText(stack).withStyle(ChatFormatting.GOLD));
        textConsumer.accept(Component.translatable("tooltip.totem.locksmith.key_epoch", binding.epoch())
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    static net.minecraft.network.chat.MutableComponent usesText(ItemStack stack) {
        var uses = stack.getOrDefault(LocksmithDataComponents.KEY_USES, KeyUses.UNLIMITED);
        return Component.translatable("tooltip.totem.locksmith.key_uses", uses.display());
    }

    private float fraction(ItemStack stack) {
        var uses = stack.getOrDefault(LocksmithDataComponents.KEY_USES, KeyUses.UNLIMITED);
        return uses.limited() ? (float) uses.remaining() / uses.limit() : 1f;
    }

    // Let vanilla draw its bar without making the item damageable or repairable.
    @Override public boolean isBarVisible(ItemStack stack) { return fraction(stack) < 1f; }
    @Override public int getBarWidth(ItemStack stack) { return Math.max(1, Math.round(13 * fraction(stack))); }
    @Override public int getBarColor(ItemStack stack) { return Mth.hsvToRgb(fraction(stack) / 3f, 1f, 1f); }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(LocksmithDataComponents.KEY_BINDING);
    }
}
