package dev.totem.locksmith.registry;

import dev.totem.locksmith.domain.KeyMaterial;
import dev.totem.locksmith.item.BoundKeyItem;
import dev.totem.locksmith.item.KeyRingItem;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTabOutput;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.function.Function;

public final class LocksmithItems {
    public static final Item PADLOCK = register("padlock", properties -> new Item(properties.stacksTo(16)));
    private static final EnumMap<KeyMaterial, Item> BLANKS = new EnumMap<>(KeyMaterial.class);
    private static final EnumMap<KeyMaterial, BoundKeyItem> BOUND = new EnumMap<>(KeyMaterial.class);

    static {
        for (var material : KeyMaterial.values()) {
            BLANKS.put(material, register("key_blank" + material.suffix(),
                    properties -> new Item(keyProperties(material, properties))));
            BOUND.put(material, register("bound_key" + material.suffix(),
                    properties -> new BoundKeyItem(keyProperties(material, properties))));
        }
    }

    public static final Item KEY_BLANK = blank(KeyMaterial.IRON);
    public static final BoundKeyItem BOUND_KEY = bound(KeyMaterial.IRON);
    public static final Item KEY_RING = register("key_ring", KeyRingItem::new);
    private static boolean initialized;

    private LocksmithItems() {
    }

    private static Item.Properties keyProperties(KeyMaterial material, Item.Properties properties) {
        return material == KeyMaterial.NETHERITE ? properties.fireResistant() : properties;
    }

    public static Item blank(KeyMaterial material) { return BLANKS.get(material); }
    public static BoundKeyItem bound(KeyMaterial material) { return BOUND.get(material); }

    public static KeyMaterial blankMaterial(ItemStack stack) {
        for (var entry : BLANKS.entrySet()) {
            if (stack.is(entry.getValue())) return entry.getKey();
        }
        return null;
    }

    public static boolean isBoundKey(ItemStack stack) {
        return BOUND.containsValue(stack.getItem());
    }

    public static synchronized void register() {
        if (initialized) return;
        ResourceKey<CreativeModeTab> tabKey = ResourceKey.create(
                Registries.CREATIVE_MODE_TAB,
                Identifier.fromNamespaceAndPath("totem-locksmith", "main")
        );
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tabKey,
                FabricCreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.totem_locksmith.main"))
                        .icon(() -> new ItemStack(PADLOCK))
                        .build());
        CreativeModeTabEvents.modifyOutputEvent(tabKey).register(LocksmithItems::addCreativeItems);
        initialized = true;
    }

    private static <T extends Item> T register(String path, Function<Item.Properties, T> factory) {
        Identifier id = Identifier.fromNamespaceAndPath("totem", "locksmith/" + path);
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        T item = factory.apply(new Item.Properties().setId(key));
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static void addCreativeItems(FabricCreativeModeTabOutput output) {
        output.accept(PADLOCK);
        for (var material : KeyMaterial.values()) {
            output.accept(blank(material));
            output.accept(bound(material));
        }
        output.accept(KEY_RING);
    }
}
