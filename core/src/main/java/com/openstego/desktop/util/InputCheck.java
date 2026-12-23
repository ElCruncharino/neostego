/*
 * Steganography utility to hide messages into cover files
 * Copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop.util;

import com.openstego.desktop.OpenStego;
import com.openstego.desktop.OpenStegoException;

/**
 * Checks on user input that every UI shares. A failed check throws an {@link OpenStegoException} whose message is
 * translated through the core bundles, so the desktop and Android apps show the same text in the same language.
 */
public final class InputCheck {

    private InputCheck() {}

    /**
     * Throws if {@code ok} is false.
     *
     * @param ok        Result of the check
     * @param errorCode One of the {@code INPUT_*} codes in {@link com.openstego.desktop.OpenStegoErrors}
     * @param params    Values for the message, such as the algorithm name
     * @throws OpenStegoException If {@code ok} is false
     */
    public static void require(boolean ok, int errorCode, Object... params) throws OpenStegoException {
        if (!ok) {
            throw new OpenStegoException(null, OpenStego.NAMESPACE, errorCode, params);
        }
    }
}
