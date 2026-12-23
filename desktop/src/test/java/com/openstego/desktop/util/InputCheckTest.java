/*
 * Steganography utility to hide messages into cover files
 * Copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.openstego.desktop.OpenStego;
import com.openstego.desktop.OpenStegoErrors;
import com.openstego.desktop.OpenStegoException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class InputCheckTest {

    @BeforeAll
    public static void setUp() {
        OpenStego.init();
    }

    @Test
    public void testPassingCheckDoesNotThrow() throws Exception {
        InputCheck.require(true, OpenStegoErrors.INPUT_CHOOSE_COVER_FILE);
    }

    @Test
    public void testFailingCheckUsesTranslatableMessage() {
        OpenStegoException ex = assertThrows(
                OpenStegoException.class, () -> InputCheck.require(false, OpenStegoErrors.INPUT_CHOOSE_COVER_FILE));
        assertEquals(OpenStegoErrors.INPUT_CHOOSE_COVER_FILE, ex.getErrorCode());
        assertEquals("Choose a cover file.", ex.getMessage());
    }

    @Test
    public void testParameterisedMessageKeepsQuotedApostrophe() {
        OpenStegoException ex = assertThrows(
                OpenStegoException.class,
                () -> InputCheck.require(false, OpenStegoErrors.INPUT_RANDOM_COVER_UNSUPPORTED, "Adaptive"));
        assertEquals("Adaptive can't generate a random cover; pick a cover file.", ex.getMessage());
    }
}
