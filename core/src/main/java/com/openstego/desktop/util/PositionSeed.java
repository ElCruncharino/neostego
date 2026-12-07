/*
 * Steganography utility to hide messages into cover files
 * Copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop.util;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Arrays;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

/**
 * Derives the key that decides where the embedded bits go (the "position seed") for password-protected
 * data hiding.
 * <p>
 * Two schemes exist. {@link Scheme#LEGACY_MD5} is the original: an unsalted MD5 of the password, and it
 * is still written for unencrypted output and read for old files. {@link Scheme#ARGON2ID} is used for
 * newly encrypted output: a memory-hard Argon2id derivation with a fixed application salt, so each guess
 * at a password costs real work. The salt is fixed on purpose: the reader has to recompute the same
 * seed from the password alone, before it has read anything from the image.
 * <p>
 * The seed is not the encryption key. Payload encryption keeps its own random-salted PBKDF2 key.
 */
public final class PositionSeed {

    /** Which derivation produced the position seed, and the header version byte that marks it. */
    public enum Scheme {
        /** Unsalted MD5 of the password. Header version 2. */
        LEGACY_MD5((byte) 2),
        /** Argon2id with a fixed application salt. Header version 3. */
        ARGON2ID((byte) 3);

        private final byte headerVersion;

        Scheme(byte headerVersion) {
            this.headerVersion = headerVersion;
        }

        /** The version byte written after the stamp in the stego header. */
        public byte headerVersion() {
            return this.headerVersion;
        }
    }

    /**
     * @param version Header version byte read from a stego header
     * @return true if it is a version this build can read (legacy or Argon2id)
     */
    public static boolean isKnownHeaderVersion(byte version) {
        for (Scheme scheme : Scheme.values()) {
            if (scheme.headerVersion() == version) {
                return true;
            }
        }
        return false;
    }

    /** OWASP minimum for Argon2id (about 19 MiB, 2 passes, 1 lane). Confirm on a phone before changing. */
    static final int ARGON2_MEMORY_KIB = 19 * 1024;

    static final int ARGON2_ITERATIONS = 2;
    static final int ARGON2_LANES = 1;
    static final int KEY_LENGTH = 32;

    private static final byte[] ARGON2_SALT = "NeoStego/v3/positions".getBytes(StandardCharsets.UTF_8);

    private PositionSeed() {}

    /**
     * Argon2id output for {@code password}, NFC-normalized and UTF-8 encoded first so the same password
     * typed on different keyboards gives the same key.
     *
     * @param password Password (not null, not empty)
     * @return 32 key bytes
     */
    public static byte[] argon2Key(char[] password) {
        String normalized = Normalizer.normalize(CharBuffer.wrap(password), Normalizer.Form.NFC);
        byte[] input = normalized.getBytes(StandardCharsets.UTF_8);
        try {
            Argon2Parameters params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                    .withSalt(ARGON2_SALT)
                    .withIterations(ARGON2_ITERATIONS)
                    .withMemoryAsKB(ARGON2_MEMORY_KIB)
                    .withParallelism(ARGON2_LANES)
                    .build();
            Argon2BytesGenerator generator = new Argon2BytesGenerator();
            generator.init(params);
            byte[] out = new byte[KEY_LENGTH];
            generator.generateBytes(input, out);
            return out;
        } finally {
            Arrays.fill(input, (byte) 0);
        }
    }

    /**
     * Reduces an Argon2id key to the 48-bit-plus seed that {@code java.util.Random} takes.
     *
     * @param key Output of {@link #argon2Key(char[])}
     * @return The first eight key bytes as a big-endian long
     */
    public static long seedOf(byte[] key) {
        return ByteBuffer.wrap(key, 0, Long.BYTES).getLong();
    }

    /**
     * A password's Argon2id key, computed on first use and shared by every plugin in one operation.
     * Several plugins can ask for it during one extraction, so the cost is paid once, not per plugin.
     */
    public static final class Shared {

        private char[] password;
        private byte[] key;

        /**
         * @param password Password; copied, so the caller can clear its own array
         */
        public Shared(char[] password) {
            this.password = password.clone();
        }

        /**
         * @return The Argon2id key, computed on the first call
         */
        public synchronized byte[] key() {
            if (this.password == null) {
                throw new IllegalStateException("PositionSeed.Shared has been cleared");
            }
            if (this.key == null) {
                this.key = argon2Key(this.password);
            }
            return this.key;
        }

        /** Wipes the password copy and the derived key. Safe to call more than once. */
        public synchronized void clear() {
            if (this.password != null) {
                Arrays.fill(this.password, '\0');
                this.password = null;
            }
            if (this.key != null) {
                Arrays.fill(this.key, (byte) 0);
                this.key = null;
            }
        }
    }
}
