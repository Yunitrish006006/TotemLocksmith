package dev.totem.locksmith.network;

import dev.totem.locksmith.component.LocksmithDataComponents;
import dev.totem.locksmith.domain.LockRecord;
import dev.totem.locksmith.registry.LocksmithItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/** A short-lived, viewer-specific selection. No lock, owner, contents or key data. */
public record LockOutlinePayload(Identifier dimension, BlockPos target, Kind kind, List<BlockPos> positions)
        implements CustomPacketPayload {
    public enum Kind { CLEAR, AVAILABLE, OWNER, MANAGER, CONFLICT }

    public static final Type<LockOutlinePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("totem", "locksmith_outline_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LockOutlinePayload> CODEC =
            CustomPacketPayload.codec(LockOutlinePayload::write, LockOutlinePayload::read);

    public LockOutlinePayload {
        target = target.immutable();
        if (positions.size() > LockRecord.MAX_NETWORK_POSITIONS
                || (kind == Kind.CLEAR) != positions.isEmpty()
                || (kind != Kind.CLEAR && !positions.contains(target))
                || (kind == Kind.CONFLICT && positions.size() != 1)) {
            throw new IllegalArgumentException("Invalid lock outline");
        }
        positions = positions.stream().map(BlockPos::immutable).toList();
    }

    public static boolean inspecting(Player player) {
        return player.isAlive() && !player.isSpectator() && player.containerMenu == player.inventoryMenu
                && (player.isShiftKeyDown() || player.isHolding(LocksmithItems.PADLOCK)
                || player.isHolding(stack -> stack.is(LocksmithItems.BOUND_KEY)
                        && stack.has(LocksmithDataComponents.KEY_BINDING)));
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeIdentifier(dimension);
        buf.writeBlockPos(target);
        buf.writeEnum(kind);
        buf.writeVarInt(positions.size());
        positions.forEach(buf::writeBlockPos);
    }

    private static LockOutlinePayload read(RegistryFriendlyByteBuf buf) {
        Identifier dimension = buf.readIdentifier();
        BlockPos target = buf.readBlockPos();
        Kind kind = buf.readEnum(Kind.class);
        int count = buf.readVarInt();
        if (count < 0 || count > LockRecord.MAX_NETWORK_POSITIONS) {
            throw new IllegalArgumentException("Invalid lock outline size");
        }
        List<BlockPos> positions = new java.util.ArrayList<>(count);
        for (int index = 0; index < count; index++) positions.add(buf.readBlockPos());
        return new LockOutlinePayload(dimension, target, kind, positions);
    }

    @Override
    public Type<LockOutlinePayload> type() {
        return TYPE;
    }
}
