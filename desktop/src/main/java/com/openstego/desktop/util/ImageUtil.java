/*
 * Steganography utility to hide messages into cover files
 * Author: Samir Vaidya (mailto:syvaidya@gmail.com)
 * Copyright (c) Samir Vaidya
 * Modifications copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop.util;

import com.openstego.desktop.OpenStego;
import com.openstego.desktop.OpenStegoErrors;
import com.openstego.desktop.OpenStegoException;
import com.openstego.desktop.OpenStegoPlugin;
import java.awt.Graphics2D;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DirectColorModel;
import java.awt.image.Raster;
import java.io.*;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.imageio.*;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.plugins.jpeg.JPEGImageWriteParam;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import org.w3c.dom.Node;

/**
 * Image utilities
 */
public class ImageUtil {

    /**
     * Constructor is private so that this class is not instantiated
     */
    private ImageUtil() {}

    /**
     * Default image type in case not provided
     */
    public static final String DEFAULT_IMAGE_TYPE = "png";

    /**
     * Explicit JPEG output quality (0.0-1.0) overriding the stored user preference. Set from the CLI
     * {@code --quality} option / GUI so callers can control JPEG compression (upstream issue #24). Null
     * means "use the preference, else the default".
     */
    private static volatile Float jpegQualityOverride = null;

    /**
     * Sets the JPEG output quality override.
     *
     * @param quality Quality in [0.0, 1.0], or null to clear the override
     */
    public static void setJpegQuality(Float quality) {
        if (quality == null) {
            jpegQualityOverride = null;
        } else {
            jpegQualityOverride = Math.max(0.0f, Math.min(1.0f, quality));
        }
    }

