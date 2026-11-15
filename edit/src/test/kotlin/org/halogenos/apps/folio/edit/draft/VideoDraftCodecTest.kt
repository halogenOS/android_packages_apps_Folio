// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.draft

import java.io.ByteArrayOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import org.halogenos.apps.folio.edit.document.EditScope
import org.halogenos.apps.folio.edit.document.ModuleStates
import org.halogenos.apps.folio.edit.document.VideoDocument
import org.halogenos.apps.folio.edit.output.CodecChoice
import org.halogenos.apps.folio.edit.output.OutputPreset
import org.halogenos.apps.folio.edit.output.ShortSide
import org.halogenos.apps.folio.edit.output.UpscaleFilter
import org.halogenos.apps.folio.edit.testing.LayerModule
import org.halogenos.apps.folio.edit.testing.Level
import org.halogenos.apps.folio.edit.testing.LevelModule
import org.halogenos.apps.folio.edit.testing.cutsOf
import org.halogenos.apps.folio.edit.testing.everySecond
import org.halogenos.apps.folio.edit.testing.seconds
import org.halogenos.apps.folio.edit.testing.source
import org.halogenos.apps.folio.edit.testing.sourceSpan
import org.halogenos.apps.folio.edit.testing.splitting
import org.halogenos.apps.folio.edit.testing.testModules
import org.halogenos.apps.folio.edit.testing.trimmed
import org.halogenos.apps.folio.edit.testing.videoFacts
import org.halogenos.apps.folio.edit.video.BitRate
import org.halogenos.apps.folio.edit.video.CutsMismatch
import org.halogenos.apps.folio.edit.video.FrameRate
import org.halogenos.apps.folio.edit.video.SourceFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private typealias Fields = MutableMap<String, JsonElement>

class VideoDraftCodecTest {
    private val source = videoFacts(everySecond(10), seconds(10))
    private val cuts = cutsOf(seconds(10)).splitting(seconds(3)).splitting(seconds(6))
    private val first = EditScope.Part(sourceSpan(0, seconds(3)))

    private fun read(text: String, from: SourceFacts = source) =
        VideoDraftCodec.read(text.byteInputStream(), from, testModules)

    private fun restored(text: String) = read(text) as DraftRead.Restored

    private fun rejection(text: String, from: SourceFacts = source) = (read(text, from) as DraftRead.Rejected).rejection

    private fun written(draft: VideoDraft): String =
        ByteArrayOutputStream().also { VideoDraftCodec.write(draft, source.identity, it) }.toString(Charsets.UTF_8)

    private fun draft(document: VideoDocument, undo: List<VideoDocument> = emptyList()) =
        VideoDraft(document, undo, sourcePosition = source(seconds(4)))

    private fun edited(): VideoDocument =
        VideoDocument(
            cuts,
            ModuleStates.EMPTY.with(LevelModule, EditScope.Whole, Level(9_000))
                .with(LevelModule, first, Level(1))
                .with(LayerModule, first, Level(2)),
        )

    private fun tampered(draft: VideoDraft, change: Fields.() -> Unit): String =
        JsonObject(Json.parseToJsonElement(written(draft)).jsonObject.toMutableMap().apply(change)).toString()

    private fun cutsTampered(change: Fields.() -> Unit): String =
        tampered(draft(edited())) { inside("document") { inside("cuts", change) } }

    private fun Fields.inside(key: String, change: Fields.() -> Unit) {
        this[key] = JsonObject(getValue(key).jsonObject.toMutableMap().apply(change))
    }

    private fun Fields.addModules(vararg entries: JsonElement) =
        inside("document") { this["modules"] = JsonArray(getValue("modules").jsonArray + entries) }

    private fun entry(module: String, scope: JsonElement, state: JsonElement) =
        buildJsonObject {
            put("module", module)
            put("scope", scope)
            put("state", state)
        }

    private val whole = JsonPrimitive("whole")

    private fun level(value: Number) = buildJsonObject { put("value", value) }

    private val syntax = DecodeFailure.Syntax::class

    private val invariant = DecodeFailure.Invariant::class

    private fun DropReason.kind(): Any = if (this is DropReason.Unreadable) failure::class else this

    private fun DraftRead.Restored.reasons(): List<Any> = dropped.map { it.reason.kind() }

    private fun DraftRead.Restored.parts(): List<Pair<DraftPart, Any>> = dropped.map { it.part to it.reason.kind() }

    @Test
    fun `a draft round trips modules history position and output exactly`() {
        val draft = draft(edited(), undo = listOf(VideoDocument(cuts)))
        val text = written(draft)
        assertEquals(DraftRead.Restored(draft), read(text))
        assertEquals(text, written(restored(text).draft))
    }

