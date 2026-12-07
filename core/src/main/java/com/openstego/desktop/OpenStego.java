/*
 * Steganography utility to hide messages into cover files
 * Author: Samir Vaidya (mailto:syvaidya@gmail.com)
 * Copyright (c) Samir Vaidya
 * Modifications copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop;

import com.openstego.desktop.plugin.lsb.MultiPartSplitManifest;
import com.openstego.desktop.util.CommonUtil;
import com.openstego.desktop.util.CompressionCodec;
import com.openstego.desktop.util.LabelUtil;
import com.openstego.desktop.util.PositionSeed;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * This is the main API class for OpenStego. It exposes the data-hiding and watermarking operations
 * that can be used by external programs when using OpenStego as a library. The desktop/CLI entry
 * point lives in {@link OpenStegoLauncher}.
 */
public class OpenStego {

    /**
     * Constant for the namespace for labels
     */
    public static final String NAMESPACE = "OpenStego";

    /**
     * Configuration data
     */
    private final OpenStegoConfig config;

    /**
     * Stego plugin to use for embedding / extracting data
     */
    private final OpenStegoPlugin<?> plugin;

    private static volatile boolean initialized = false;

    static {
        init();
    }

    /**
     * Ensures the core label namespace and error codes are registered. Some callers (e.g.
     * {@link com.openstego.desktop.plugin.lsb.MultiCoverPayloadSplitter}) invoke this instead of
     * instantiating {@link OpenStego} to guarantee the "OpenStego" labels are available even on a code
     * path that never otherwise references this class. That guarantee must not depend on JVM class-init
     * being an observable side effect of the call: a release build's optimizer (R8) is free to treat a
     * call to a genuinely empty method as dead code and drop it, since eliminating a call to an empty
     * method is normally a safe transformation - it just isn't safe here, where the whole point of the
     * call is triggering class initialization. Doing the real, idempotent work directly in the method
     * body sidesteps that: the call can no longer be optimized away as a no-op.
     */
    public static void init() {
        if (initialized) {
            return;
        }
        synchronized (OpenStego.class) {
            if (initialized) {
                return;
            }
            LabelUtil.addNamespace(NAMESPACE, "i18n.OpenStegoLabels");
            OpenStegoErrors.init();
            initialized = true;
        }
    }

    /**
     * Constructor using {@link OpenStegoConfig} object
     *
     * @param plugin Stego plugin to use
     * @param config OpenStegoConfig object with configuration data
     * @throws OpenStegoException Processing issues
     */
    public OpenStego(OpenStegoPlugin<?> plugin, OpenStegoConfig config) throws OpenStegoException {
        // Plugin is mandatory
        if (plugin == null) {
            throw new OpenStegoException(null, NAMESPACE, OpenStegoErrors.NO_PLUGIN_SPECIFIED);
        }
        this.plugin = plugin;
        // Config is mandatory
        assert config != null;
        this.config = config;
    }

    /**
     * Registers a listener to receive completion progress during the next embed / extract / mark
     * operation. Forwarded to the underlying plugin; pass {@code null} to disable reporting. Only the
     * heavy adaptive / UNIWARD / DWT-SVD plugins emit progress; others leave the caller to fall back
     * to an indeterminate indicator.
     *
     * @param listener progress listener, or {@code null}
     */
    public void setProgressListener(DoubleConsumer listener) {
        this.plugin.setProgressListener(listener);
    }

    /**
     * Method to embed the message data into the cover data
     *
     * @param msg           Message data to be embedded
     * @param msgFileName   Name of the message file
     * @param cover         Cover data into which message data needs to be embedded
     * @param coverFileName Name of the cover file
     * @param stegoFileName Name of the output stego file
     * @return Stego data containing the embedded message
     * @throws OpenStegoException Processing issues
     */
    public byte[] embedData(byte[] msg, String msgFileName, byte[] cover, String coverFileName, String stegoFileName)
            throws OpenStegoException {
        if (this.plugin.getPurpose() != OpenStegoPlugin.Purpose.DATA_HIDING) {
            throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.PLUGIN_DOES_NOT_SUPPORT_DH);
        }

