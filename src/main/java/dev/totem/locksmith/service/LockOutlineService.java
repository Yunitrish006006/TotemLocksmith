package dev.totem.locksmith.service;

import dev.totem.locksmith.domain.LockLocation;
import dev.totem.locksmith.domain.MemberRole;
import dev.totem.locksmith.network.LockOutlinePayload;
import dev.totem.locksmith.network.LockOutlinePayload.Kind;
import dev.totem.locksmith.registry.LocksmithItems;
import dev.totem.locksmith.topology.FixedContainerTopologyResolver;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/** Only the server chooses a target. Never accept coordinates or a lock identifier from a client. */
public final class LockOutlineService {
    private static final int INTERVAL = 5;
    private static final Set<ServerPlayer> displaying = Collections.newSetFromMap(new WeakHashMap<>());

    private LockOutlineService() {}

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(LockOutlinePayload.TYPE, LockOutlinePayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if ((server.getTickCount() + player.getId()) % INTERVAL != 0) continue;
                if (!ServerPlayNetworking.canSend(player, LockOutlinePayload.TYPE)) continue;
                LockOutlinePayload selection = selection(player);
                if (selection != null) {
                    ServerPlayNetworking.send(player, selection);
                    displaying.add(player);
                } else if (displaying.remove(player)) {
                    ServerPlayNetworking.send(player, new LockOutlinePayload(player.level().dimension().identifier(),
                            BlockPos.ZERO, Kind.CLEAR, List.of()));
                }
            }
        });
    }

    static LockOutlinePayload selection(ServerPlayer player) {
        if (!LockOutlinePayload.inspecting(player) || player.getCamera() != player) return null;
        ServerLevel level = player.level();
        BlockPos eye = BlockPos.containing(player.getEyePosition());
        if (!level.hasChunksAt(eye.offset(-7, 0, -7), eye.offset(7, 0, 7))) return null;
        var hit = player.pick(Math.min(6.0, player.blockInteractionRange()), 1.0F, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return null;
        return inspect(player, block.getBlockPos());
    }

    static LockOutlinePayload inspect(ServerPlayer player, BlockPos target) {
        ServerLevel level = player.level();
        if (!level.hasChunkAt(target) || !level.getWorldBorder().isWithinBounds(target)) return null;
        var state = level.getBlockState(target);
        boolean container = FixedContainerTopologyResolver.isSupportedContainerState(state);
        if (!container && !state.is(Blocks.HOPPER)) return null;
        var dimension = level.dimension().identifier();
        ResolvedLock resolved = LocksmithAccessService.resolve(level, target);
        if (resolved.status() == ResolvedLock.Status.UNLOCKED) {
            if (!player.isHolding(LocksmithItems.PADLOCK)) return null;
            if (!container) return conflict(level, target);
            var scan = LocksmithAuthority.checkPadlock(player, level, target);
            if (!scan.successful()) return conflict(level, target);
            return new LockOutlinePayload(dimension, target, Kind.AVAILABLE,
                    scan.topology().orElseThrow().allPositions().stream().map(LockLocation::blockPos).toList());
        }
        if (resolved.status() != ResolvedLock.Status.ACTIVE) return conflict(level, target);
        var record = resolved.record().orElseThrow();
        Kind kind;
        if (record.ownerId().equals(player.getUUID())) {
            kind = Kind.OWNER;
        } else if (record.member(player.getUUID()).filter(m -> m.role() == MemberRole.MANAGER).isPresent()) {
            kind = Kind.MANAGER;
        } else {
            return conflict(level, target);
        }
        var positions = record.allPositions();
        for (LockLocation location : positions) {
            if (!location.dimension().equals(dimension.toString()) || !level.hasChunkAt(location.blockPos())) {
                return conflict(level, target);
            }
            var member = LocksmithAccessService.resolve(level, location.blockPos());
            if (member.status() != ResolvedLock.Status.ACTIVE || !member.record().orElseThrow().id().equals(record.id())) {
                return conflict(level, target);
            }
        }
        return new LockOutlinePayload(dimension, target, kind, positions.stream().map(LockLocation::blockPos).toList());
    }

    private static LockOutlinePayload conflict(ServerLevel level, BlockPos target) {
        return new LockOutlinePayload(level.dimension().identifier(), target, Kind.CONFLICT, List.of(target));
    }
}
