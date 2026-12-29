package dev.totem.locksmith;

import com.mojang.serialization.JsonOps;
import dev.totem.locksmith.domain.ContainerKind;
import dev.totem.locksmith.domain.KeyGrant;
import dev.totem.locksmith.domain.KeyUses;
import dev.totem.locksmith.domain.KeyMaterial;
import dev.totem.locksmith.domain.LockLocation;
import dev.totem.locksmith.domain.LockRecord;
import dev.totem.locksmith.domain.LogicalContainerNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LockRecordCodecTest {
    @Test
    void v1RoundTripPreservesAuthorityAndDerivedPositionCount() {
        LockLocation first = new LockLocation("minecraft:overworld", 1, 64, 2);
        LockLocation second = new LockLocation("minecraft:overworld", 2, 64, 2);
        LockLocation hopper = new LockLocation("minecraft:overworld", 3, 64, 2);
        LockRecord original = LockRecord.create(UUID.randomUUID(), UUID.randomUUID(), "Owner",
                first, List.of(new LogicalContainerNode(ContainerKind.CHEST, List.of(second, first))),
                List.of(hopper));
        var encoded = LockRecord.CODEC.encodeStart(JsonOps.INSTANCE, original).getOrThrow();
        LockRecord decoded = LockRecord.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(original, decoded);
        assertEquals(3, decoded.positionCount());
        assertEquals(first, decoded.containers().getFirst().anchor());
    }

    @Test
    void materialRoundTripAndLegacyGrantsUseIron() {
        var id = UUID.randomUUID();
        for (var material : KeyMaterial.values()) {
            var grant = new KeyGrant(id, "Home", 3, material);
            var json = KeyGrant.CODEC.encodeStart(JsonOps.INSTANCE, grant).getOrThrow().getAsJsonObject();
            assertEquals(grant, KeyGrant.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
            json.remove("material");
            assertEquals(new KeyGrant(id, "Home", 3, KeyMaterial.IRON),
                    KeyGrant.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
        }
    }

    @Test
    void useBudgetSurvivesSaveAndLegacyKeysStayUnlimited() {
        var grant = new KeyGrant(UUID.randomUUID(), "Mine", 1, KeyMaterial.COPPER, new KeyUses(3, 16));
        var json = KeyGrant.CODEC.encodeStart(JsonOps.INSTANCE, grant.spendOne()).getOrThrow().getAsJsonObject();
        assertEquals(new KeyUses(2, 16), KeyGrant.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().uses());
        json.remove("uses");
        assertEquals(KeyUses.UNLIMITED, KeyGrant.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().uses());
        assertThrows(IllegalArgumentException.class, () -> new KeyUses(0, 16));
        assertThrows(IllegalArgumentException.class, () -> new KeyUses(2, 1));
        assertThrows(IllegalArgumentException.class, () -> new KeyUses(1, 1000));
        assertEquals(List.of(128, 16, 512, 0), java.util.Arrays.stream(KeyMaterial.values())
                .map(KeyMaterial::defaultUses).toList());
    }

    @Test
    void rejectsDuplicatePositionsAndInvalidRoot() {
        LockLocation first = new LockLocation("minecraft:overworld", 1, 64, 2);
        assertThrows(IllegalArgumentException.class, () -> LockRecord.create(
                UUID.randomUUID(), UUID.randomUUID(), "Owner", first,
                List.of(new LogicalContainerNode(ContainerKind.CHEST, List.of(first))), List.of(first)));
        assertThrows(IllegalArgumentException.class, () -> LockRecord.create(
                UUID.randomUUID(), UUID.randomUUID(), "Owner",
                new LockLocation("minecraft:overworld", 9, 64, 9),
                List.of(new LogicalContainerNode(ContainerKind.CHEST, List.of(first))), List.of()));
    }
}
