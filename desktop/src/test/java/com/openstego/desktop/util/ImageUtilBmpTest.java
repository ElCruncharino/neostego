/*
 * Steganography utility to hide messages into cover files
 * Copyright (c) 2026 Nick Haghiri
 */

package com.openstego.desktop.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

public class ImageUtilBmpTest {

    /** Regression: a 32-bit ARGB image used to fail to encode as BMP ("compression type BI_RGB and 32 bits"). */
    @Test
    public void testArgbImageWritesAsBmp() throws Exception {
        BufferedImage argb = new BufferedImage(16, 8, BufferedImage.TYPE_INT_ARGB);
        argb.setRGB(3, 2, 0x80FF0000); // translucent red, so flattening has something to composite

        byte[] bmp = ImageUtil.imageToByteArray(new ImageHolder(argb, null), "watermarked.bmp", List.of("bmp"));

        BufferedImage back = ImageIO.read(new ByteArrayInputStream(bmp));
        assertNotNull(back, "BMP output must decode");
        assertEquals(16, back.getWidth());
        assertEquals(8, back.getHeight());
    }
}
