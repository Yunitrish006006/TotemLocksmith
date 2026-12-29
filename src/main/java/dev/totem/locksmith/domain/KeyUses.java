package dev.totem.locksmith.domain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** An exhausted grant is removed. Only 0/0 represents an unlimited or pre-counter grant. */
public record KeyUses(int remaining, int limit) {
    public static final int MAX = 999;
    public static final KeyUses UNLIMITED = new KeyUses(0, 0);
    public static final Codec<KeyUses> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(0, MAX).fieldOf("remaining").forGetter(KeyUses::remaining),
            Codec.intRange(0, MAX).fieldOf("limit").forGetter(KeyUses::limit)
    ).apply(instance, KeyUses::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, KeyUses> STREAM_CODEC = StreamCodec.of(
            (buffer, uses) -> {
                buffer.writeVarInt(uses.remaining());
                buffer.writeVarInt(uses.limit());
            }, buffer -> new KeyUses(buffer.readVarInt(), buffer.readVarInt()));

    public KeyUses {
        if (remaining < 0 || remaining > limit || limit > MAX || (remaining == 0 && limit != 0))
            throw new IllegalArgumentException("Invalid key use count");
    }

    public boolean limited() { return limit > 0; }

    public String display() { return limited() ? remaining + "/" + limit : "∞"; }
}
