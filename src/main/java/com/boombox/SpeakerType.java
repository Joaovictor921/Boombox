package com.boombox;

import java.util.Locale;

/**
 * Os modelos de caixa de som do mod. Todas tocam música do mesmo jeito; mudam o tamanho,
 * o visual e até onde o som chega.
 * Medidas em pixels (16 = 1 bloco): largura, profundidade e altura total (com alça).
 */
public enum SpeakerType {
    // alcance (blocos), volume (x boombox), largura, profundidade, altura
    BOOMBOX(48, 1.0f, 15, 7.5f, 13.5f),
    PARTY_SMALL(64, 1.4f, 9, 7, 13.5f),
    PARTY_MEDIUM(96, 1.9f, 12, 10, 21.5f),
    PARTY_LARGE(128, 2.5f, 15, 12, 24),
    // 4.0: TVs (tela com o vídeo do YouTube e o som); a largura é a da tela
    TV_SMALL(32, 0.8f, 24, 6, 16),
    TV_MEDIUM(48, 1.1f, 40, 6, 25),
    TV_LARGE(64, 1.4f, 56, 6, 34);

    /** Distância (blocos) até onde o som é ouvido: quanto maior a caixa, mais longe. */
    public final double hearDistance;
    /** Volume em relação à boombox: caixas maiores tocam mais alto. */
    public final float loudness;
    public final float width, depth, height;

    SpeakerType(double hearDistance, float loudness, float width, float depth, float height) {
        this.hearDistance = hearDistance;
        this.loudness = loudness;
        this.width = width;
        this.depth = depth;
        this.height = height;
    }

    /** Nome no registro (boombox, party_speaker_small, ...). */
    public String id() {
        return switch (this) {
            case BOOMBOX -> "boombox";
            case TV_SMALL -> "tv_pequena";
            case TV_MEDIUM -> "tv_media";
            case TV_LARGE -> "tv_grande";
            default -> "party_speaker_" + name().substring(6).toLowerCase(Locale.ROOT);
        };
    }

    public boolean isParty() {
        return this == PARTY_SMALL || this == PARTY_MEDIUM || this == PARTY_LARGE;
    }

    /** 4.0: TV (caixa com tela). */
    public boolean isTv() {
        return this == TV_SMALL || this == TV_MEDIUM || this == TV_LARGE;
    }

    /** Largura e altura da tela da TV (pixels; 16 = 1 bloco). */
    public float screenWidth() {
        return width - 2;
    }

    public float screenHeight() {
        return screenWidth() * 9f / 16f;
    }

    public static SpeakerType byOrdinal(int i) {
        SpeakerType[] v = values();
        return i >= 0 && i < v.length ? v[i] : BOOMBOX;
    }

    public static SpeakerType byId(String id) {
        for (SpeakerType t : values()) if (t.id().equals(id)) return t;
        return BOOMBOX;
    }
}
