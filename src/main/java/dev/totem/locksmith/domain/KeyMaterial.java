package dev.totem.locksmith.domain;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** Appearance and crafting only. Material never confers lock privileges. */
public enum KeyMaterial implements StringRepresentable {
    IRON, COPPER, GOLD, NETHERITE;

    public static final Codec<KeyMaterial> CODEC = StringRepresentable.fromEnum(KeyMaterial::values);

    @Override public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The original undifferentiated keys retain their registry paths. */
    public String suffix() {
        return this == IRON ? "" : "_" + getSerializedName();
    }
}