        // Encrypted output takes the Argon2id position seed; unencrypted output keeps the legacy seed.
        boolean encrypted = this.config.isUseEncryption() && this.config.hasPassword();
        this.config.setPositionScheme(encrypted ? PositionSeed.Scheme.ARGON2ID : PositionSeed.Scheme.LEGACY_MD5);

        try {
            if (this.config.isUseCompression()) {
                CompressionCodec.Result compressed = CompressionCodec.compress(msg);
                msg = compressed.data;
                this.config.setCompressionMethod(compressed.method);
            } else {
                this.config.setCompressionMethod(CompressionCodec.METHOD_NONE);
            }

            // Encrypt data, if requested
            if (this.config.isUseEncryption()) {
                OpenStegoCrypto crypto = new OpenStegoCrypto(
                        this.config.getPassword(),
                        this.config.getEncryptionAlgorithm(),
                        this.config.isUseStrongEncryption());
                msg = crypto.encrypt(msg);
            }

            // The file name is stored unencrypted in the stego data; omit it when configured to do so
            String embeddedName = this.config.isEmbedFileName() ? msgFileName : null;
            return this.plugin.embedData(msg, embeddedName, cover, coverFileName, stegoFileName);
        } catch (OpenStegoException osEx) {
            throw osEx;
        } catch (Exception ex) {
            throw new OpenStegoException(ex);
        }
    }

    /**
     * Method to embed the message data into the cover data (alternate API)
     *
     * @param msgFile       File containing the message data to be embedded
     * @param coverFile     Cover file into which data needs to be embedded
     * @param stegoFileName Name of the output stego file
     * @return Stego data containing the embedded message
     * @throws OpenStegoException Processing issues
     */
    public byte[] embedData(File msgFile, File coverFile, String stegoFileName) throws OpenStegoException {
        String filename = null;

        // From a file, read in one exact-size allocation (fileToBytes); only stdin needs the growing buffer.
        // This keeps the peak memory of large payloads down (upstream issue #67).
        byte[] msg;
        if (msgFile == null) {
            try (InputStream is = System.in) {
                msg = CommonUtil.streamToBytes(is);
            } catch (IOException ioEx) {
                throw new OpenStegoException(ioEx);
            }
        } else {
            filename = msgFile.getName();
            msg = CommonUtil.fileToBytes(msgFile);
        }

        return embedData(
                msg,
                filename,
                coverFile == null ? null : CommonUtil.fileToBytes(coverFile),
                coverFile == null ? null : coverFile.getName(),
                stegoFileName);
    }

    /**
     * Method to embed the watermark signature data into the cover data
     *
     * @param sig           Signature data to be embedded
     * @param sigFileName   Name of the signature file
     * @param cover         Cover data into which signature data needs to be embedded
     * @param coverFileName Name of the cover file
     * @param stegoFileName Name of the output stego file
     * @return Stego data containing the embedded signature
     * @throws OpenStegoException Processing issues
     */
    public byte[] embedMark(byte[] sig, String sigFileName, byte[] cover, String coverFileName, String stegoFileName)
            throws OpenStegoException {
        if (this.plugin.getPurpose() != OpenStegoPlugin.Purpose.WATERMARKING) {
            throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.PLUGIN_DOES_NOT_SUPPORT_WM);
        }

        try {
            // No compression and encryption should be done as this is signature data
            return this.plugin.embedData(sig, sigFileName, cover, coverFileName, stegoFileName);
        } catch (OpenStegoException osEx) {
            throw osEx;
        } catch (Exception ex) {
            throw new OpenStegoException(ex);
        }
    }

    /**
     * Method to embed the watermark signature data into the cover data (alternate API)
     *
     * @param sigFile       File containing the signature data to be embedded
     * @param coverFile     Cover file into which data needs to be embedded
     * @param stegoFileName Name of the output stego file
     * @return Stego data containing the embedded signature
     * @throws OpenStegoException Processing issues
     */
    public byte[] embedMark(File sigFile, File coverFile, String stegoFileName) throws OpenStegoException {
        String filename = null;

        // From a file, read in one exact-size allocation; only stdin needs the growing buffer.
        byte[] sig;
        if (sigFile == null) {
            try (InputStream is = System.in) {
                sig = CommonUtil.streamToBytes(is);
            } catch (IOException ioEx) {
                throw new OpenStegoException(ioEx);
            }
        } else {
            filename = sigFile.getName();
            sig = CommonUtil.fileToBytes(sigFile);
        }

        return embedMark(
                sig,
                filename,
                coverFile == null ? null : CommonUtil.fileToBytes(coverFile),
                coverFile == null ? null : coverFile.getName(),
                stegoFileName);
    }

    /**
     * Method to extract the message data from stego data
     *
     * @param stegoData     Stego data from which the message needs to be extracted
     * @param stegoFileName Name of the stego file
     * @return Extracted message (List's first element is filename and second element is the message as byte array)
     * @throws OpenStegoException Processing issues
     */
    public List<?> extractData(byte[] stegoData, String stegoFileName) throws OpenStegoException {
        if (this.plugin.getPurpose() != OpenStegoPlugin.Purpose.DATA_HIDING) {
            throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.PLUGIN_DOES_NOT_SUPPORT_DH);
        }

        byte[] msg;
        List<Object> output = new ArrayList<>();

        try {
            // Old and unencrypted files use the legacy seed; newer encrypted output retries with Argon2id.
            List<Object> head = withSeedFallback(this.config, () -> {
                List<Object> pair = new ArrayList<>();
                pair.add(this.plugin.extractMsgFileName(stegoData, stegoFileName));
                pair.add(this.plugin.extractData(stegoData, stegoFileName, null));
                return pair;
            });
            // Add file name as first element of output list
            output.add(head.get(0));
            msg = (byte[]) head.get(1);

            // A lone part of a multi-cover split looks like this: its manifest was embedded as
            // ordinary (uncompressed/unencrypted) payload, so without this check it would silently
            // fall through to the decrypt/decompress logic below and come out corrupted instead of
            // producing a clear error.
            MultiPartSplitManifest splitManifest = null;
            try {
                splitManifest = MultiPartSplitManifest.parse(msg);
            } catch (OpenStegoException notAManifest) {
                // Not a split part; fall through to ordinary extraction below.
            }
            if (splitManifest != null) {
                throw new OpenStegoException(
                        null,
                        OpenStego.NAMESPACE,
                        OpenStegoErrors.SPLIT_MANIFEST_INCOMPLETE,
                        splitManifest.getTotalParts(),
                        1);
            }

            // Decrypt data, if required
            if (this.config.isUseEncryption()) {
                OpenStegoCrypto crypto =
                        new OpenStegoCrypto(this.config.getPassword(), this.config.getEncryptionAlgorithm());
                msg = crypto.decrypt(msg);
            }

            // Decompress data, if required
            if (this.config.isUseCompression()) {
                msg = CompressionCodec.decompress(msg, this.config.getCompressionMethod());
            }

            // Add message as second element of output list
            output.add(msg);
        } catch (OpenStegoException osEx) {
            throw osEx;
        } catch (Exception ex) {
            throw new OpenStegoException(ex);
        }

        return output;
    }

    /** One read attempt. {@link #withSeedFallback} may run it twice. */
    @FunctionalInterface
    public interface SeedAttempt<T> {
        T run() throws OpenStegoException;
    }

    /**
     * Runs a read under the legacy position seed. If it fails and a password was given, runs it again under
     * the Argon2id seed that newer encrypted output uses. Failure modes differ by plugin (bad header, unreadable
     * image data), so any failure qualifies. If the Argon2id attempt also fails, its error is the one reported.
     * Used by single-file extraction here and by the multi-cover splitter, so the two cannot drift apart.
     *
     * @param config  Config whose position scheme is set for each attempt
     * @param attempt The read to run
     * @return The attempt's result
     * @throws OpenStegoException The Argon2id attempt's error, or the legacy error when there is no password
     */
    public static <T> T withSeedFallback(OpenStegoConfig config, SeedAttempt<T> attempt) throws OpenStegoException {
        config.setPositionScheme(PositionSeed.Scheme.LEGACY_MD5);
        try {
            return attempt.run();
        } catch (OpenStegoException ex) {
            if (!config.hasPassword()) {
                throw ex;
            }
            config.setPositionScheme(PositionSeed.Scheme.ARGON2ID);
            return attempt.run();
        }
    }

    /**
     * Method to extract the message data from stego data (alternate API)
     *
     * @param stegoFile Stego file from which message needs to be extracted
     * @return Extracted message (List's first element is filename and second element is the message as byte array)
     * @throws OpenStegoException Processing issues
     */
    public List<?> extractData(File stegoFile) throws OpenStegoException {
        return extractData(CommonUtil.fileToBytes(stegoFile), stegoFile.getName());
    }

    /**
     * Method to check the correlation for the given image and the original signature
     *
     * @param stegoData     Stego data containing the watermark
     * @param stegoFileName Name of the stego file
     * @param origSigData   Original signature data
     * @return Correlation
     * @throws OpenStegoException Processing issues
     */
    public double checkMark(byte[] stegoData, String stegoFileName, byte[] origSigData) throws OpenStegoException {
        if (this.plugin.getPurpose() != OpenStegoPlugin.Purpose.WATERMARKING) {
            throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.PLUGIN_DOES_NOT_SUPPORT_WM);
        }

        double correl = this.plugin.checkMark(stegoData, stegoFileName, origSigData);
        if (Double.isNaN(correl)) {
            correl = 0.0;
        }
        return correl;
    }

    /**
     * Method to check the correlation for the given image and the original signature (alternate API)
     *
     * @param stegoFile   Stego file from which watermark needs to be extracted
     * @param origSigFile Original signature file
     * @return Correlation
     * @throws OpenStegoException Processing issues
     */
    public double checkMark(File stegoFile, File origSigFile) throws OpenStegoException {
        return checkMark(CommonUtil.fileToBytes(stegoFile), stegoFile.getName(), CommonUtil.fileToBytes(origSigFile));
    }

    /**
     * Method to generate the signature data using the given plugin
     *
     * @return Signature data
     * @throws OpenStegoException Processing issues
     */
    public byte[] generateSignature() throws OpenStegoException {
        if (this.plugin.getPurpose() != OpenStegoPlugin.Purpose.WATERMARKING) {
            throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.PLUGIN_DOES_NOT_SUPPORT_WM);
        }

        if (!this.config.isPasswordSet()) {
            throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.PWD_MANDATORY_FOR_GENSIG);
        }

        return this.plugin.generateSignature();
    }

    /**
     * Method to get difference between original cover file and the stegged file
     *
     * @param stegoData     Stego data containing the embedded data
     * @param stegoFileName Name of the stego file
     * @param coverData     Original cover data
     * @param coverFileName Name of the cover file
     * @param diffFileName  Name of the output difference file
     * @return Difference data
     * @throws OpenStegoException Processing issues
     */
    public byte[] getDiff(
            byte[] stegoData, String stegoFileName, byte[] coverData, String coverFileName, String diffFileName)
            throws OpenStegoException {
        return this.plugin.getDiff(stegoData, stegoFileName, coverData, coverFileName, diffFileName);
    }

    /**
     * Method to get difference between original cover file and the stegged file
     *
     * @param stegoFile    Stego file containing the embedded data
     * @param coverFile    Original cover file
     * @param diffFileName Name of the output difference file
     * @return Difference data
     * @throws OpenStegoException Processing issues
     */
    public byte[] getDiff(File stegoFile, File coverFile, String diffFileName) throws OpenStegoException {
        return getDiff(
                CommonUtil.fileToBytes(stegoFile),
                stegoFile.getName(),
                CommonUtil.fileToBytes(coverFile),
                coverFile.getName(),
                diffFileName);
    }

    /**
     * Get method for configuration data
     *
     * @return Configuration data
     */
    public OpenStegoConfig getConfig() {
        return this.config;
    }
}
