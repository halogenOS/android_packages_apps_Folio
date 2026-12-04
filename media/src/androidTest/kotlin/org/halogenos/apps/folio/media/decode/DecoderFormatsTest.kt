// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import android.hardware.DataSpace
import android.media.MediaFormat
import org.halogenos.apps.folio.media.codec.ReportedColor
import org.halogenos.apps.folio.media.codec.colorRenderedIn
import org.halogenos.apps.folio.media.codec.reportedColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class DecoderFormatsTest {
    private val container = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
        setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT2020)
        setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
        setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
    }

    private val nonSdkStandard = decoded(MediaFormat.KEY_COLOR_STANDARD to NON_SDK_STANDARD)

    private val bt2020SdrLimited =
        DataSpace.pack(DataSpace.STANDARD_BT2020, DataSpace.TRANSFER_SMPTE_170M, DataSpace.RANGE_LIMITED)

    @Test
    fun aRenderedBufferStatingTheContainerColorKeepsTheContentWhateverTheFormatStates() {
        val color = nonSdkStandard.colorRenderedIn(bt2020SdrLimited)

        container.checkDecodedContent(nonSdkStandard, color)
        val content = container.withDecodedContent(nonSdkStandard, color)

        assertEquals(MediaFormat.COLOR_STANDARD_BT2020, content.getInteger(MediaFormat.KEY_COLOR_STANDARD))
        assertEquals(MediaFormat.COLOR_RANGE_LIMITED, content.getInteger(MediaFormat.KEY_COLOR_RANGE))
        assertEquals(MediaFormat.COLOR_TRANSFER_SDR_VIDEO, content.getInteger(MediaFormat.KEY_COLOR_TRANSFER))
    }

    @Test
    fun aRenderedBufferStatingAnotherOrUnmappedColorChangesTheContent() {
        val changes = listOf(
            rendered(standard = DataSpace.STANDARD_BT2020_CONSTANT_LUMINANCE) to ContentDifference.COLOR_STANDARD,
            rendered(standard = DataSpace.STANDARD_BT709) to ContentDifference.COLOR_STANDARD,
            rendered(transfer = DataSpace.TRANSFER_GAMMA2_2) to ContentDifference.COLOR_TRANSFER,
            rendered(transfer = DataSpace.TRANSFER_HLG) to ContentDifference.COLOR_TRANSFER,
            rendered(range = DataSpace.RANGE_FULL) to ContentDifference.COLOR_RANGE,
        )

        changes.forEach { (dataSpace, difference) ->
            assertEquals("$dataSpace", difference, differenceOf(container, container.colorRenderedIn(dataSpace)))
        }
    }

    @Test
    fun anUnknownDataSpaceFallsBackToTheFormatStatement() {
        val bt709Container = MediaFormat(container).apply {
            setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
        }

        bt709Container.checkDecodedContent(bt709Container, bt709Container.colorRenderedIn(DataSpace.DATASPACE_UNKNOWN))
        assertEquals(
            ContentDifference.COLOR_STANDARD,
            differenceOf(container, nonSdkStandard.colorRenderedIn(DataSpace.DATASPACE_UNKNOWN)),
        )
    }

    @Test
    fun readPlanesWithAStandardOutsideTheSdkChangeTheContent() {
        assertEquals(ContentDifference.COLOR_STANDARD, differenceOf(container, nonSdkStandard.reportedColor))
    }

    @Test
    fun readPlanesOmittingAStatedComponentChangeTheContent() {
        val omitted = MediaFormat(container).apply { removeKey(MediaFormat.KEY_COLOR_RANGE) }

        assertEquals(ContentDifference.COLOR_RANGE, differenceOf(container, omitted.reportedColor))
    }

    @Test
    fun anUnspecifiedContainerStandardTakesThePublicStandardTheDecoderStates() {
        val unstated = MediaFormat(container).apply { removeKey(MediaFormat.KEY_COLOR_STANDARD) }
        val decoded = decoded(MediaFormat.KEY_COLOR_STANDARD to MediaFormat.COLOR_STANDARD_BT709)

        unstated.checkDecodedContent(decoded, decoded.reportedColor)

        assertEquals(
            MediaFormat.COLOR_STANDARD_BT709,
            unstated.withDecodedContent(decoded, decoded.reportedColor).getInteger(MediaFormat.KEY_COLOR_STANDARD),
        )
    }

    @Test
    fun aStandardOutsideTheSdkNeverReachesTheContent() {
        val nonSdkContainer = MediaFormat(container).apply {
            setInteger(MediaFormat.KEY_COLOR_STANDARD, NON_SDK_STANDARD)
        }

        val content = nonSdkContainer.withDecodedContent(nonSdkStandard, nonSdkStandard.reportedColor)

        assertFalse(content.containsKey(MediaFormat.KEY_COLOR_STANDARD))
    }

    @Test
    fun aComponentNeitherSideStatesStaysOutOfTheContent() {
        val unstated = MediaFormat(container).apply { removeKey(MediaFormat.KEY_COLOR_RANGE) }

        val content = unstated.withDecodedContent(unstated, unstated.colorRenderedIn(DataSpace.DATASPACE_UNKNOWN))

        assertFalse(content.containsKey(MediaFormat.KEY_COLOR_RANGE))
    }

    private fun differenceOf(expected: MediaFormat, color: ReportedColor): ContentDifference =
        assertThrows(DecodedContentChanged::class.java) { expected.checkDecodedContent(expected, color) }.difference

    private fun rendered(
        standard: Int = DataSpace.STANDARD_BT2020,
        transfer: Int = DataSpace.TRANSFER_SMPTE_170M,
        range: Int = DataSpace.RANGE_LIMITED,
    ): Int = DataSpace.pack(standard, transfer, range)

    private fun decoded(code: Pair<String, Int>) = MediaFormat(container).apply { setInteger(code.first, code.second) }

    private companion object {
        const val WIDTH = 3840
        const val HEIGHT = 2160
        const val NON_SDK_STANDARD = 91
    }
}
