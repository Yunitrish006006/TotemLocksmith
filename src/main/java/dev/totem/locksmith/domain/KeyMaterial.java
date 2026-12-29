package dev.totem.locksmith.domain;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** Material sets the default use limit at issuance. Authorization still depends on the grant. */
public enum KeyMaterial implements StringRepresentable {
    IRON(128), COPPER(16), GOLD(512), NETHERITE(0);

    private final int defaultUses;

    KeyMaterial(int defaultUses) { this.defaultUses = defaultUses; }

    public int defaultUses() { return defaultUses; }

    public int maxCustomUses() { return defaultUses == 0 ? KeyUses.MAX : defaultUses; }

    public static final Codec<KeyMaterial> CODEC = StringRepresentable.fromEnum(KeyMaterial::values);

    @Override public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The original undifferentiated keys retain their registry paths. */
    public String suffix() {
        return this == IRON ? "" : "_" + getSerializedName();
    }
}