    @Test
    fun `every output choice round trips and an incomplete output is dropped`() {
        val output = OutputPreset.Custom(
            codec = CodecChoice.HEVC,
            shortSide = ShortSide(720),
            upscale = UpscaleFilter.SHARPER,
            videoBitrate = BitRate.ofKbps(4_000),
            fpsCap = FrameRate(30),
            audioBitrate = BitRate.ofKbps(128),
        )
        val draft = draft(VideoDocument(cuts)).copy(output = output)
        assertEquals(DraftRead.Restored(draft), read(written(draft)))
        val incomplete = restored(tampered(draft) { this["output"] = buildJsonObject { put("type", "custom") } })
        assertEquals(listOf(DraftPart.Output to syntax), incomplete.parts())
        assertEquals(OutputPreset.Original, incomplete.draft.output)
    }

    @Test
    fun `workspace choices round trip outside the history`() {
        val ui = VideoDraftUi(EditorView.REVIEW, selection = first.source)
        val draft = draft(edited(), undo = listOf(VideoDocument(cuts))).copy(ui = ui)
        val text = written(draft)
        val stored = restored(text)
        assertEquals(ui, stored.draft.ui)
        assertEquals(draft.undo, stored.draft.undo)
        assertEquals(text, written(stored.draft))
    }

    @Test
    fun `a selection that is no part is dropped and the view stays`() {
        val ui = VideoDraftUi(EditorView.REVIEW, selection = sourceSpan(seconds(1), seconds(2)))
        val result = restored(written(draft(edited()).copy(ui = ui)))
        assertEquals(listOf(DroppedPart(DraftPart.Selection, DropReason.NotAPart)), result.dropped)
        assertEquals(ui.copy(selection = null), result.draft.ui)
        assertEquals(edited(), result.draft.document)
    }

    @Test
    fun `an unknown view drops the workspace choices without losing the document`() {
        val result = restored(tampered(draft(edited())) { inside("ui") { this["view"] = JsonPrimitive("unknown") } })
        assertEquals(listOf(DraftPart.Workspace to syntax), result.parts())
        assertEquals(VideoDraftUi(), result.draft.ui)
        assertEquals(edited(), result.draft.document)
    }

    @Test
    fun `a position past the end of the source is dropped`() {
        val result = restored(tampered(draft(edited())) { this["position"] = JsonPrimitive(seconds(11)) })
        assertEquals(listOf(DroppedPart(DraftPart.Position, DropReason.OutsideSource)), result.dropped)
        assertEquals(source(0), result.draft.sourcePosition)
    }

    @Test
    fun `each missing part falls back to its default and is reported as missing`() {
        val parts = mapOf(
            "undo" to DraftPart.UndoHistory,
            "redo" to DraftPart.RedoHistory,
            "output" to DraftPart.Output,
            "position" to DraftPart.Position,
            "ui" to DraftPart.Workspace,
        )
        for ((key, part) in parts) {
            val result = restored(tampered(draft(edited(), undo = listOf(VideoDocument(cuts)))) { remove(key) })
            assertEquals(key, listOf(DroppedPart(part, DropReason.Missing)), result.dropped)
            assertEquals(edited(), result.draft.document)
        }
    }

    @Test
    fun `each unreadable module entry is dropped with its reason and the cuts are kept`() {
        val valid = entry("level", whole, level(9_000))
        val outsideParts = buildJsonArray {
            add(JsonPrimitive(seconds(2)))
            add(JsonPrimitive(seconds(3)))
        }
        val unreadable = mapOf(
            entry("unknown", whole, buildJsonObject {}) to DropReason.UnknownModule,
            entry("broken", whole, level(1)) to syntax,
            entry("level", outsideParts, level(1)) to DropReason.NotAPart,
            entry("level", whole, level(0.5)) to syntax,
            entry("level", whole, level(20_000)) to invariant,
            entry("level", whole, level(1)) to DropReason.Repeated,
            entry("level", whole, buildJsonObject {}) to syntax,
            JsonPrimitive("entry") to syntax,
        )
        for ((failing, reason) in unreadable) {
            val result = restored(tampered(draft(VideoDocument(cuts))) { addModules(valid, failing) })
            assertEquals(failing.toString(), listOf(reason), result.reasons())
            assertEquals(cuts, result.draft.document.cuts)
            assertEquals(Level(9_000), result.draft.document.modules[LevelModule, EditScope.Whole])
        }
    }

    @Test
    fun `a module entry in a scope its module does not offer is dropped`() {
        val firstPart = buildJsonArray {
            add(JsonPrimitive(0))
            add(JsonPrimitive(seconds(3)))
        }
        val text = tampered(draft(VideoDocument(cuts))) { addModules(entry("broken", firstPart, level(1))) }
        assertEquals(listOf(DropReason.ScopeNotOffered), restored(text).reasons())
    }

