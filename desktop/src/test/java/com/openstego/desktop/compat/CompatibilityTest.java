/*
 * Steganography utility to hide messages into cover files
 * Copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop.compat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.openstego.desktop.OpenStego;
import com.openstego.desktop.OpenStegoException;
import com.openstego.desktop.OpenStegoPlugin;
import com.openstego.desktop.util.CommonUtil;
import com.openstego.desktop.util.PluginManager;
import com.openstego.desktop.util.PositionSeed;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Backward-compatibility regression tests.
 * <p>
 * The fixtures under {@code src/test/resources/compat/} are genuine v2 stego images produced by the
 * original (upstream) OpenStego data-embedding logic. These tests extract them with the current code
 * and assert that the recovered file name and bytes are exactly correct, including the password
 * (AES128) path through {@link com.openstego.desktop.OpenStegoCrypto}.
 * <p>
 * If anyone changes the on-disk stego format ({@code LSBDataHeader}) or the crypto parameters
 * ({@code OpenStegoCrypto}), these tests will fail - which is the point: existing files created by
 * older versions must remain decodable.
 */
public class CompatibilityTest {

    private static final String DH_PLUGIN = "RandomLSB";
    private static final String EXPECTED_FILE_NAME = "secret.txt";
    private static final String PASSWORD = "correct horse battery staple";

    private static byte[] expectedSecret;

    @BeforeAll
    public static void setUp() throws Exception {
        PluginManager.loadPlugins();
        expectedSecret = readResource("/compat/expected_secret.txt");
    }

    @Test
    public void testExtract_v2_plain() throws Exception {
        List<?> output = extract("/compat/randlsb_plain.png", "randlsb_plain.png", null);

        assertEquals(EXPECTED_FILE_NAME, output.get(0), "Embedded file name should be recovered");
        assertArrayEquals(expectedSecret, (byte[]) output.get(1), "Extracted bytes must match original payload");
    }

    @Test
    public void testExtract_v2_aes128() throws Exception {
        List<?> output = extract("/compat/randlsb_aes128.png", "randlsb_aes128.png", PASSWORD);

        assertEquals(EXPECTED_FILE_NAME, output.get(0), "Embedded file name should be recovered");
        assertArrayEquals(expectedSecret, (byte[]) output.get(1), "AES128-decrypted bytes must match original payload");
    }

    /**
     * Current-format fixtures: produced by this codebase (before the v3 seed change) with the default
     * AES256 encryption, one per plugin. Generated with the CLI: {@code embed -a <plugin> -e -p <password>}
     * on {@code cover.png} (or a JPEG made from it for F5) embedding {@code expected_secret.txt}.
     */
    @Test
    public void testExtract_current_randlsb_aes256() throws Exception {
        assertCurrentFixture("RandomLSB", "/compat/v3_randlsb_aes256.png", "v3_randlsb_aes256.png");
    }

    @Test
    public void testExtract_current_randlsbmatch_aes256() throws Exception {
        assertCurrentFixture("RandomLSBMatch", "/compat/v3_randlsbmatch_aes256.png", "v3_randlsbmatch_aes256.png");
    }

    @Test
    public void testExtract_current_adaptive_aes256() throws Exception {
        assertCurrentFixture("Adaptive", "/compat/v3_adaptive_aes256.png", "v3_adaptive_aes256.png");
    }

    @Test
    public void testExtract_current_f5_aes256() throws Exception {
        assertCurrentFixture("F5", "/compat/v3_f5_aes256.jpg", "v3_f5_aes256.jpg");
    }

    /**
     * Argon2id-seeded fixtures (header version 3): the position seed is Argon2id, not the MD5 one. Read with
     * the normal extraction path, which tries the legacy seed and then retries with Argon2id.
     */
    @Test
    public void testExtract_argon2_randlsb_aes256() throws Exception {
        assertCurrentFixture("RandomLSB", "/compat/argon2_randlsb_aes256.png", "argon2_randlsb_aes256.png");
    }

    @Test
    public void testExtract_argon2_randlsbmatch_aes256() throws Exception {
        assertCurrentFixture(
                "RandomLSBMatch", "/compat/argon2_randlsbmatch_aes256.png", "argon2_randlsbmatch_aes256.png");
    }

