/*
 * Steganography utility to hide messages into cover files
 * Author: Samir Vaidya (mailto:syvaidya@gmail.com)
 * Copyright (c) Samir Vaidya
 * Modifications copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop.plugin.lsb;

import com.openstego.desktop.OpenStegoConfig;
import com.openstego.desktop.OpenStegoException;
import com.openstego.desktop.util.CompressionCodec;
import com.openstego.desktop.util.LabelUtil;
import com.openstego.desktop.util.PositionSeed;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * This class holds the header data for the data that needs to be embedded in the image.
 * First, the header data gets written inside the image, and then the actual data is written.
 */
public class LSBDataHeader {
    // This class throws OpenStegoException under LSBPlugin.NAMESPACE ("LSB") on a header mismatch,
    // but is also used directly by plugins that never construct an LSBPlugin/RandomLSBPlugin instance
    // (e.g. AdaptiveImagePlugin, which reuses this header format) - only LSBPlugin's own constructor
    // registered that namespace, so those callers could throw with the namespace's labels never
    // registered, crashing message construction instead of reporting the header error. A real static
    // initializer guarantees this runs whenever this class is actually used, regardless of which
    // plugin got there first.
    static {
        LabelUtil.addNamespace(LSBPlugin.NAMESPACE, "i18n.LSBPluginLabels");
        LSBErrors.init();
    }
    /**
     * Magic string at the start of the header to identify OpenStego embedded data
     */
    public static final byte[] DATA_STAMP = "OPENSTEGO".getBytes(StandardCharsets.UTF_8);

    /**
     * Header version byte for the legacy position seed (MD5). The version actually written and checked comes
     * from the config's {@link com.openstego.desktop.util.PositionSeed.Scheme}: 2 for legacy, 3 for Argon2id.
     * This constant only sizes the header.
     */
    public static final byte[] HEADER_VERSION = new byte[] {(byte) 2};

    /**
     * Length of the fixed portion of the header
     */
    private static final int FIXED_HEADER_LENGTH = 8;

    /**
     * Length of the encryption algorithm string
     */
    private static final int CRYPT_ALGO_LENGTH = 8;

    /**
     * Length of the data embedded in the image (excluding the header data)
     */
    private final int dataLength;

    /**
     * Number of bits used per color channel for embedding the data
     */
    private int channelBitsUsed;

    /**
     * Name of the file being embedded in the image (as byte array)
     */
    private final byte[] fileName;

    /**
     * OpenStegoConfig instance to hold the configuration data
     */
    private final OpenStegoConfig config;

    /**
     * This constructor should normally be used when writing the data.
     *
     * @param dataLength      Length of the data embedded in the image (excluding the header data)
     * @param channelBitsUsed Number of bits used per color channel for embedding the data
     * @param fileName        Name of the file of data being embedded
     * @param config          OpenStegoConfig instance to hold the configuration data
     */
    public LSBDataHeader(int dataLength, int channelBitsUsed, String fileName, OpenStegoConfig config) {
        this.dataLength = dataLength;
        this.channelBitsUsed = channelBitsUsed;
        this.config = config;

        if (fileName == null) {
            this.fileName = new byte[0];
        } else {
            // The header stores the name length in a single byte, so keep the stored name within 255
            // bytes. Trim whole characters (not raw bytes) so multi-byte sequences are never split.
            byte[] nameBytes = fileName.getBytes(StandardCharsets.UTF_8);
            while (nameBytes.length > 255) {
                fileName = fileName.substring(0, fileName.length() - 1);
                nameBytes = fileName.getBytes(StandardCharsets.UTF_8);
            }
            this.fileName = nameBytes;
        }
    }

