package dev.totem.locksmith.service;

import dev.totem.locksmith.component.LocksmithDataComponents;
import dev.totem.locksmith.domain.AccessActor;
import dev.totem.locksmith.domain.AccessOperation;
import dev.totem.locksmith.domain.KeyGrant;
import dev.totem.locksmith.domain.LockAccessPolicy;
import dev.totem.locksmith.domain.LockRecord;
import dev.totem.locksmith.domain.MemberRole;
import dev.totem.locksmith.item.KeyRingItem;
import dev.totem.locksmith.menu.KeySlot;
import dev.totem.locksmith.mixin.CompoundContainerAccessor;
import dev.totem.locksmith.persistence.LocksmithSavedData;
import dev.totem.locksmith.registry.LocksmithGameRules;
import dev.totem.locksmith.registry.LocksmithItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Only the successful server menu-open path spends a grant. All access probes stay pure. */
public final class KeyUseService {
    private KeyUseService() {}

    public interface Holder {
        LastUse locksmith$lastUse();
    }

    public record LastUse(AbstractContainerMenu menu, Container container, UUID lockId, int epoch) {}

    public static boolean stillValid(ServerPlayer player, BaseContainerBlockEntity block) {
        if (LocksmithAccessService.mayOpen(player, block.getBlockPos())) return true;
        // The spent grant is already gone. Only the exact paid menu may finish that last visit.
        var paid = ((Holder) player).locksmith$lastUse();
        if (paid == null || paid.menu() != player.containerMenu || player.level() != block.getLevel()) return false;
        if (paid.container() != block && !(paid.container() instanceof CompoundContainer pair && pair.contains(block)))
            return false;
        var lock = LocksmithAccessService.resolve(player.level(), block.getBlockPos());
        return lock.status() == ResolvedLock.Status.ACTIVE && lock.record().filter(record ->
                record.id().equals(paid.lockId()) && record.keyEpoch() == paid.epoch()
                        && record.member(player.getUUID()).filter(member -> member.role() == MemberRole.BLOCKED).isEmpty())
                .isPresent();
    }

    public static LastUse opened(ServerPlayer player) {
        var menu = player.containerMenu;
        if (menu.slots.isEmpty()) return null;
        // Vanilla chest, barrel and hopper menus expose their backing container before player slots.
        Container container = menu.getSlot(0).container;
        Container first = container;
        if (container instanceof CompoundContainerAccessor pair) first = pair.locksmith$first();
        if (!(first instanceof BaseContainerBlockEntity block) || block.getLevel() != player.level()) return null;
        var resolved = LocksmithAccessService.resolve(player.level(), block.getBlockPos());
        if (container instanceof CompoundContainerAccessor pair
                && pair.locksmith$second() instanceof BaseContainerBlockEntity second
                && !resolved.equals(LocksmithAccessService.resolve(player.level(), second.getBlockPos()))) {
            player.closeContainer();
            return null;
        }
        if (resolved.status() == ResolvedLock.Status.UNLOCKED) return null;
        if (resolved.status() != ResolvedLock.Status.ACTIVE) {
            player.closeContainer();
            return null;
        }
        var record = resolved.record().orElseThrow();
        var actor = LocksmithAccessService.playerActor(player, record);
        boolean physical = LocksmithGameRules.requirePhysicalKeys(player.level());
        var withoutKeys = AccessActor.player(actor.playerId(), Set.of(), actor.mutualFriend(), actor.administrator());
        if (LockAccessPolicy.evaluate(record, withoutKeys, AccessOperation.OPEN, physical).allowed()) return null;

        Candidate chosen = select(player, record);
        if (chosen == null || !LockAccessPolicy.evaluate(record, actor, AccessOperation.OPEN, physical).allowed()) {
            player.closeContainer();
            return null;
        }
        var grant = chosen.grant();
        if (!grant.uses().limited()) return null;
        boolean last = grant.uses().remaining() == 1;
        var grants = new ArrayList<>(record.keys());
        int index = grants.indexOf(grant);
        if (last) grants.remove(index);
        else grants.set(index, grant.spendOne());
        if (!LocksmithSavedData.forServer(player.level().getServer()).replace(record, record.withKeys(grants))) {
            player.closeContainer();
            return null;
        }
        chosen.update(player, last ? null : grants.get(index));
        return last ? new LastUse(menu, container, record.id(), record.keyEpoch()) : null;
    }

    private static Candidate select(ServerPlayer player, LockRecord record) {
        Candidate best = null;
        for (var source : List.of(player.getMainHandItem(), player.getOffhandItem(), KeySlot.of(player).getItem())) {
            var keys = KeyRingItem.keys(source);
            for (int i = 0; i < keys.size(); i++) {
                var binding = keys.get(i).get(LocksmithDataComponents.KEY_BINDING);
                if (!binding.lockId().equals(record.id()) || binding.epoch() != record.keyEpoch()) continue;
                for (var grant : record.keys()) {
                    if (grant.epoch() != binding.epoch() || !grant.keyId().equals(binding.keyId())) continue;
                    if (best == null || grant.uses().limited() && (!best.grant.uses().limited()
                            || grant.uses().remaining() < best.grant.uses().remaining()))
                        best = new Candidate(source, keys, i, grant);
                }
            }
        }
        return best;
    }

    private record Candidate(ItemStack source, List<ItemStack> keys, int index, KeyGrant grant) {
        void update(ServerPlayer player, KeyGrant replacement) {
            boolean ring = source.is(LocksmithItems.KEY_RING);
            if (replacement != null) keys.get(index).set(LocksmithDataComponents.KEY_USES, replacement.uses());
            if (ring) {
                var contents = new ArrayList<>(keys);
                if (replacement == null) contents.remove(index);
                source.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
            }
            if (replacement != null) return;
            var blank = new ItemStack(LocksmithItems.blank(grant.material()));
            if (!ring && source == player.getMainHandItem()) player.setItemInHand(InteractionHand.MAIN_HAND, blank);
            else if (!ring && source == player.getOffhandItem()) player.setItemInHand(InteractionHand.OFF_HAND, blank);
            else {
                if (!ring) KeySlot.of(player).set(ItemStack.EMPTY);
                // Creative Inventory.add silently discards overflow.
                if (player.hasInfiniteMaterials() && player.getInventory().getFreeSlot() < 0
                        && player.getInventory().getSlotWithRemainingSpace(blank) < 0
                        || !player.getInventory().add(blank))
                    player.drop(blank, false, Prediction.SERVER_ONLY);
            }
        }
    }
}
