/*
 * Steganography utility to hide messages into cover files
 * Author: Samir Vaidya (mailto:syvaidya@gmail.com)
 * Copyright (c) Samir Vaidya
 * Modifications copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop;

import com.openstego.desktop.util.CompressionCodec;
import com.openstego.desktop.util.PositionSeed;
import com.openstego.desktop.util.StringUtil;
import java.util.Map;

/**
 * Class to store configuration data for OpenStego
 */
public class OpenStegoConfig {
    /**
     * Key string for configuration item - useCompression
     * <p>
     * Flag to indicate whether compression should be used or not
     */
    public static final String USE_COMPRESSION = "useCompression";

    /**
     * Key string for configuration item - useEncryption
     * <p>
     * Flag to indicate whether encryption should be used or not
     */
    public static final String USE_ENCRYPTION = "useEncryption";

    /**
     * Key string for configuration item - password
     * <p>
     * Password for encryption in case "useEncryption" is set to true
     */
    public static final String PASSWORD = "password";

    /**
     * Key string for configuration item - encryptionAlgorithm
     * <p>
     * Algorithm to be used for encryption
     */
    public static final String ENCRYPTION_ALGORITHM = "encryptionAlgorithm";

    /**
     * Key string for configuration item - useStrongEncryption
     * <p>
     * Flag to indicate whether the modern (v3) key-derivation should be used for new encrypted data.
     * Reading older data is unaffected; this only controls how new data is written.
     */
    public static final String USE_STRONG_ENCRYPTION = "useStrongEncryption";

    /**
     * Key string for configuration item - embedFileName
     * <p>
     * Flag to indicate whether the original file name should be embedded. The name is stored
     * unencrypted, so omitting it avoids leaking it to anyone who extracts the file.
     */
    public static final String EMBED_FILE_NAME = "embedFileName";

    /**
     * Flag to indicate whether compression should be used or not
     */
    private boolean useCompression = true;

    /** Which {@link CompressionCodec} method to write with, or was read from a stego header. */
    private int compressionMethod = CompressionCodec.METHOD_DEFLATE_DICT;

    /**
     * Flag to indicate whether encryption should be used or not
     */
    private boolean useEncryption = false;

    /**
     * Password for encryption in case "useEncryption" is set to true. Held as a char[] (rather than a
     * String) so it can be wiped from memory after use.
     */
    private char[] password = null;

    /**
     * How the position seed is derived from the password. Set by the writer from whether the output is
     * encrypted, and by the reader when a legacy read misses.
     */
    private PositionSeed.Scheme positionScheme = PositionSeed.Scheme.LEGACY_MD5;

    /**
     * Argon2id key for the password, shared across plugins in one operation when set by the caller.
     * When null, {@link #positionKey()} creates one that this config owns and wipes in clearPassword().
     */
    private PositionSeed.Shared argon2Shared = null;

    private boolean argon2Owned = false;

    /**
     * Algorithm to be used for encryption in case "useEncryption" is set to true
     */
    private String encryptionAlgorithm = OpenStegoCrypto.ALGO_AES256;

    /**
     * Flag to indicate whether the modern (v3) key-derivation should be used for new encrypted data
     */
    private boolean useStrongEncryption = true;

    /**
     * Flag to indicate whether the original file name should be embedded in the stego data
     */
    private boolean embedFileName = true;

    /**
     * Initialize the configuration with map data. Please make sure that only valid keys for configuration items are
     * provided, and the values for those items are also valid.
     *
     * @param propMap Map containing the configuration data
     * @throws OpenStegoException Processing issues
     */
    public final void initialize(Map<String, Object> propMap) throws OpenStegoException {
        addProperties(propMap);
    }

