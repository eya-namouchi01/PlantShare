package com.example.plantshare.util;

import androidx.annotation.Nullable;

import java.text.Normalizer;
import java.util.Locale;

/** Makes free-text values comparable: "Bât. 5", "bat 5" and "BATIMENT 5" share a common form. */
public final class TextNormalizer {

    private TextNormalizer() {
    }

    /** Lower case, without accents, spaces or punctuation. */
    public static String normalize(@Nullable String text) {
        if (text == null) return "";
        String withoutAccents = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return withoutAccents.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
