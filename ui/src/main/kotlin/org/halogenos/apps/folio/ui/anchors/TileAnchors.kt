// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.ui.anchors

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import org.halogenos.apps.folio.core.media.MediaKey
import org.halogenos.apps.folio.core.viewer.PhotoSource
import org.halogenos.apps.folio.core.viewer.Point
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry.toPlaneRect
import org.halogenos.apps.folio.ui.extensions.androidx.compose.ui.geometry.toPoint

val LocalTileAnchors = staticCompositionLocalOf<TileAnchors?> { null }

data class TileFrame(val source: PhotoSource, val windowOrigin: Point, val background: Color, val image: ImageBitmap)

@Stable
class TileAnchors {
    private val tiles = mutableMapOf<MediaKey, AnchoredTile>()

    var hidden by mutableStateOf<MediaKey?>(null)

    fun frameOf(key: MediaKey): TileFrame? = tiles[key]?.frame()

    internal fun place(key: MediaKey, tile: AnchoredTile) {
        tiles[key] = tile
    }

    internal fun remove(key: MediaKey, tile: AnchoredTile) {
        if (tiles[key] === tile) tiles.remove(key)
    }
}

internal fun interface AnchoredTile {
    fun frame(): TileFrame?
}

fun Modifier.tileAnchor(key: MediaKey, corner: Dp, background: Color): Modifier =
    this then TileAnchorElement(key, corner, background)

private data class TileAnchorElement(val key: MediaKey, val corner: Dp, val background: Color) :
    ModifierNodeElement<TileAnchorNode>() {
    override fun create() = TileAnchorNode(key, corner, background)

    override fun update(node: TileAnchorNode) = node.update(key, corner, background)
}

private object TileAnchorKey

private class TileAnchorNode(private var key: MediaKey, private var corner: Dp, private var background: Color) :
    Modifier.Node(),
    GlobalPositionAwareModifierNode,
    DrawModifierNode,
    CompositionLocalConsumerModifierNode,
    ObserverModifierNode,
    TraversableNode,
    AnchoredTile {
    private var anchors: TileAnchors? = null
    private var coordinates: LayoutCoordinates? = null

    var image: ImageBitmap? = null

    override val traverseKey: Any get() = TileAnchorKey

    override fun onAttach() = followAnchors()

    override fun onObservedReadsChanged() = followAnchors()

    private fun followAnchors() = observeReads {
        val current = currentValueOf(LocalTileAnchors)
        if (current !== anchors) {
            anchors?.remove(key, this)
            anchors = current?.also { it.place(key, this) }
        }
    }

    override fun onDetach() {
        anchors?.remove(key, this)
        anchors = null
        coordinates = null
    }

    fun update(key: MediaKey, corner: Dp, background: Color) {
        anchors?.remove(this.key, this)
        this.key = key
        this.corner = corner
        this.background = background
        anchors?.place(key, this)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    override fun ContentDrawScope.draw() {
        if (anchors?.hidden != key) drawContent()
    }

    override fun frame(): TileFrame? {
        val drawn = image ?: return null
        val layout = coordinates?.takeIf { it.isAttached } ?: return null
        val tile = Rect(layout.positionInWindow(), layout.size.toSize())
        val visible = layout.boundsInWindow()
        if (tile.isEmpty || visible.isEmpty) return null
        val radius = with(requireDensity()) { corner.toPx() }
        val origin = layout.findRootCoordinates().positionInWindow().toPoint()
        val source = PhotoSource(tile.toPlaneRect(), visible.toPlaneRect(), radius)
        return TileFrame(source, origin, background, drawn)
    }
}

fun Modifier.tileImage(image: ImageBitmap): Modifier = this then TileImageElement(image)

private data class TileImageElement(val image: ImageBitmap) : ModifierNodeElement<TileImageNode>() {
    override fun create() = TileImageNode(image)

    override fun update(node: TileImageNode) = node.show(image)
}

private class TileImageNode(private var image: ImageBitmap) : Modifier.Node() {
    private val anchor: TileAnchorNode? get() = findNearestAncestor(TileAnchorKey) as? TileAnchorNode

    override fun onAttach() {
        anchor?.image = image
    }

    override fun onDetach() {
        anchor?.takeIf { it.image === image }?.image = null
    }

    fun show(image: ImageBitmap) {
        this.image = image
        if (isAttached) anchor?.image = image
    }
}