    /**
     * Processes a configuration item.
     *
     * @param key   Configuration item key
     * @param value Configuration item value
     * @throws OpenStegoException Processing issues
     */
    protected void processConfigItem(String key, Object value) throws OpenStegoException {
        switch (key) {
            case USE_COMPRESSION:
                if (value != null) {
                    assert value instanceof Boolean;
                    this.useCompression = (boolean) value;
                }
                break;
            case USE_ENCRYPTION:
                if (value != null) {
                    assert value instanceof Boolean;
                    this.useEncryption = (boolean) value;
                }
                break;
            case PASSWORD:
                if (value instanceof char[]) {
                    this.password = (char[]) value;
                } else {
                    this.password = (value == null) ? null : ((String) value).toCharArray();
                }
                break;
            case ENCRYPTION_ALGORITHM:
                // Only known algorithm names may be stored: the name is written into a fixed-size
                // field of the stego header, and an unknown one would fail late (or overflow it)
                String algo = (value == null) ? null : ((String) value).trim().toUpperCase();
                if (algo != null
                        && !algo.isEmpty()
                        && !OpenStegoCrypto.ALGO_AES128.equals(algo)
                        && !OpenStegoCrypto.ALGO_AES256.equals(algo)
                        && !OpenStegoCrypto.ALGO_DES.equals(algo)) {
                    throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.INVALID_CRYPT_ALGO, value);
                }
                this.encryptionAlgorithm = algo;
                break;
            case USE_STRONG_ENCRYPTION:
                if (value != null) {
                    assert value instanceof Boolean;
                    this.useStrongEncryption = (boolean) value;
                }
                break;
            case EMBED_FILE_NAME:
                if (value != null) {
                    assert value instanceof Boolean;
                    this.embedFileName = (boolean) value;
                }
                break;
        }
    }

    /**
     * Method to add properties from the map to this configuration data
     *
     * @param propMap Map containing the configuration data
     * @throws OpenStegoException Processing issues
     */
    private void addProperties(Map<String, Object> propMap) throws OpenStegoException {
        for (Map.Entry<String, Object> entry : propMap.entrySet()) {
            processConfigItem(entry.getKey(), entry.getValue());
        }
    }

    /**
     * Get method for configuration item - useCompression
     *
     * @return useCompression
     */
    public boolean isUseCompression() {
        return this.useCompression;
    }

    /**
     * Set method for configuration item - useCompression
     *
     * @param useCompression Value to be set
     */
    public void setUseCompression(boolean useCompression) {
        this.useCompression = useCompression;
    }

    /**
     * Get Method for useEncryption
     *
     * @return useEncryption
     */
    public boolean isUseEncryption() {
        return this.useEncryption;
    }

    /**
     * Set Method for useEncryption
     *
     * @param useEncryption Value to be set
     */
    public void setUseEncryption(boolean useEncryption) {
        this.useEncryption = useEncryption;
    }

    public int getCompressionMethod() {
        return this.compressionMethod;
    }

    public void setCompressionMethod(int compressionMethod) {
        this.compressionMethod = compressionMethod;
    }

    /**
     * Get Method for password
     *
     * @return password (the live char[]; do not mutate)
     */
    public char[] getPassword() {
        return this.password;
    }

    /**
     * Set Method for password
     *
     * @param password Value to be set
     */
    public void setPassword(char[] password) {
        this.password = password;
        resetArgon2();
    }

    /**
     * Convenience setter that accepts a String. Note that the String itself cannot be wiped; prefer
     * {@link #setPassword(char[])} for sensitive input.
     *
     * @param password Value to be set
     */
    public void setPassword(String password) {
        this.password = (password == null) ? null : password.toCharArray();
        resetArgon2();
    }

    private void resetArgon2() {
        if (this.argon2Owned && this.argon2Shared != null) {
            this.argon2Shared.clear();
        }
        this.argon2Shared = null;
        this.argon2Owned = false;
    }

    /**
     * @return true if a non-blank password has been set
     */
    public boolean isPasswordSet() {
        if (this.password == null) {
            return false;
        }
        for (char c : this.password) {
            if (!Character.isWhitespace(c)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Wipes the password from memory.
     */
    public void clearPassword() {
        if (this.password != null) {
            java.util.Arrays.fill(this.password, '\0');
            this.password = null;
        }
        resetArgon2();
    }

    /**
     * @return How the position seed is derived
     */
    public PositionSeed.Scheme getPositionScheme() {
        return this.positionScheme;
    }

    /**
     * @param positionScheme Position seed scheme to use for the next embed or extract
     */
    public void setPositionScheme(PositionSeed.Scheme positionScheme) {
        this.positionScheme = positionScheme;
    }

    /**
     * Supplies an Argon2id key that other plugins in the same operation already computed. The caller
     * keeps ownership and clears it. Without this, the config computes its own on first use.
     *
     * @param shared Shared derivation, or null to fall back to a config-owned one
     */
    public void setArgon2Shared(PositionSeed.Shared shared) {
        this.argon2Shared = shared;
        this.argon2Owned = false;
    }

    /**
     * The seed for {@code java.util.Random} that decides the bit positions. With {@link
     * PositionSeed.Scheme#LEGACY_MD5} this is the original MD5 seed, unchanged. With {@link
     * PositionSeed.Scheme#ARGON2ID} it comes from the Argon2id key. With no password it falls back to the
     * constant legacy seed, which is what unencrypted output uses.
     *
     * @return The position seed
     * @throws OpenStegoException If the legacy hash cannot be computed
     */
    public long positionSeed() throws OpenStegoException {
        if (this.positionScheme == PositionSeed.Scheme.LEGACY_MD5) {
            return StringUtil.passwordHash(this.password);
        }
        return PositionSeed.seedOf(positionKey());
    }

    /**
     * The Argon2id key for the password, computed at most once per operation. Only meaningful with
     * {@link PositionSeed.Scheme#ARGON2ID}; used for the position seed and by F5's key.
     *
     * @return 32 key bytes
     */
    public byte[] positionKey() {
        if (!hasPassword()) {
            // Never fall back to a constant seed: that would write data anyone can read, under the new version byte.
            throw new IllegalStateException("The Argon2id position seed needs a password");
        }
        if (this.argon2Shared == null) {
            this.argon2Shared = new PositionSeed.Shared(this.password);
            this.argon2Owned = true;
        }
        return this.argon2Shared.key();
    }

    /**
     * @return true if any password characters are set (unlike {@link #isPasswordSet()}, whitespace counts)
     */
    public boolean hasPassword() {
        return this.password != null && this.password.length > 0;
    }

    /**
     * Get Method for encryptionAlgorithm
     *
     * @return encryptionAlgorithm
     */
    public String getEncryptionAlgorithm() {
        return this.encryptionAlgorithm;
    }

    /**
     * Set Method for encryptionAlgorithm
     *
     * @param encryptionAlgorithm Value to be set
     */
    public void setEncryptionAlgorithm(String encryptionAlgorithm) {
        this.encryptionAlgorithm = encryptionAlgorithm;
    }

    /**
     * Get Method for useStrongEncryption
     *
     * @return useStrongEncryption
     */
    public boolean isUseStrongEncryption() {
        return this.useStrongEncryption;
    }

    /**
     * Set Method for useStrongEncryption
     *
     * @param useStrongEncryption Value to be set
     */
    public void setUseStrongEncryption(boolean useStrongEncryption) {
        this.useStrongEncryption = useStrongEncryption;
    }

    /**
     * Get Method for embedFileName
     *
     * @return embedFileName
     */
    public boolean isEmbedFileName() {
        return this.embedFileName;
    }

    /**
     * Set Method for embedFileName
     *
     * @param embedFileName Value to be set
     */
    public void setEmbedFileName(boolean embedFileName) {
        this.embedFileName = embedFileName;
    }
}
