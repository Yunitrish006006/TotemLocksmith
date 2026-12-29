package dev.totem.locksmith.service;

import dev.totem.locksmith.component.KeyBinding;
import dev.totem.locksmith.component.LocksmithDataComponents;
import dev.totem.locksmith.domain.*;
import dev.totem.locksmith.item.KeyRingItem;
import dev.totem.locksmith.menu.KeySlot;
import dev.totem.locksmith.network.LockOutlinePayload;
import dev.totem.locksmith.registry.LocksmithItems;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class KeyRingGameTest {
    @GameTest
    public void equipAndValidateWholeRing(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var slot = KeySlot.of(player);
        var menu = player.inventoryMenu;
        var first = lock(1);
        var second = lock(2);
        var ring = new ItemStack(LocksmithItems.KEY_RING);
        player.getInventory().setItem(9, ring);
        for (var lock : List.of(first, second)) {
            menu.setCarried(key(lock));
            menu.clicked(9, 1, ContainerInput.PICKUP, player);
            check(menu.getCarried().isEmpty(), "Insertion failed");
        }
        check(!opens(player, first), "Ordinary inventory granted access");
        menu.clicked(9, 0, ContainerInput.QUICK_MOVE, player);
        check(slot.hasItem() && !menu.getSlot(9).hasItem(), "Equip failed");
        check(opens(player, first) && opens(player, second), "Ring failed to match both locks");
        check(!LockOutlinePayload.inspecting(player), "Equipped keys kept outlines active");
        check(!opens(player, first.withKeys(List.of())) && !opens(player, second.rotateKeys()), "Stale key accepted");
        check(!opens(player, first.withMembers(List.of(new MemberEntry(player.getUUID(), "Blocked", MemberRole.BLOCKED)))),
                "Key bypassed block");
        var data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.registryAccess());
        player.saveWithoutId(data);
        slot.set(ItemStack.EMPTY);
        player.load(TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), data.buildResult()));
        check(opens(player, first) && opens(player, second), "Player save lost ring");
        menu.clicked(slot.index, 1, ContainerInput.PICKUP, player);
        check(ItemStack.matches(menu.getCarried(), key(second)) && !opens(player, second) && opens(player, first),
                "Removal lost key data or retained authority");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(slot.index, 0, ContainerInput.QUICK_MOVE, player);
        check(!slot.hasItem() && !opens(player, first), "Unequip retained authority");
        player.setItemInHand(InteractionHand.OFF_HAND, menu.getSlot(9).remove(1));
        check(opens(player, first) && LockOutlinePayload.inspecting(player), "Offhand ring not recognized");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        slot.set(key(second));
        check(opens(player, second) && !opens(player, first), "Single key failed");
        helper.succeed();
    }

    @GameTest
    public void capacityAndMalformedContents(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var menu = player.inventoryMenu;
        var slot = KeySlot.of(player);
        var ring = new ItemStack(LocksmithItems.KEY_RING);
        var key = key(lock(1));
        for (var item : List.of(Items.DIRT, LocksmithItems.BOUND_KEY, LocksmithItems.KEY_BLANK))
            check(!slot.mayPlace(new ItemStack(item)), "Accepted invalid slot item");
        slot.set(ring);
        for (int i = 0; i <= 8; i++) {
            menu.setCarried(key.copy());
            menu.clicked(slot.index, 1, ContainerInput.PICKUP, player);
            check(menu.getCarried().isEmpty() == (i < 8), "Capacity check lost a key");
        }
        check(KeyRingItem.keys(ring).size() == 8, "Wrong key count");
        for (var invalid : List.of(Collections.nCopies(9, key), List.of(key, new ItemStack(LocksmithItems.KEY_RING)),
                List.of(key, new ItemStack(Items.DIRT)), List.of(key.copyWithCount(2)))) {
            ring.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(invalid));
            check(!slot.mayPlace(ring) && KeyRingItem.keys(ring).isEmpty(), "Malformed ring accepted");
        }
        // A future capacity change must not destroy recoverable items in existing player saves.
        ring.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(Collections.nCopies(9, key)));
        var data = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.registryAccess());
        player.saveWithoutId(data);
        slot.set(ItemStack.EMPTY);
        player.load(TagValueInput.create(ProblemReporter.DISCARDING, player.registryAccess(), data.buildResult()));
        check(ItemStack.matches(slot.getItem(), ring) && KeyRingItem.keys(slot.getItem()).isEmpty(),
                "Existing malformed ring was lost or granted access");
        slot.set(ItemStack.EMPTY);
        menu.setCarried(ItemStack.EMPTY);
        helper.succeed();
    }

    @GameTest
    public void deathAndRespawnRespectKeepInventory(GameTestHelper helper) {
        var level = helper.getLevel();
        // Mock players spawn at world origin, which may be outside the ticking test chunks.
        var local = new BlockPos(1, 2, 1);
        helper.setBlock(local.below(), Blocks.STONE);
        var pos = helper.absolutePos(local);
        var expected = new java.util.HashMap<Boolean, ItemStack>();
        var previous = level.getGameRules().get(GameRules.KEEP_INVENTORY);
        try {
            for (boolean keep : List.of(true, false)) {
                level.getGameRules().set(GameRules.KEEP_INVENTORY, keep, level.getServer());
                var player = helper.makeMockServerPlayerInLevel();
                player.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
                var ring = new ItemStack(LocksmithItems.KEY_RING);
                ring.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(key(lock(1)))));
                expected.put(keep, ring);
                KeySlot.of(player).set(ring.copy());
                player.die(level.damageSources().generic());
                var replacement = helper.makeMockServerPlayerInLevel();
                ServerPlayerEvents.COPY_FROM.invoker().copyFromPlayer(player, replacement, false);
                check(!KeySlot.of(player).hasItem() && ItemStack.matches(KeySlot.of(replacement).getItem(),
                        keep ? ring : ItemStack.EMPTY), "Wrong respawn contents");
            }
        } finally {
            level.getGameRules().set(GameRules.KEEP_INVENTORY, previous, level.getServer());
        }
        helper.runAtTickTime(5, () -> {
            expected.forEach((keep, ring) -> {
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4),
                        item -> ItemStack.matches(item.getItem(), ring));
                check(drops.size() == (keep ? 0 : 1), "keepInventory=" + keep + ", dropped rings=" + drops.size());
                drops.forEach(ItemEntity::discard);
            });
            helper.succeed();
        });
    }

    private static boolean opens(ServerPlayer player, LockRecord lock) {
        return LockAccessPolicy.evaluate(lock, LocksmithAccessService.playerActor(player, lock), AccessOperation.OPEN, true).allowed();
    }

    private static LockRecord lock(int x) {
        var root = new LockLocation("minecraft:overworld", x, 66, 1);
        return LockRecord.create(UUID.randomUUID(), UUID.randomUUID(), "Owner", root,
                List.of(new LogicalContainerNode(ContainerKind.BARREL, List.of(root))), List.of())
                .withKeys(List.of(new KeyGrant(UUID.randomUUID(), "Home", 0)));
    }

    private static ItemStack key(LockRecord lock) {
        var key = new ItemStack(LocksmithItems.BOUND_KEY);
        key.set(LocksmithDataComponents.KEY_BINDING, new KeyBinding(lock.id(), lock.keys().getFirst().keyId(), 0));
        key.set(DataComponents.CUSTOM_NAME, Component.literal("Home"));
        return key;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
