package com.boombox.compat;

import com.mojang.datafixers.util.Function9;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionHand;

import java.util.function.Function;

public final class Codecs {
    private Codecs() {}

    public static final StreamCodec<ByteBuf, InteractionHand> HAND =
            ByteBufCodecs.VAR_INT.map(i -> InteractionHand.values()[i], InteractionHand::ordinal);

    /** StreamCodec.composite com 9 campos (o 1.21.1 só vai até 6). */
    public static <B, C, T1, T2, T3, T4, T5, T6, T7, T8, T9> StreamCodec<B, C> composite(
            StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2,
            StreamCodec<? super B, T3> c3, Function<C, T3> g3, StreamCodec<? super B, T4> c4, Function<C, T4> g4,
            StreamCodec<? super B, T5> c5, Function<C, T5> g5, StreamCodec<? super B, T6> c6, Function<C, T6> g6,
            StreamCodec<? super B, T7> c7, Function<C, T7> g7, StreamCodec<? super B, T8> c8, Function<C, T8> g8,
            StreamCodec<? super B, T9> c9, Function<C, T9> g9,
            Function9<T1, T2, T3, T4, T5, T6, T7, T8, T9, C> make) {
        return new StreamCodec<>() {
            @Override
            public C decode(B b) {
                return make.apply(c1.decode(b), c2.decode(b), c3.decode(b), c4.decode(b), c5.decode(b), c6.decode(b),
                        c7.decode(b), c8.decode(b), c9.decode(b));
            }

            @Override
            public void encode(B b, C v) {
                c1.encode(b, g1.apply(v));
                c2.encode(b, g2.apply(v));
                c3.encode(b, g3.apply(v));
                c4.encode(b, g4.apply(v));
                c5.encode(b, g5.apply(v));
                c6.encode(b, g6.apply(v));
                c7.encode(b, g7.apply(v));
                c8.encode(b, g8.apply(v));
                c9.encode(b, g9.apply(v));
            }
        };
    }
}
