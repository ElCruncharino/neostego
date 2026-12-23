/*
 * Steganography utility to hide messages into cover files
 * Author: Samir Vaidya (mailto:syvaidya@gmail.com)
 * Copyright (c) Samir Vaidya
 */

package com.openstego.desktop.util;

import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

/**
 * Localized label handler for OpenStego
 */
public class LabelUtil {
    /**
     * Bundle base names per namespace; each lookup resolves the bundle for the current locale
     */
    private static final Map<String, String> bundleNames = new HashMap<>();

    /**
     * Static variable to store the namespace map
     */
    private static final Map<String, LabelUtil> namespaceMap = new HashMap<>();

    /**
     * Method to add new namespace using resource bundle
     *
     * @param namespace Namespace for the labels
     * @param bundle    Resource bundle name
     */
    public static void addNamespace(String namespace, String bundle) {
        // Fail early on a missing bundle, as before; the bundle itself is resolved on each lookup
        ResourceBundle.getBundle(bundle, Locale.getDefault());
        bundleNames.put(namespace, bundle);
    }

    /**
     * Method to get instance of LabelUtil based on the namespace
     *
     * @param namespace Namespace for the labels
     * @return Instance of LabelUtil
     */
    public static LabelUtil getInstance(String namespace) {
        return namespaceMap.computeIfAbsent(namespace, LabelUtil::new);
    }

    /**
     * Variable to store the current namespace
     */
    private final String namespace;

    /**
     * Constructor is protected
     *
     * @param namespace Namespace for the label
     */
    protected LabelUtil(String namespace) {
        this.namespace = namespace;
    }

    /**
     * Method to get label value for the given label key
     *
     * @param key Key for the label
     * @return Display value for the label
     */
    public String getString(String key) {
        // A null key means the caller (typically OpenStegoException, looking up an error code that
        // was never registered for this namespace) had nothing to ask for; a null/missing bundle means
        // this namespace's labels were never registered (e.g. a caller error-path that never triggered
        // its owning class's init). Either way, fall back to a printable placeholder instead of
        // crashing - MessageFormat.format would NPE on a null pattern, and bundle.getString(null)
        // would NPE on a null key.
        if (key == null) {
            return "?" + this.namespace + "?";
        }
        // Resolved with the current default locale on every lookup, so labels follow a language
        // change made after startup. ResourceBundle caches the loaded bundles itself.
        String bundleName = bundleNames.get(this.namespace);
        return bundleName == null
                ? key
                : ResourceBundle.getBundle(bundleName, Locale.getDefault()).getString(key);
    }

    /**
     * Method to get label value for the given label key (using optional parameters)
     *
     * @param key        Key for the label
     * @param parameters Parameters to pass for a parameterized label
     * @return Display value for the label
     */
    public String getString(String key, Object... parameters) {
        return MessageFormat.format(getString(key), parameters);
    }
}
