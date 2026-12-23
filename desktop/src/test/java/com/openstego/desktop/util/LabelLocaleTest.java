/*
 * Steganography utility to hide messages into cover files
 * Copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.openstego.desktop.OpenStego;
import com.openstego.desktop.plugin.dwtsvd.DWTSVDPlugin;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class LabelLocaleTest {

    private Locale savedLocale;

    @BeforeAll
    public static void setUp() {
        OpenStego.init();
    }

    @AfterEach
    public void restoreLocale() {
        Locale.setDefault(savedLocale);
    }

    @Test
    public void testLabelFollowsLocaleChangeWithoutRestart() {
        savedLocale = Locale.getDefault();
        DWTSVDPlugin plugin = new DWTSVDPlugin();

        Locale.setDefault(Locale.ENGLISH);
        assertEquals(
                "Robust blind digital watermarking using DWT-SVD with QIM and Reed-Solomon error correction",
                plugin.getDescription());

        Locale.setDefault(Locale.FRENCH);
        assertEquals(
                "Filigranage numérique robuste et aveugle par DWT-SVD, avec QIM et correction d’erreurs Reed-Solomon.",
                plugin.getDescription());
    }
}
