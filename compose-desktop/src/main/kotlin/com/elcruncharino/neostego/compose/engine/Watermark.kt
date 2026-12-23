/*
 * Digital-watermarking bridge to :core (DWTSVD / DWTDugad plugins): generate a signature from a key,
 * embed it into a cover, and verify a watermarked file against a signature. Mirrors the Swing
 * OpenStegoUI watermarking flows.
 */
package com.elcruncharino.neostego.compose.engine

import com.openstego.desktop.OpenStego
import com.openstego.desktop.OpenStegoErrors
import com.openstego.desktop.OpenStegoException
import com.openstego.desktop.util.CommonUtil
import com.openstego.desktop.util.InputCheck
import com.openstego.desktop.util.PluginManager
import java.io.File

/** The watermarking algorithms (DWTSVD robust, DWTDugad) with descriptions and cover/output formats. */
fun watermarkingAlgorithms(): List<AlgoInfo> = PluginManager.getWatermarkingPlugins().map { p ->
    runCatching { p.resetConfig() }
    AlgoInfo(
        name = p.name,
        description = p.description,
        coverExtensions = runCatching { p.readableFileExtensions }.getOrDefault(emptyList()),
        stegoExtensions = runCatching { p.writableFileExtensions }.getOrDefault(emptyList()),
        optionsKind = OptionsKind.NONE,
    )
}

/** Generate a signature from [key] and write it to [outputSigFile]. Returns the written path. */
fun generateSignature(algorithm: String, key: String, outputSigFile: String): String {
    InputCheck.require(key.isNotBlank(), OpenStegoErrors.INPUT_ENTER_KEY)
    InputCheck.require(outputSigFile.isNotBlank(), OpenStegoErrors.INPUT_CHOOSE_SIGNATURE_OUTPUT)
    val plugin = PluginManager.getPluginByName(algorithm) ?: throw OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.INPUT_UNKNOWN_ALGORITHM, algorithm)
    plugin.resetConfig()
    val config = plugin.config
    config.setPassword(key)
    val sig = OpenStego(plugin, config).generateSignature()
    CommonUtil.writeFile(sig, outputSigFile)
    return outputSigFile
}

/** Embed [sigFile] into [coverFile], writing the watermarked file to [outputFile]. */
fun embedWatermark(algorithm: String, sigFile: String, coverFile: String, outputFile: String): String {
    InputCheck.require(sigFile.isNotBlank(), OpenStegoErrors.INPUT_CHOOSE_SIGNATURE_FILE)
    InputCheck.require(coverFile.isNotBlank(), OpenStegoErrors.INPUT_CHOOSE_COVER_FILE)
    InputCheck.require(outputFile.isNotBlank(), OpenStegoErrors.INPUT_CHOOSE_WATERMARKED_OUTPUT)
    val plugin = PluginManager.getPluginByName(algorithm) ?: throw OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.INPUT_UNKNOWN_ALGORITHM, algorithm)
    plugin.resetConfig()
    val data = OpenStego(plugin, plugin.config).embedMark(File(sigFile), File(coverFile), outputFile)
    CommonUtil.writeFile(data, outputFile)
    return outputFile
}

enum class VerdictLevel { PRESENT, WEAK, ABSENT }

class Verdict(val correlation: Double, val level: VerdictLevel)

/** Check [watermarkedFile] against [sigFile]; the correlation is bucketed by the plugin's thresholds. */
fun verifyWatermark(algorithm: String, watermarkedFile: String, sigFile: String): Verdict {
    InputCheck.require(watermarkedFile.isNotBlank(), OpenStegoErrors.INPUT_CHOOSE_WATERMARKED_FILE)
    InputCheck.require(sigFile.isNotBlank(), OpenStegoErrors.INPUT_CHOOSE_ORIGINAL_SIGNATURE)
    val plugin = PluginManager.getPluginByName(algorithm) ?: throw OpenStegoException(null, OpenStego.NAMESPACE, OpenStegoErrors.INPUT_UNKNOWN_ALGORITHM, algorithm)
    plugin.resetConfig()
    val openStego = OpenStego(plugin, plugin.config)
    val correlation = openStego.checkMark(File(watermarkedFile), File(sigFile))
    val level = when {
        correlation > plugin.highWatermarkLevel -> VerdictLevel.PRESENT
        correlation > plugin.lowWatermarkLevel -> VerdictLevel.WEAK
        else -> VerdictLevel.ABSENT
    }
    return Verdict(correlation, level)
}
