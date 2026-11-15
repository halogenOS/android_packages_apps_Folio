// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.media.encode

import org.junit.Assert.assertEquals
import org.junit.Test

class EncoderOrderTest {
    private data class Encoder(val name: String, val hardware: Boolean)

    private val softwareAvc = Encoder("c2.android.avc.encoder", hardware = false)
    private val vendorAvc = Encoder("c2.vendor.avc.encoder", hardware = true)
    private val softwareHevc = Encoder("c2.android.hevc.encoder", hardware = false)
    private val vendorHevc = Encoder("c2.vendor.hevc.encoder", hardware = true)

    @Test
    fun hardwareEncodersMoveAheadAndBothGroupsKeepThePlatformOrder() {
        assertEquals(
            listOf(vendorAvc, vendorHevc, softwareAvc, softwareHevc),
            listOf(softwareAvc, vendorAvc, softwareHevc, vendorHevc).hardwareFirst(Encoder::hardware),
        )
        assertEquals(
            listOf(vendorHevc, vendorAvc, softwareHevc, softwareAvc),
            listOf(softwareHevc, vendorHevc, softwareAvc, vendorAvc).hardwareFirst(Encoder::hardware),
        )
    }

    @Test
    fun listsOfOneKindKeepTheirOrder() {
        for (encoders in listOf(listOf(softwareHevc, softwareAvc), listOf(vendorHevc, vendorAvc), emptyList())) {
            assertEquals(encoders, encoders.hardwareFirst(Encoder::hardware))
        }
    }
}