    /**
     * This constructor should be used when reading embedded data from an InputStream.
     *
     * @param dataInStream Data input stream containing the embedded data
     * @param config       OpenStegoConfig instance to hold the configuration data
     * @throws OpenStegoException Processing issues
     */
    public LSBDataHeader(InputStream dataInStream, OpenStegoConfig config) throws OpenStegoException {
        int stampLen;
        int versionLen;
        int fileNameLen;
        int channelBits;
        int n;
        byte[] header;
        byte[] cryptAlgo;
        byte[] stamp;
        byte[] version;

        stampLen = DATA_STAMP.length;
        versionLen = HEADER_VERSION.length;
        header = new byte[FIXED_HEADER_LENGTH];
        cryptAlgo = new byte[CRYPT_ALGO_LENGTH];
        stamp = new byte[stampLen];
        version = new byte[versionLen];

        try {
            n = dataInStream.read(stamp, 0, stampLen);
            if (n == -1 || !Arrays.equals(stamp, DATA_STAMP)) {
                throw new OpenStegoException(null, LSBPlugin.NAMESPACE, LSBErrors.INVALID_STEGO_HEADER);
            }

            n = dataInStream.read(version, 0, versionLen);
            // Either version is readable. Which seed the positions used is decided by the caller's retry, and
            // sequential plugins (no seed) read a version-3 header without caring about the seed.
            if (n == -1 || !PositionSeed.isKnownHeaderVersion(version[0])) {
                throw new OpenStegoException(null, LSBPlugin.NAMESPACE, LSBErrors.INVALID_HEADER_VERSION);
            }

            n = dataInStream.read(header, 0, FIXED_HEADER_LENGTH);
            if (n < FIXED_HEADER_LENGTH) {
                throw new OpenStegoException(null, LSBPlugin.NAMESPACE, LSBErrors.INVALID_STEGO_HEADER);
            }
            this.dataLength = (Byte.toUnsignedInt(header[0])
                    + (Byte.toUnsignedInt(header[1]) << 8)
                    + (Byte.toUnsignedInt(header[2]) << 16)
                    + (Byte.toUnsignedInt(header[3]) << 24));
            if (this.dataLength < 0) {
                throw new OpenStegoException(null, LSBPlugin.NAMESPACE, LSBErrors.INVALID_STEGO_HEADER);
            }
            channelBits = header[4];
            if (channelBits < 1 || channelBits > 8) {
                throw new OpenStegoException(null, LSBPlugin.NAMESPACE, LSBErrors.INVALID_STEGO_HEADER);
            }
            // Read filename length as an unsigned byte so that names of 128-255 bytes are handled correctly
            fileNameLen = header[5] & 0xFF;
            // byte 6 was a strict 0/1 flag; old files only ever wrote 0 or 1, so this still reads them
            // the same way while newer values select a CompressionCodec method.
            int compressionMethod = header[6] & 0xFF;
            config.setCompressionMethod(compressionMethod);
            config.setUseCompression(compressionMethod != CompressionCodec.METHOD_NONE);
            config.setUseEncryption(header[7] == 1);

            n = dataInStream.read(cryptAlgo, 0, CRYPT_ALGO_LENGTH);
            if (n < CRYPT_ALGO_LENGTH) {
                throw new OpenStegoException(null, LSBPlugin.NAMESPACE, LSBErrors.INVALID_STEGO_HEADER);
            }
            config.setEncryptionAlgorithm(new String(cryptAlgo, StandardCharsets.UTF_8).trim());

            if (fileNameLen == 0) {
                this.fileName = new byte[0];
            } else {
                this.fileName = new byte[fileNameLen];
                n = dataInStream.read(this.fileName, 0, fileNameLen);
                if (n < fileNameLen) {
                    throw new OpenStegoException(null, LSBPlugin.NAMESPACE, LSBErrors.INVALID_STEGO_HEADER);
                }
            }
        } catch (OpenStegoException osEx) {
            throw osEx;
        } catch (Exception ex) {
            throw new OpenStegoException(ex);
        }

        this.channelBitsUsed = channelBits;
        this.config = config;
    }

    /**
     * This method generates the header in the form of byte array based on the parameters provided in the constructor.
     *
     * @return Header data
     */
    public byte[] getHeaderData() {
        byte[] out;
        int stampLen;
        int versionLen;
        int currIndex = 0;

        stampLen = DATA_STAMP.length;
        versionLen = HEADER_VERSION.length;
        out = new byte[stampLen + versionLen + FIXED_HEADER_LENGTH + CRYPT_ALGO_LENGTH + this.fileName.length];

        System.arraycopy(DATA_STAMP, 0, out, currIndex, stampLen);
        currIndex += stampLen;

        out[currIndex] = this.config.getPositionScheme().headerVersion();
        currIndex += versionLen;

        out[currIndex++] = (byte) ((this.dataLength & 0x000000FF));
        out[currIndex++] = (byte) ((this.dataLength & 0x0000FF00) >> 8);
        out[currIndex++] = (byte) ((this.dataLength & 0x00FF0000) >> 16);
        out[currIndex++] = (byte) ((this.dataLength & 0xFF000000) >> 24);
        out[currIndex++] = (byte) this.channelBitsUsed;
        out[currIndex++] = (byte) this.fileName.length;
        out[currIndex++] = (byte) this.config.getCompressionMethod();
        out[currIndex++] = (byte) (this.config.isUseEncryption() ? 1 : 0);

        if (this.config.getEncryptionAlgorithm() != null) {
            byte[] encAlgo = this.config.getEncryptionAlgorithm().getBytes(StandardCharsets.UTF_8);
            System.arraycopy(encAlgo, 0, out, currIndex, Math.min(encAlgo.length, CRYPT_ALGO_LENGTH));
        }
        currIndex += CRYPT_ALGO_LENGTH;

        if (this.fileName.length > 0) {
            System.arraycopy(this.fileName, 0, out, currIndex, this.fileName.length);
            // currIndex += this.fileName.length;
        }

        return out;
    }

    /**
     * Get Method for channelBitsUsed
     *
     * @return channelBitsUsed
     */
    public int getChannelBitsUsed() {
        return this.channelBitsUsed;
    }

    /**
     * Set Method for channelBitsUsed
     *
     * @param channelBitsUsed Value to be set
     */
    public void setChannelBitsUsed(int channelBitsUsed) {
        this.channelBitsUsed = channelBitsUsed;
    }

    /**
     * Get Method for dataLength
     *
     * @return dataLength
     */
    public int getDataLength() {
        return this.dataLength;
    }

    /**
     * Get Method for fileName
     *
     * @return fileName
     */
    public String getFileName() {
        String name;

        name = new String(this.fileName, StandardCharsets.UTF_8);
        return name;
    }

    /**
     * Method to get size of the current header
     *
     * @return Header size
     */
    public int getHeaderSize() {
        return DATA_STAMP.length
                + HEADER_VERSION.length
                + FIXED_HEADER_LENGTH
                + CRYPT_ALGO_LENGTH
                + this.fileName.length;
    }

    /**
     * Method to get the maximum possible size of the header
     *
     * @return Maximum possible header size
     */
    public static int getMaxHeaderSize() {
        // Max file name length assumed to be 256
        return DATA_STAMP.length + HEADER_VERSION.length + FIXED_HEADER_LENGTH + CRYPT_ALGO_LENGTH + 256;
    }
}
