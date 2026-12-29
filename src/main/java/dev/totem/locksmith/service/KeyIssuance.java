package dev.totem.locksmith.service;

import dev.totem.locksmith.component.KeyBinding;
import dev.totem.locksmith.component.LocksmithDataComponents;
import dev.totem.locksmith.config.LocksmithConfig;
import dev.totem.locksmith.domain.KeyGrant;
import dev.totem.locksmith.domain.KeyUses;
import dev.totem.locksmith.domain.LockRecord;
import dev.totem.locksmith.domain.MemberRole;
import dev.totem.locksmith.persistence.LocksmithSavedData;
import dev.totem.locksmith.registry.LocksmithItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.UUID;

/** The management menu and admin command use the same server-side choice of blank and grant. */
public final class KeyIssuance {
    private KeyIssuance() {}

    public record Result(UUID keyId, String error) {}

    public static ItemStack heldBlank(Player player) {
        if (LocksmithItems.blankMaterial(player.getMainHandItem()) != null) return player.getMainHandItem();
        if (LocksmithItems.blankMaterial(player.getOffhandItem()) != null) return player.getOffhandItem();
        return ItemStack.EMPTY;
    }

    public static Result issue(ServerPlayer player, LockRecord record, String label, int requestedUses) {
        boolean manager = record.member(player.getUUID()).map(member -> member.role() == MemberRole.MANAGER).orElse(false);
        if (!record.ownerId().equals(player.getUUID()) && !manager)
            return new Result(null, "message.totem.locksmith.denied");

        var blank = heldBlank(player);
        var material = LocksmithItems.blankMaterial(blank);
        if (material == null) return new Result(null, "message.totem.locksmith.need_key_blank");

        if (requestedUses < 0 || requestedUses > material.maxCustomUses())
            return new Result(null, "message.totem.locksmith.invalid_uses");
        int limit = requestedUses == 0 ? material.defaultUses() : requestedUses;
        var uses = new KeyUses(limit, limit);

        if (record.keys().size() >= Math.min(LockRecord.MAX_KEYS, LocksmithConfig.active().maxKeysPerLock()))
            return new Result(null, "message.totem.locksmith.key_limit");
        // Creative Inventory.add discards overflow and still reports success. Never mint a phantom grant.
        if (player.hasInfiniteMaterials() && player.getInventory().getFreeSlot() < 0)
            return new Result(null, "message.totem.locksmith.key_inventory_full");

        UUID keyId = UUID.randomUUID();
        var grants = new ArrayList<>(record.keys());
        grants.add(new KeyGrant(keyId, label, record.keyEpoch(), material, uses));
        LockRecord replacement = record.withKeys(grants);
        if (!LocksmithSavedData.forServer(player.level().getServer()).replace(record, replacement))
            return new Result(null, "message.totem.locksmith.stale");

        if (!player.hasInfiniteMaterials()) blank.shrink(1);
        var key = new ItemStack(LocksmithItems.bound(material));
        key.set(LocksmithDataComponents.KEY_BINDING, new KeyBinding(record.id(), keyId, record.keyEpoch()));
        if (uses.limited()) key.set(LocksmithDataComponents.KEY_USES, uses);
        if (!player.getInventory().add(key)) player.drop(key, false, Prediction.SERVER_ONLY);
        return new Result(keyId, null);
    }
}
