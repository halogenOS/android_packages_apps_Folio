// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.decode

import org.halogenos.apps.folio.core.media.PixelSize
import org.halogenos.apps.folio.edit.video.ColorDescription
import org.halogenos.apps.folio.edit.video.ColorRange
import org.halogenos.apps.folio.edit.video.ColorStandard
import org.halogenos.apps.folio.edit.video.ColorTransfer
import org.halogenos.apps.folio.edit.video.DecodedLayout
import org.halogenos.apps.folio.edit.video.Rotation
import org.halogenos.apps.folio.edit.video.TrackFormat
import org.halogenos.apps.folio.edit.video.VideoCodec
import org.halogenos.apps.folio.media.codec.ColorReport
import org.halogenos.apps.folio.media.codec.ReportedColor
import org.halogenos.apps.folio.media.codec.completedBy
import org.halogenos.apps.folio.media.codec.orIfUnstated
import org.halogenos.apps.folio.media.codec.report
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContentDifferenceTest {
    private val container = ColorDescription(ColorStandard.BT2020, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO)

    @Test
    fun aDecoderStatingTheContainerColorKeepsTheContent() {
        assertNull(container.differenceToDecoded(container.report))
    }

    @Test
    fun aDecoderOmittingAComponentTheContainerStatesChangesTheContent() {
        val omissions = listOf(
            stated.copy(standard = ColorReport.Unstated) to ContentDifference.COLOR_STANDARD,
            stated.copy(range = ColorReport.Unstated) to ContentDifference.COLOR_RANGE,
            stated.copy(transfer = ColorReport.Unstated) to ContentDifference.COLOR_TRANSFER,
        )

        omissions.forEach { (decoded, difference) ->
            assertEquals("$decoded", difference, container.differenceToDecoded(decoded))
        }
    }

    @Test
    fun aDecoderStatingAnUnrecognizedComponentChangesTheContent() {
        val unrecognized = listOf(
            stated.copy(standard = ColorReport.Unrecognized) to ContentDifference.COLOR_STANDARD,
            stated.copy(range = ColorReport.Unrecognized) to ContentDifference.COLOR_RANGE,
            stated.copy(transfer = ColorReport.Unrecognized) to ContentDifference.COLOR_TRANSFER,
        )

        unrecognized.forEach { (decoded, difference) ->
            assertEquals("$decoded", difference, container.differenceToDecoded(decoded))
        }
    }

    @Test
    fun aDecoderStatingAnotherComponentChangesTheContent() {
        val changes = listOf(
            stated.copy(standard = ColorReport.Stated(ColorStandard.BT709)) to ContentDifference.COLOR_STANDARD,
            stated.copy(range = ColorReport.Stated(ColorRange.FULL)) to ContentDifference.COLOR_RANGE,
            stated.copy(transfer = ColorReport.Stated(ColorTransfer.HLG)) to ContentDifference.COLOR_TRANSFER,
        )

        changes.forEach { (decoded, difference) ->
            assertEquals("$decoded", difference, container.differenceToDecoded(decoded))
        }
    }

    @Test
    fun aDecoderStatesTheColorOfAContainerWithoutOne() {
        val reports = listOf(container.report, unstated, unstated.copy(standard = ColorReport.Unrecognized))

        reports.forEach { decoded -> assertNull("$decoded", ColorDescription().differenceToDecoded(decoded)) }
    }

    @Test
    fun aRenderedBufferStatementOutranksTheFormatStatement() {
        val format = stated.copy(standard = ColorReport.Unrecognized)

        assertNull(container.differenceToDecoded(stated orIfUnstated format))
    }

    @Test
    fun anUnrecognizedBufferStatementIsNotReplacedByTheFormatStatement() {
        val buffer = stated.copy(standard = ColorReport.Unrecognized)

        assertEquals(ContentDifference.COLOR_STANDARD, container.differenceToDecoded(buffer orIfUnstated stated))
    }

    @Test
    fun anUnstatedBufferTakesTheFormatStatement() {
        val bt709 = ColorDescription(ColorStandard.BT709, ColorRange.LIMITED, ColorTransfer.SDR_VIDEO)
        val formatUnrecognized = stated.copy(standard = ColorReport.Unrecognized)

        assertNull(bt709.differenceToDecoded(unstated orIfUnstated bt709.report))
        assertEquals(
            ContentDifference.COLOR_STANDARD,
            container.differenceToDecoded(unstated orIfUnstated formatUnrecognized),
        )
    }

    @Test
    fun theContentKeepsEveryStatedComponentAndTakesTheDecoderStatementForTheRest() {
        val decoded = ReportedColor(
            ColorReport.Stated(ColorStandard.BT709),
            ColorReport.Stated(ColorRange.FULL),
            ColorReport.Stated(ColorTransfer.HLG),
        )
        val withoutRange = container.copy(range = ColorRange.UNSPECIFIED)

        assertEquals(container, container completedBy decoded)
        assertEquals(container.copy(range = ColorRange.FULL), withoutRange completedBy decoded)
    }

    @Test
    fun anUnrecognizedDecoderStatementLeavesAnUnstatedComponentUnspecified() {
        val withoutStandard = container.copy(standard = ColorStandard.UNSPECIFIED)

        assertEquals(withoutStandard, withoutStandard completedBy stated.copy(standard = ColorReport.Unrecognized))
    }

    @Test
    fun aResultThatStatesNoColorDiffersFromStatedContent() {
        val stated = video(ColorDescription(standard = ColorStandard.BT709))

        assertEquals(ContentDifference.COLOR_STANDARD, stated.differenceTo(video(ColorDescription())))
    }

    @Test
    fun aResultOfAnotherSizeDiffersWhateverTheColor() {
        assertEquals(ContentDifference.SIZE, video(ColorDescription()).differenceTo(video(ColorDescription(), UHD)))
    }

    private val stated: ReportedColor get() = container.report

    private val unstated = ReportedColor(ColorReport.Unstated, ColorReport.Unstated, ColorReport.Unstated)

    private fun video(color: ColorDescription, size: PixelSize = PixelSize(1920, 1080)) = TrackFormat.Video(
        VideoCodec.AVC,
        duration = null,
        bitRate = null,
        size = size,
        rotation = Rotation.DEGREES_0,
        layout = DecodedLayout.SDR_EIGHT_BIT_420,
        color = color,
    )

    private companion object {
        val UHD = PixelSize(3840, 2160)
    }
}
