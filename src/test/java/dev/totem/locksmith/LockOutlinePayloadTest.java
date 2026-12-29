package dev.totem.locksmith;

import dev.totem.locksmith.domain.LockRecord;
import dev.totem.locksmith.network.LockOutlinePayload;
import dev.totem.locksmith.network.LockOutlinePayload.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LockOutlinePayloadTest {
    private static final Identifier WORLD = Identifier.parse("minecraft:overworld");

    @Test
    void cannotIncludeOtherBlocksInAConflictOrClear() {
        for (var kind : List.of(Kind.CLEAR, Kind.CONFLICT)) {
            assertThrows(IllegalArgumentException.class, () -> new LockOutlinePayload(
                    WORLD, BlockPos.ZERO, kind, List.of(BlockPos.ZERO, BlockPos.ZERO.above())));
        }
    }

    @Test
    void boundedAndAnchoredToTheSelectedPosition() {
        assertThrows(IllegalArgumentException.class, () -> new LockOutlinePayload(WORLD, BlockPos.ZERO,
                Kind.MANAGER, Collections.nCopies(LockRecord.MAX_NETWORK_POSITIONS + 1, BlockPos.ZERO)));
        assertThrows(IllegalArgumentException.class, () -> new LockOutlinePayload(WORLD, BlockPos.ZERO,
                Kind.OWNER, List.of(BlockPos.ZERO.above())));
        var mutable = new BlockPos.MutableBlockPos(0, 0, 0);
        var result = new LockOutlinePayload(WORLD, mutable, Kind.AVAILABLE, List.of(mutable));
        mutable.set(5, 8, 9);
        assertEquals(BlockPos.ZERO, result.target());
        assertEquals(List.of(BlockPos.ZERO), result.positions());
    }
}
