/*
 * Steganography utility to hide messages into cover files
 * Copyright (c) 2026 Nick Haghiri
 */

package com.elcruncharino.neostego.compose.ui

import androidx.compose.runtime.Composable
import openstego.compose_desktop.generated.resources.Res
import openstego.compose_desktop.generated.resources.filter_cover_files
import openstego.compose_desktop.generated.resources.filter_files
import openstego.compose_desktop.generated.resources.filter_image_files
import openstego.compose_desktop.generated.resources.filter_signature
import openstego.compose_desktop.generated.resources.filter_stego_files
import openstego.compose_desktop.generated.resources.filter_stego_parts
import openstego.compose_desktop.generated.resources.filter_watermarked
import org.jetbrains.compose.resources.stringResource

/** Translated file-picker filter names. Read once per screen, since pickers open from click handlers. */
data class FilterLabels(
    val files: String,
    val coverFiles: String,
    val stegoFiles: String,
    val stegoParts: String,
    val signature: String,
    val watermarked: String,
    val imageFiles: String,
)

@Composable
fun rememberFilterLabels(): FilterLabels = FilterLabels(
    files = stringResource(Res.string.filter_files),
    coverFiles = stringResource(Res.string.filter_cover_files),
    stegoFiles = stringResource(Res.string.filter_stego_files),
    stegoParts = stringResource(Res.string.filter_stego_parts),
    signature = stringResource(Res.string.filter_signature),
    watermarked = stringResource(Res.string.filter_watermarked),
    imageFiles = stringResource(Res.string.filter_image_files),
)
