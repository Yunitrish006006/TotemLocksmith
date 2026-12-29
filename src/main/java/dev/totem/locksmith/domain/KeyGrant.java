package dev.totem.locksmith.domain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.Objects;
import java.util.UUID;

public record KeyGrant(UUID keyId, String label, int epoch, KeyMaterial material, KeyUses uses) {
    public static final Codec<KeyGrant> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.fieldOf("key_id").forGetter(KeyGrant::keyId),
            Codec.STRING.optionalFieldOf("label", "Key").forGetter(KeyGrant::label),
            Codec.INT.fieldOf("epoch").forGetter(KeyGrant::epoch),
            KeyMaterial.CODEC.optionalFieldOf("material", KeyMaterial.IRON).forGetter(KeyGrant::material),
            KeyUses.CODEC.optionalFieldOf("uses", KeyUses.UNLIMITED).forGetter(KeyGrant::uses)
    ).apply(instance, KeyGrant::new));

    public KeyGrant(UUID keyId, String label, int epoch) {
        this(keyId, label, epoch, KeyMaterial.IRON);
    }

    public KeyGrant(UUID keyId, String label, int epoch, KeyMaterial material) {
        this(keyId, label, epoch, material, KeyUses.UNLIMITED);
    }

    public KeyGrant spendOne() {
        if (!uses.limited()) return this;
        return new KeyGrant(keyId, label, epoch, material, new KeyUses(uses.remaining() - 1, uses.limit()));
    }

    public KeyGrant {
        Objects.requireNonNull(uses, "uses");
        Objects.requireNonNull(material, "material");
        keyId = Objects.requireNonNull(keyId, "keyId");
        label = SanitizedText.label(label);
        if (epoch < 0) throw new IllegalArgumentException("epoch must be non-negative");
    }
}