    @Test
    fun `an unknown key inside a module state or an entry drops the entry`() {
        val withExtraState = entry("level", whole, buildJsonObject { put("value", 1); put("extra", 2) })
        val withExtraField = JsonObject(entry("level", whole, level(1)) + ("schema" to JsonPrimitive(1)))
        for (failing in listOf(withExtraState, withExtraField)) {
            val result = restored(tampered(draft(VideoDocument(cuts))) { addModules(failing) })
            assertEquals(failing.toString(), listOf(syntax), result.reasons())
            assertNull(result.draft.document.modules[LevelModule, EditScope.Whole])
        }
    }

    @Test
    fun `an unknown key inside the committed document makes the draft malformed`() {
        val inCuts = cutsTampered { this["extra"] = JsonPrimitive(1) }
        val inDocument = tampered(draft(edited())) { inside("document") { this["extra"] = JsonPrimitive(1) } }
        assertTrue(rejection(inCuts) is DraftRejection.Malformed)
        assertTrue(rejection(inDocument) is DraftRejection.Malformed)
    }

    @Test
    fun `a part key of a trimmed out part is kept`() {
        val trimmed = VideoDocument(cuts.trimmed(seconds(4), seconds(10)), edited().modules)
        assertEquals(DraftRead.Restored(draft(trimmed)), read(written(draft(trimmed))))
    }

    @Test
    fun `an entry equal to what its absence means is dropped without counting as loss`() {
        val text = tampered(draft(VideoDocument(cuts))) { addModules(entry("level", whole, level(2_500))) }
        assertEquals(DraftRead.Restored(draft(VideoDocument(cuts))), read(text))
    }

    @Test
    fun `history entries whose cuts do not fit are dropped in order`() {
        val oldest = VideoDocument(cutsOf(seconds(10)))
        val newest = VideoDocument(cutsOf(seconds(10)).splitting(seconds(3)))
        val text = tampered(draft(VideoDocument(cuts), undo = listOf(oldest, oldest, newest))) {
            val undo = getValue("undo").jsonArray.toMutableList()
            val broken = undo[1].jsonObject.toMutableMap()
            broken.inside("cuts") { this["duration"] = JsonPrimitive(seconds(11)) }
            undo[1] = JsonObject(broken)
            this["undo"] = JsonArray(undo)
        }
        val result = restored(text)
        val mismatch = DropReason.CutsDoNotFit(CutsMismatch.OTHER_DURATION)
        assertEquals(listOf(DroppedPart(DraftPart.UndoEntry(1), mismatch)), result.dropped)
        assertEquals(listOf(oldest, newest), result.draft.undo)
    }

    @Test
    fun `malformed output falls back to the default and is reported as unreadable`() {
        val outputs = listOf(
            buildJsonObject { put("type", "unknown") },
            buildJsonObject {},
            JsonPrimitive("original"),
        )
        for (output in outputs) {
            val result = restored(tampered(draft(VideoDocument(cuts))) { this["output"] = output })
            assertEquals(listOf(DraftPart.Output to syntax), result.parts())
            assertEquals(OutputPreset.Original, result.draft.output)
        }
    }

    @Test
    fun `a draft that is no draft is rejected as malformed with its failure`() {
        fun failure(text: String) = (rejection(text) as DraftRejection.Malformed).failure::class
        for (bad in listOf("not json", "[]", cutsTampered { this["start"] = JsonPrimitive(0.5) })) {
            assertEquals(bad, syntax, failure(bad))
        }
        assertEquals(invariant, failure(cutsTampered { this["duration"] = JsonPrimitive(-1) }))
    }

    @Test
    fun `a draft of another version or source is rejected with the reason`() {
        val text = written(draft(edited()))
        val future = tampered(draft(edited())) { this["version"] = JsonPrimitive(2) }
        assertEquals(DraftRejection.UnknownVersion(2), rejection(future))
        val other = videoFacts(everySecond(10), seconds(10), identity = "other")
        assertEquals(DraftRejection.OtherSource, rejection(text, from = other))
    }

    @Test
    fun `committed cuts that do not fit the source reject the draft with the mismatch`() {
        val longer = cutsTampered { this["duration"] = JsonPrimitive(seconds(11)) }
        assertEquals(DraftRejection.CutsDoNotFit(CutsMismatch.OTHER_DURATION), rejection(longer))
        val between = cutsTampered { this["splits"] = buildJsonArray { add(JsonPrimitive(seconds(3) + 1)) } }
        assertEquals(DraftRejection.CutsDoNotFit(CutsMismatch.CUT_BETWEEN_FRAMES), rejection(between))
    }
}