    @Test
    public void testExtract_argon2_adaptive_aes256() throws Exception {
        assertCurrentFixture("Adaptive", "/compat/argon2_adaptive_aes256.png", "argon2_adaptive_aes256.png");
    }

    @Test
    public void testExtract_argon2_f5_aes256() throws Exception {
        assertCurrentFixture("F5", "/compat/argon2_f5_aes256.jpg", "argon2_f5_aes256.jpg");
    }

    /**
     * Proves the new seed is really different: an Argon2id fixture must not read under the legacy MD5 seed.
     * Without this, the retry path could pass even if both schemes produced the same positions.
     */
    @Test
    public void testArgon2Fixture_notReadableUnderLegacySeed() throws Exception {
        OpenStegoPlugin<?> plugin = PluginManager.getPluginByName("RandomLSB");
        assertNotNull(plugin, "Plugin 'RandomLSB' must be available");
        plugin.resetConfig();
        plugin.getConfig().setPassword(PASSWORD);
        plugin.getConfig().setPositionScheme(PositionSeed.Scheme.LEGACY_MD5);

        byte[] stegoData = readResource("/compat/argon2_randlsb_aes256.png");
        assertThrows(
                OpenStegoException.class,
                () -> plugin.extractData(stegoData, "argon2_randlsb_aes256.png", null),
                "Argon2id output must not decode under the legacy seed");
    }

    /**
     * Unencrypted output must keep the legacy seed, so stock OpenStego and older NeoStego can read it. This reads
     * it with only the legacy seed allowed (no retry). If the writer ever switched schemes for unencrypted data,
     * the positions would differ and this would fail.
     */
    @Test
    public void testUnencrypted_readsWithLegacySeedOnly() throws Exception {
        byte[] msg = "plain payload".getBytes(StandardCharsets.UTF_8);
        byte[] cover = readResource("/compat/cover.png");

        OpenStegoPlugin<?> writer = PluginManager.getPluginByName(DH_PLUGIN);
        writer.resetConfig();
        writer.getConfig().setUseCompression(false);
        byte[] stego =
                new OpenStego(writer, writer.getConfig()).embedData(msg, "plain.txt", cover, "cover.png", "s.png");

        OpenStegoPlugin<?> reader = PluginManager.getPluginByName(DH_PLUGIN);
        reader.resetConfig();
        reader.getConfig().setPositionScheme(PositionSeed.Scheme.LEGACY_MD5);
        assertArrayEquals(msg, (byte[]) reader.extractData(stego, "s.png", null));
    }

    private void assertCurrentFixture(String plugin, String resource, String stegoFileName) throws Exception {
        List<?> output = extract(plugin, resource, stegoFileName, PASSWORD);

        // These fixtures were embedded from expected_secret.txt, so that is the name recovered.
        assertEquals("expected_secret.txt", output.get(0), "Embedded file name should be recovered");
        assertArrayEquals(expectedSecret, (byte[]) output.get(1), "Current-format payload must match original");
    }

    /**
     * Extracts the embedded data from a stego image bundled as a test resource, mirroring the
     * command-line extraction flow.
     */
    private List<?> extract(String resource, String stegoFileName, String password) throws Exception {
        return extract(DH_PLUGIN, resource, stegoFileName, password);
    }

    private List<?> extract(String pluginName, String resource, String stegoFileName, String password)
            throws Exception {
        OpenStegoPlugin<?> plugin = PluginManager.getPluginByName(pluginName);
        assertNotNull(plugin, "Plugin '" + pluginName + "' must be available");
        plugin.resetConfig();

        OpenStego stego = new OpenStego(plugin, plugin.getConfig());
        if (password != null) {
            stego.getConfig().setPassword(password);
        }

        byte[] stegoData = readResource(resource);
        return stego.extractData(stegoData, stegoFileName);
    }

    private static byte[] readResource(String path) throws Exception {
        try (InputStream is = CompatibilityTest.class.getResourceAsStream(path)) {
            assertNotNull(is, "Test resource not found on classpath: " + path);
            return CommonUtil.streamToBytes(is);
        }
    }
}
