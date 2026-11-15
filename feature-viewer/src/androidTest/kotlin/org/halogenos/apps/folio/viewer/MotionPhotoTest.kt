// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.viewer

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlinx.coroutines.runBlocking
import org.halogenos.apps.folio.core.media.MediaItem
import org.halogenos.apps.folio.store.motion.MotionClips
import org.halogenos.apps.folio.store.reads.MediaRead
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val JPEG_QUALITY = 90

class MotionPhotoTest {
    private val still = File(targetContext.cacheDir, "motion-fixture.jpg")
    private val folder = File(targetContext.cacheDir, "motion-test")
    private val clips = MotionClips(
        open = { ParcelFileDescriptor.open(still, ParcelFileDescriptor.MODE_READ_ONLY) },
        folder = folder,
        cacheQuotaBytes = { Long.MAX_VALUE },
    )

    @Before
    fun emptyClipFolder() {
        folder.deleteRecursively()
    }

    @Test
    fun aClipAtALegacyOffsetIsExtractedFromAPhoto() = verifyExtraction { video ->
        """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description xmlns:GCamera="http://ns.google.com/photos/1.0/camera/"
                  GCamera:MicroVideo="1" GCamera:MicroVideoOffset="${video.size}"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
    }

    @Test
    fun aClipInAContainerDirectoryIsExtractedFromAPhoto() = verifyExtraction { video ->
        """
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#">
                <rdf:Description rdf:about=""
                  xmlns:Container="http://ns.google.com/photos/1.0/container/"
                  xmlns:Item="http://ns.google.com/photos/1.0/container/item/">
                  <Container:Directory>
                    <rdf:Seq>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary" Item:Length="0"/>
                      </rdf:li>
                      <rdf:li rdf:parseType="Resource">
                        <Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto" Item:Length="${video.size}"/>
                      </rdf:li>
                    </rdf:Seq>
                  </Container:Directory>
                </rdf:Description>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent()
    }

    @Test
    fun aPhotoWithoutXmpHasNoClip() = runBlocking {
        withPhoto(xmp = null, appended = ByteArray(0)) { item ->
            assertEquals(MediaRead.Missing, clips.layoutOf(item))
            assertEquals(MediaRead.Missing, clips.clipOf(item))
        }
    }

    private fun verifyExtraction(xmp: (ByteArray) -> String) = runBlocking {
        val video = playbackClip(frames = 10).run { readBytes().also { delete() } }
        withPhoto(xmp(video), appended = video) { item ->
            assertTrue(clips.layoutOf(item) is MediaRead.Read)
            val clip = (clips.clipOf(item) as MediaRead.Read).value
            assertArrayEquals(video, clip.readBytes())
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(clip.path)
                val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                assertTrue(requireNotNull(duration).toLong() > 0)
            }
            assertEquals("A second read reuses the extracted clip", MediaRead.Read(clip), clips.clipOf(item))
        }
    }

    private suspend fun withPhoto(xmp: String?, appended: ByteArray, block: suspend (MediaItem) -> Unit) {
        val bitmap = solid(320, 240, 0xff4080c0.toInt())
        still.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        xmp?.let { text ->
            ExifInterface(still).apply {
                setAttribute(ExifInterface.TAG_XMP, text)
                saveAttributes()
            }
        }
        still.appendBytes(appended)
        try {
            block(testPhoto(0, still.name))
        } finally {
            still.delete()
        }
    }
}