    /**
     * Method to generate a random image filled with noise.
     *
     * @param numOfPixels Number of pixels required in the image
     * @return Random image filled with noise
     * @throws OpenStegoException Processing issues
     */
    public static ImageHolder generateRandomImage(int numOfPixels) throws OpenStegoException {
        final double ASPECT_RATIO = 4.0 / 3.0;
        int width;
        int height;
        byte[] rgbValue = new byte[3];
        BufferedImage image;
        // Use the platform default SecureRandom; the deprecated "SHA1PRNG" algorithm is not
        // guaranteed to be available on all JREs.
        SecureRandom random = new SecureRandom();

        width = (int) Math.ceil(Math.sqrt(numOfPixels * ASPECT_RATIO));
        height = (int) Math.ceil(numOfPixels / (double) width);

        image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                random.nextBytes(rgbValue);
                image.setRGB(
                        x,
                        y,
                        CommonUtil.byteToInt(rgbValue[0])
                                + (CommonUtil.byteToInt(rgbValue[1]) << 8)
                                + (CommonUtil.byteToInt(rgbValue[2]) << 16));
            }
        }

        return new ImageHolder(image, null);
    }

    /**
     * Method to convert BufferedImage to byte array
     *
     * @param image         Image data
     * @param imageFileName Name of the image file
     * @param plugin        Reference to the plugin
     * @return Image data as byte array
     * @throws OpenStegoException Processing issues
     */
    public static byte[] imageToByteArray(ImageHolder image, String imageFileName, OpenStegoPlugin<?> plugin)
            throws OpenStegoException {
        return imageToByteArray(image, imageFileName, plugin.getWritableFileExtensions());
    }

    /**
     * Method to convert BufferedImage to byte array
     *
     * @param image          Image data
     * @param imageFileName  Name of the image file
     * @param writableFormats List of writable file extensions to validate against
     * @return Image data as byte array
     * @throws OpenStegoException Processing issues
     */
    public static byte[] imageToByteArray(ImageHolder image, String imageFileName, List<String> writableFormats)
            throws OpenStegoException {
        ByteArrayOutputStream barrOS = new ByteArrayOutputStream(32 * 1024);
        String imageType;

        if (imageFileName != null) {
            imageType =
                    imageFileName.substring(imageFileName.lastIndexOf('.') + 1).toLowerCase();
            if (!writableFormats.contains(imageType)) {
                throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.IMAGE_TYPE_INVALID, imageType);
            }
            if (imageType.equals("jp2")) {
                imageType = "jpeg 2000";
            }
            writeImage(image, imageType, barrOS);
        } else {
            writeImage(image, DEFAULT_IMAGE_TYPE, barrOS);
        }
        return barrOS.toByteArray();
    }

    /**
     * Method to convert byte array to image
     *
     * @param imageData   Image data as byte array
     * @param imgFileName Name of the image file
     * @return Buffered image
     * @throws OpenStegoException Processing issues
     */
    public static ImageHolder byteArrayToImage(byte[] imageData, String imgFileName) throws OpenStegoException {
        if (imageData == null) {
            return null;
        }

        ImageHolder image = readImage(new ByteArrayInputStream(imageData));
        if (image == null) {
            throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.IMAGE_FILE_INVALID, imgFileName);
        }
        // ImageIO returns raw stored pixels and ignores the Exif/eXIf orientation tag, so a portrait photo
        // stored landscape-with-orientation would be embedded (and re-emitted) sideways relative to how
        // every viewer renders it. Normalize here, the single decode funnel shared by the data-hiding and
        // watermarking paths, so both stay upright. Drop the now-stale metadata too: writeJpegImage copies
        // the source EXIF (orientation included) into JPEG output, which would otherwise re-rotate the
        // upright pixels. Our lossless output then carries no orientation tag, so a re-decode is a no-op and
        // embed/extract (and watermark embed/detect) agree.
        int orientation = ExifUtil.readExifOrientation(imageData);
        if (orientation != 1) {
            image.setImage(applyExifOrientation(image.getImage(), orientation));
            image.setMetadata(null);
        }
        return image;
    }

    /**
     * Apply an Exif orientation (1-8) to an image, returning an upright copy as {@link BufferedImage#TYPE_INT_ARGB}.
     * Pixels are remapped exactly (no interpolation); orientations 5-8 swap width and height. Orientation 1
     * yields a plain ARGB copy. This is what makes the embedded/extracted stego image match how viewers
     * (which honor the tag) render the original cover.
     *
     * @param src         source image
     * @param orientation Exif orientation value 1-8
     * @return upright ARGB image
     */
    public static BufferedImage applyExifOrientation(BufferedImage src, int orientation) {
        int w = src.getWidth();
        int h = src.getHeight();
        boolean swap = orientation >= 5 && orientation <= 8;
        int dw = swap ? h : w;
        int dh = swap ? w : h;
        BufferedImage dst = new BufferedImage(dw, dh, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = src.getRGB(x, y);
                int dx;
                int dy;
                switch (orientation) {
                    case 2:
                        dx = w - 1 - x;
                        dy = y;
                        break; // mirror horizontal
                    case 3:
                        dx = w - 1 - x;
                        dy = h - 1 - y;
                        break; // rotate 180
                    case 4:
                        dx = x;
                        dy = h - 1 - y;
                        break; // mirror vertical
                    case 5:
                        dx = y;
                        dy = x;
                        break; // transpose
                    case 6:
                        dx = h - 1 - y;
                        dy = x;
                        break; // rotate 90 CW
                    case 7:
                        dx = h - 1 - y;
                        dy = w - 1 - x;
                        break; // transverse
                    case 8:
                        dx = y;
                        dy = w - 1 - x;
                        break; // rotate 90 CCW
                    default:
                        dx = x;
                        dy = y;
                        break; // 1 = normal
                }
                dst.setRGB(dx, dy, rgb);
            }
        }
        return dst;
    }

    /**
     * Get RGB data array from given image
     *
     * @param image Image
     * @return List with three elements of two-dimensional int's - R, G and B
     */
    @SuppressWarnings("unused")
    public static List<int[][]> getRgbFromImage(BufferedImage image) {
        List<int[][]> rgb = new ArrayList<>();
        int[][] r;
        int[][] g;
        int[][] b;
        int width;
        int height;

        width = image.getWidth();
        height = image.getHeight();

        r = new int[height][width];
        g = new int[height][width];
        b = new int[height][width];

        for (int i = 0; i < height; i++) {
            for (int j = 0; j < width; j++) {
                r[i][j] = (image.getRGB(j, i) >> 16) & 0xFF;
                g[i][j] = (image.getRGB(j, i) >> 8) & 0xFF;
                b[i][j] = (image.getRGB(j, i)) & 0xFF;
            }
        }

        rgb.add(r);
        rgb.add(g);
        rgb.add(b);

        return rgb;
    }

    /**
     * Get YUV data from given image's RGB data
     *
     * @param image Image
     * @return List with three elements of two-dimensional int's - Y, U and V
     */
    public static List<int[][]> getYuvFromImage(BufferedImage image) {
        List<int[][]> yuv = new ArrayList<>();
        int[][] y;
        int[][] u;
        int[][] v;
        int[][] aa;
        int a;
        int r;
        int g;
        int b;
        int width;
        int height;

        width = image.getWidth();
        height = image.getHeight();

        y = new int[height][width];
        u = new int[height][width];
        v = new int[height][width];
        aa = new int[height][width];

        for (int i = 0; i < height; i++) {
            for (int j = 0; j < width; j++) {
                a = (image.getRGB(j, i) >> 24) & 0xFF;
                r = (image.getRGB(j, i) >> 16) & 0xFF;
                g = (image.getRGB(j, i) >> 8) & 0xFF;
                b = (image.getRGB(j, i)) & 0xFF;

                // Convert RGB to YUV colorspace
                y[i][j] = (int) ((0.299 * r) + (0.587 * g) + (0.114 * b));
                u[i][j] = (int) ((-0.147 * r) - (0.289 * g) + (0.436 * b));
                v[i][j] = (int) ((0.615 * r) - (0.515 * g) - (0.100 * b));
                aa[i][j] = a;
            }
        }

        yuv.add(y);
        yuv.add(u);
        yuv.add(v);
        yuv.add(aa);

        return yuv;
    }

    /**
     * Get image from given RGB data
     *
     * @param rgb List with three elements of two-dimensional int's - R, G and B
     * @return Image
     */
    @SuppressWarnings("unused")
    public static BufferedImage getImageFromRgb(List<int[][]> rgb) {
        BufferedImage image;
        int width;
        int height;
        int[][] r;
        int[][] g;
        int[][] b;

        r = rgb.get(0);
        g = rgb.get(1);
        b = rgb.get(2);

        height = r.length;
        width = r[0].length;
        image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);

        for (int i = 0; i < height; i++) {
            for (int j = 0; j < width; j++) {
                image.setRGB(j, i, (r[i][j] << 16) + (g[i][j] << 8) + b[i][j]);
            }
        }

        return image;
    }

    /**
     * Get image (with RGB data) from given YUV data
     *
     * @param yuv     List with three elements of two-dimensional int's - Y, U and V
     * @param imgType Type of image (e.g. BufferedImage.TYPE_INT_RGB)
     * @return Image
     */
    public static BufferedImage getImageFromYuv(List<int[][]> yuv, int imgType) {
        BufferedImage image;
        int width;
        int height;
        int a;
        int r;
        int g;
        int b;
        int[][] y;
        int[][] u;
        int[][] v;
        int[][] aa;

        y = yuv.get(0);
        u = yuv.get(1);
        v = yuv.get(2);
        aa = yuv.get(3);

        height = y.length;
        width = y[0].length;
        image = new BufferedImage(width, height, (imgType == 0 ? BufferedImage.TYPE_INT_RGB : imgType));

        for (int i = 0; i < height; i++) {
            for (int j = 0; j < width; j++) {
                // Convert YUV back to RGB
                r = pixelRange(y[i][j] + 1.140 * v[i][j]);
                g = pixelRange(y[i][j] - 0.395 * u[i][j] - 0.581 * v[i][j]);
                b = pixelRange(y[i][j] + 2.032 * u[i][j]);
                a = aa[i][j];

                image.setRGB(j, i, (a << 24) + (r << 16) + (g << 8) + b);
            }
        }

        return image;
    }

    /**
     * Utility method to limit the value within [0,255] range
     *
     * @param p Input value
     * @return Limited value
     */
    public static int pixelRange(int p) {
        return ((p > 255) ? 255 : Math.max(p, 0));
    }

    /**
     * Utility method to limit the value within [0,255] range
     *
     * @param p Input value
     * @return Limited value
     */
    public static int pixelRange(double p) {
        return ((p > 255) ? 255 : (p < 0) ? 0 : (int) p);
    }

    /**
     * Method to pad an image such that it becomes perfect square. The padding uses black color
     *
     * @param image Input image
     */
    public static void makeImageSquare(ImageHolder image) {
        int max;

        max = Math.max(image.getImage().getWidth(), image.getImage().getHeight());
        cropImage(image, max, max);
    }

    /**
     * Method crop an image to the given dimensions. If dimensions are more than the input image size, then the image
     * gets padded with black color
     *
     * @param image      Input image
     * @param cropWidth  Width required for cropped image
     * @param cropHeight Height required for cropped image
     */
    public static void cropImage(ImageHolder image, int cropWidth, int cropHeight) {
        BufferedImage retImg;
        int width;
        int height;

        width = image.getImage().getWidth();
        height = image.getImage().getHeight();

        retImg = new BufferedImage(cropWidth, cropHeight, BufferedImage.TYPE_INT_RGB);

        // Bulk-copy the overlapping region in a single operation; the remaining area stays black
        // (the default value for a TYPE_INT_RGB image), matching the original padding behavior.
        int copyWidth = Math.min(width, cropWidth);
        int copyHeight = Math.min(height, cropHeight);
        if (copyWidth > 0 && copyHeight > 0) {
            int[] pixels = image.getImage().getRGB(0, 0, copyWidth, copyHeight, null, 0, copyWidth);
            retImg.setRGB(0, 0, copyWidth, copyHeight, pixels, 0, copyWidth);
        }

        image.setImage(retImg);
    }

    /**
     * Method generate difference image between two given images
     *
     * @param leftImage  Left input image
     * @param rightImage Right input image
     * @return Difference image
     * @throws OpenStegoException Processing issues
     */
    public static ImageHolder getDiffImage(ImageHolder leftImage, ImageHolder rightImage) throws OpenStegoException {
        int leftW;
        int leftH;
        int rightW;
        int rightH;
        int min;
        int max;
        int diff;
        BufferedImage diffImage;

        leftW = leftImage.getImage().getWidth();
        leftH = leftImage.getImage().getHeight();
        rightW = rightImage.getImage().getWidth();
        rightH = rightImage.getImage().getHeight();
        if (leftW != rightW || leftH != rightH) {
            throw new OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.IMAGE_FILE_INVALID);
        }
        diffImage = new BufferedImage(leftW, leftH, BufferedImage.TYPE_INT_RGB);

        min = Math.abs(leftImage.getImage().getRGB(0, 0) - rightImage.getImage().getRGB(0, 0));
        max = min;

        for (int i = 0; i < leftW; i++) {
            for (int j = 0; j < leftH; j++) {
                diff = Math.abs(leftImage.getImage().getRGB(i, j)
                        - rightImage.getImage().getRGB(i, j));
                // error += diff * diff;
                if (diff < min) {
                    min = diff;
                }
                if (diff > max) {
                    max = diff;
                }
            }
        }

        for (int i = 0; i < leftW; i++) {
            for (int j = 0; j < leftH; j++) {
                diff = Math.abs(leftImage.getImage().getRGB(i, j)
                        - rightImage.getImage().getRGB(i, j));
                diffImage.setRGB(i, j, pixelRange((double) (diff - min) / (double) (max - min) * Math.pow(2, 32)));
            }
        }

        return new ImageHolder(diffImage, null);
    }

    /**
     * Extracts the embedded ICC colour profile from an image, if any. Only images decoded with an explicit
     * {@link ICC_ColorSpace} (i.e. a profile was embedded in the source file) return a non-null result;
     * images in the JVM's default sRGB space have no profile to preserve.
     *
     * @param image Source image
     * @return Raw ICC profile bytes, or null if the source carried no embedded profile
     */
    public static byte[] extractIccProfile(BufferedImage image) {
        if (image == null) {
            return null;
        }
        ColorSpace cs = image.getColorModel().getColorSpace();
        if (cs instanceof ICC_ColorSpace) {
            try {
                return ((ICC_ColorSpace) cs).getProfile().getData();
            } catch (RuntimeException ex) {
                return null;
            }
        }
        return null;
    }

    /**
     * Re-tags an output image with a previously-captured ICC profile so that colour-managed viewers render it
     * the same way the source was rendered (upstream issue #62: "icc profile is removed after embedding").
     * <p>
     * The steganography and watermarking pipelines work on the image's sRGB pixel values, so the profile can
     * be re-attached <em>losslessly</em> (the raster samples are reinterpreted, never converted) only when the
     * profile is an sRGB-family profile - which is verified by sampling the colour space for near-identity to
     * sRGB. This keeps hidden LSB data byte-exact. Wide-gamut profiles (e.g. Display&nbsp;P3, Adobe&nbsp;RGB)
     * cannot be re-attached without a colour conversion that would corrupt the hidden bits, so the output is
     * left in sRGB (a documented limitation). When in doubt, the original image is returned unchanged.
     *
     * @param image       Output image whose pixels are in sRGB
     * @param profileBytes ICC profile bytes captured from the source (may be null)
     * @return An image tagged with the profile, or the original image when the profile cannot be preserved
     */
    public static BufferedImage tagWithProfile(BufferedImage image, byte[] profileBytes) {
        if (profileBytes == null || image == null) {
            return image;
        }
        ICC_Profile profile;
        ICC_ColorSpace cs;
        try {
            profile = ICC_Profile.getInstance(profileBytes);
            if (profile.getColorSpaceType() != ColorSpace.TYPE_RGB) {
                return image; // Only RGB profiles map onto our packed-int RGB rasters
            }
            cs = new ICC_ColorSpace(profile);
        } catch (RuntimeException ex) {
            return image;
        }
        if (!isSrgbFamily(cs)) {
            return image; // Wide-gamut: leave as sRGB rather than corrupt pixels with a conversion
        }

        boolean hasAlpha = image.getColorModel().hasAlpha();
        int bits = hasAlpha ? 32 : 24;
        int alphaMask = hasAlpha ? 0xFF000000 : 0;
        try {
            DirectColorModel dcm =
                    new DirectColorModel(cs, bits, 0xFF0000, 0xFF00, 0xFF, alphaMask, false, DataBuffer.TYPE_INT);
            Raster raster = image.getRaster();
            if (!dcm.isCompatibleRaster(raster)) {
                return image; // Unexpected raster layout - don't risk it
            }
            // Reinterpret the SAME raster under the ICC colour model: sample values are untouched, so any
            // embedded data survives byte-for-byte; ImageIO then emits an iCCP chunk (PNG) / APP2 marker (JPEG).
            return new BufferedImage(dcm, image.getRaster(), false, null);
        } catch (RuntimeException ex) {
            return image;
        }
    }

    /** Whether a colour space is sRGB-family (re-tagging onto sRGB pixels is appearance-correct and lossless). */
    private static boolean isSrgbFamily(ICC_ColorSpace cs) {
        if (cs.isCS_sRGB()) {
            return true;
        }
        float[][] pts = {{0.25f, 0.5f, 0.75f}, {0.8f, 0.2f, 0.4f}, {0.1f, 0.9f, 0.6f}, {0.95f, 0.95f, 0.95f}};
        try {
            double max = 0.0;
            for (float[] p : pts) {
                float[] out = cs.toRGB(p);
                for (int i = 0; i < 3; i++) {
                    max = Math.max(max, Math.abs(out[i] - p[i]));
                }
            }
            // Strict bound: < 0.5/255 guarantees the re-tag round-trips through getRGB without flipping an LSB.
            return max < 0.0015;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /**
     * Returns an opaque RGB copy of an image, compositing any translucency over white. Used before writing to
     * formats (JPEG, BMP) that cannot encode an alpha channel, so they no longer fail with
     * "image cannot be encoded with compression type ..." (upstream issue #58).
     *
     * @param image Source image
     * @return The image itself when already opaque, otherwise an alpha-flattened {@link BufferedImage#TYPE_INT_RGB} copy
     */
    private static BufferedImage flattenAlpha(BufferedImage image) {
        if (!image.getColorModel().hasAlpha()) {
            return image;
        }
        BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        try {
            g.setColor(java.awt.Color.WHITE);
            g.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            g.drawImage(image, 0, 0, null);
        } finally {
            g.dispose();
        }
        return rgb;
    }

    private static void writeImage(ImageHolder image, String imageType, OutputStream os) throws OpenStegoException {
        if ("jpeg".equals(imageType) || "jpg".equals(imageType)) {
            writeJpegImage(image, os);
        } else {
            // BMP from ImageIO cannot carry an alpha channel (32-bit BI_RGB fails to encode), so flatten it
            // the same way as JPEG. Only the watermarking path writes BMP; data hiding is PNG-only.
            BufferedImage source = "bmp".equals(imageType) ? flattenAlpha(image.getImage()) : image.getImage();
            BufferedImage out = tagWithProfile(source, image.getIccProfile());
            ImageWriter writer = ImageIO.getImageWritersByFormatName(imageType).next();
            try (ImageOutputStream imgOS = ImageIO.createImageOutputStream(os)) {
                writer.setOutput(imgOS);
                // Drop stale metadata when the image was re-tagged with a profile (the ColorModel now carries
                // the colour space); merging old metadata could fight the iCCP the writer derives.
                IIOMetadata md = out == image.getImage() ? image.getMetadata() : null;
                writer.write(null, new IIOImage(out, null, md), null);
            } catch (IOException e) {
                throw new OpenStegoException(e);
            } finally {
                writer.dispose();
            }
        }
    }

    private static void writeJpegImage(ImageHolder image, OutputStream os) throws OpenStegoException {
        try {
            JPEGImageWriteParam jpegParams = new JPEGImageWriteParam(null);
            jpegParams.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            jpegParams.setOptimizeHuffmanTables(true);
            // Quality precedence: explicit override (CLI --quality / GUI) > stored preference > default.
            Float qual = jpegQualityOverride;
            if (qual == null) {
                qual = UserPreferences.getFloat("image.writer.jpeg.quality");
            }
            if (qual == null) {
                qual = 0.75f;
            }
            jpegParams.setCompressionQuality(qual);

            // JPEG cannot carry an alpha channel; flatten any translucency over white instead of letting
            // ImageIO fail with "image cannot be encoded ..." (upstream issue #58). Then re-tag the captured
            // ICC profile (issue #62) so colour-managed viewers render the watermarked JPEG correctly.
            BufferedImage outImage = tagWithProfile(flattenAlpha(image.getImage()), image.getIccProfile());

            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
            try (ImageOutputStream imgOS = ImageIO.createImageOutputStream(os)) {
                writer.setOutput(imgOS);

                // We only copy over EXIF data from original file. When the source metadata was dropped
                // (e.g. after an orientation-normalizing rotate, so the stale orientation tag is not
                // re-attached), write with default metadata instead.
                IIOMetadata metadata = writer.getDefaultImageMetadata(new ImageTypeSpecifier(outImage), jpegParams);
                // Copying the EXIF marker only makes sense when the source was itself JPEG. A non-JPEG cover
                // (e.g. a PNG watermarked out to JPEG) carries metadata in a different native format that
                // cannot be merged into a JPEG metadata tree, so skip it and use the defaults.
                if (image.getMetadata() != null
                        && "javax_imageio_jpeg_image_1.0"
                                .equals(image.getMetadata().getNativeMetadataFormatName())) {
                    String metadataFormatName = image.getMetadata().getNativeMetadataFormatName();
                    Node mdRoot = image.getMetadata().getAsTree(metadataFormatName);
                    Node mdNode = mdRoot.getFirstChild();
                    while (mdNode != null) {
                        if ("markerSequence".equals(mdNode.getNodeName())) {
                            Node marker = mdNode.getFirstChild();
                            while (marker != null) {
                                Node next = marker.getNextSibling();
                                // Remove all markers other than EXIF (225)
                                if (marker.getAttributes().getNamedItem("MarkerTag") == null
                                        || !"225"
                                                .equals(marker.getAttributes()
                                                        .getNamedItem("MarkerTag")
                                                        .getNodeValue())) {
                                    mdNode.removeChild(marker);
                                }
                                marker = next;
                            }
                            break;
                        }
                        mdNode = mdNode.getNextSibling();
                    }
                    metadata.mergeTree(metadataFormatName, mdRoot);
                }

                writer.write(null, new IIOImage(outImage, null, metadata), jpegParams);
            } finally {
                writer.dispose();
            }
        } catch (IOException e) {
            throw new OpenStegoException(e);
        }
    }

    private static ImageHolder readImage(InputStream is) throws OpenStegoException {
        try (ImageInputStream imageIS = ImageIO.createImageInputStream(is)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageIS);
            if (!readers.hasNext()) {
                return null;
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(imageIS);
                BufferedImage image = reader.read(0);
                IIOMetadata metadata;
                try {
                    metadata = reader.getImageMetadata(0);
                } catch (IOException e) {
                    ImageWriter writer = ImageIO.getImageWriter(reader);
                    ImageWriteParam param = writer.getDefaultWriteParam();
                    metadata = writer.getDefaultImageMetadata(ImageTypeSpecifier.createFromRenderedImage(image), param);
                    writer.dispose();
                }
                ImageHolder holder = new ImageHolder(image, metadata);
                holder.setIccProfile(extractIccProfile(image));
                return holder;
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new OpenStegoException(e);
        }
    }
}
