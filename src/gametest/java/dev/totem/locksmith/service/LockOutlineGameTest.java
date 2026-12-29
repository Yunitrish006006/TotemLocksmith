package dev.totem.locksmith.service;

import dev.totem.locksmith.domain.LockLocation;
import dev.totem.locksmith.component.KeyBinding;
import dev.totem.locksmith.component.LocksmithDataComponents;
import dev.totem.locksmith.domain.MemberEntry;
import dev.totem.locksmith.domain.MemberRole;
import dev.totem.locksmith.network.LockOutlinePayload;
import dev.totem.locksmith.network.LockOutlinePayload.Kind;
import dev.totem.locksmith.persistence.LockMarkerAttachments;
import dev.totem.locksmith.persistence.LocksmithSavedData;
import dev.totem.locksmith.registry.LocksmithItems;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;

import java.util.List;
import java.util.UUID;

public final class LockOutlineGameTest {
    @GameTest(maxTicks = 40)
    public void previewIsReadOnlyAndRoleLossHidesOtherMembers(GameTestHelper helper) {
        var level = helper.getLevel();
        var data = LocksmithSavedData.forServer(level.getServer());
        var owner = helper.makeMockServerPlayerInLevel();
        var viewer = helper.makeMockServerPlayerInLevel();
        var origin = new BlockPos(1, 3, 1);
        helper.setBlock(origin, Blocks.TRAPPED_CHEST);
        helper.setBlock(origin.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST));
        helper.setBlock(origin.below().east(), Blocks.BARREL);
        var root = helper.absolutePos(origin);
        var hopper = helper.absolutePos(origin.below());
        var barrel = helper.absolutePos(origin.below().east());
        var location = LockLocation.of(level, root);
        try {
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LocksmithItems.PADLOCK));
            var preview = LockOutlineService.inspect(owner, root);
            require(preview.kind() == Kind.AVAILABLE && preview.positions().size() == 3
                    && preview.positions().containsAll(List.of(root, hopper, barrel)), "Missing preview members");
            require(data.findAt(location).isEmpty() && owner.getMainHandItem().getCount() == 1
                    && LockMarkerAttachments.read(level.getBlockEntity(root)).isEmpty(), "Preview mutated lock state");
            require(LocksmithAuthority.applyPadlock(owner, level, root, InteractionHand.MAIN_HAND), "Apply failed");
            require(LockOutlineService.inspect(owner, hopper).kind() == Kind.OWNER, "Owner not recognized on connector");
            var record = data.findAt(location).orElseThrow();
            viewer.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(LocksmithItems.BOUND_KEY));
            require(!LockOutlinePayload.inspecting(viewer), "Unbound creative key triggered inspection");
            viewer.getOffhandItem().set(LocksmithDataComponents.KEY_BINDING,
                    new KeyBinding(record.id(), UUID.randomUUID(), record.keyEpoch()));
            require(LockOutlinePayload.inspecting(viewer), "Offhand key did not trigger inspection");
            requireConflict(LockOutlineService.inspect(viewer, root), root);
            for (var role : List.of(MemberRole.MANAGER, MemberRole.USER, MemberRole.BLOCKED)) {
                var updated = record.withMembers(List.of(new MemberEntry(viewer.getUUID(), "Viewer", role)));
                require(data.replace(record, updated), "Role update failed");
                record = updated;
                var view = LockOutlineService.inspect(viewer, barrel);
                if (role == MemberRole.MANAGER) {
                    require(view.kind() == Kind.MANAGER && view.positions().equals(preview.positions()), "Manager view");
                } else {
                    requireConflict(view, barrel);
                }
            }
            LockMarkerAttachments.clear(level.getBlockEntity(barrel));
            requireConflict(LockOutlineService.inspect(owner, root), root);
            requireConflict(LockOutlineService.inspect(owner, barrel), barrel);
        } finally {
            data.findAt(location).ifPresent(record -> data.remove(record.id()));
            owner.discard();
            viewer.discard();
        }
        helper.succeed();
    }

    @GameTest(maxTicks = 40)
    public void previewRejectsConflictingMarkerAndUnloadedTargets(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        var level = helper.getLevel();
        var origin = new BlockPos(1, 3, 1);
        helper.setBlock(origin, Blocks.CHEST);
        helper.setBlock(origin.below(), Blocks.HOPPER);
        var root = helper.absolutePos(origin);
        var hopper = helper.absolutePos(origin.below());
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            require(!LockOutlinePayload.inspecting(player), "Idle player triggered inspection");
            player.setShiftKeyDown(true);
            require(LockOutlinePayload.inspecting(player) && LockOutlineService.inspect(player, root) == null,
                    "Sneaking must not preview unlocked containers");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LocksmithItems.PADLOCK));
            requireConflict(LockOutlineService.inspect(player, hopper), hopper);
            LockMarkerAttachments.write(level.getBlockEntity(hopper), UUID.randomUUID());
            requireConflict(LockOutlineService.inspect(player, root), root);
            require(!LocksmithAuthority.applyPadlock(player, level, root, InteractionHand.MAIN_HAND),
                    "Preview and application disagree on conflicting marker");
            var distant = root.offset(200000, 0, 0);
            require(!level.hasChunkAt(distant) && LockOutlineService.inspect(player, distant) == null
                    && !level.hasChunkAt(distant), "Inspection loaded a remote chunk");
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    private static void requireConflict(LockOutlinePayload view, BlockPos target) {
        require(view.kind() == Kind.CONFLICT && view.positions().equals(List.of(target)), "Private network disclosed");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
