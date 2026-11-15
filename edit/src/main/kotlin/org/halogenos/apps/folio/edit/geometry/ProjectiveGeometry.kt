// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.edit.geometry

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import org.halogenos.apps.folio.edit.FIXED_POINT_UNIT
import org.halogenos.apps.folio.edit.video.Rotation

data class ProjectivePoint(val x: Double, val y: Double)

data class ProjectiveMatrix(val values: List<Double>) {
    init {
        require(values.size == SIZE * SIZE) { "A projective matrix has nine entries" }
    }

    private operator fun get(row: Int, column: Int): Double = values[row * SIZE + column]

    operator fun times(other: ProjectiveMatrix): ProjectiveMatrix =
        ProjectiveMatrix(
            List(SIZE * SIZE) { index -> (0 until SIZE).sumOf { this[index / SIZE, it] * other[it, index % SIZE] } },
        )

    fun map(point: ProjectivePoint): ProjectivePoint {
        val w = this[2, 0] * point.x + this[2, 1] * point.y + this[2, 2]
        require(abs(w) > EPSILON) { "The point maps to infinity" }
        return ProjectivePoint(
            (this[0, 0] * point.x + this[0, 1] * point.y + this[0, 2]) / w,
            (this[1, 0] * point.x + this[1, 1] * point.y + this[1, 2]) / w,
        )
    }

    fun inverse(): ProjectiveMatrix {
        val (a, b, c, d, e) = values
        val f = values[5]
        val g = values[6]
        val h = values[7]
        val i = values[8]
        val determinant = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        require(abs(determinant) > EPSILON) { "The matrix has no inverse" }
        val adjugate = listOf(
            e * i - f * h, c * h - b * i, b * f - c * e,
            f * g - d * i, a * i - c * g, c * d - a * f,
            d * h - e * g, b * g - a * h, a * e - b * d,
        )
        return ProjectiveMatrix(adjugate.map { it / determinant })
    }

    companion object {
        private const val SIZE = 3
        private const val EPSILON = 1e-12
        private const val UNKNOWNS = 8

        val IDENTITY = ProjectiveMatrix(listOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0))

        fun translation(x: Double, y: Double) = ProjectiveMatrix(listOf(1.0, 0.0, x, 0.0, 1.0, y, 0.0, 0.0, 1.0))

        fun scale(x: Double, y: Double, centreX: Double = 0.0, centreY: Double = 0.0): ProjectiveMatrix =
            around(centreX, centreY, ProjectiveMatrix(listOf(x, 0.0, 0.0, 0.0, y, 0.0, 0.0, 0.0, 1.0)))

        fun rotation(degrees: Double, centreX: Double = 0.0, centreY: Double = 0.0): ProjectiveMatrix {
            val radians = Math.toRadians(degrees)
            val cosine = cos(radians)
            val sine = sin(radians)
            val turn = ProjectiveMatrix(listOf(cosine, -sine, 0.0, sine, cosine, 0.0, 0.0, 0.0, 1.0))
            return around(centreX, centreY, turn)
        }

        fun between(source: List<ProjectivePoint>, output: List<ProjectivePoint>): ProjectiveMatrix {
            require(source.size == CORNERS && output.size == CORNERS) { "A homography maps four corners" }
            val rows = source.zip(output).flatMap { (from, to) ->
                listOf(
                    doubleArrayOf(from.x, from.y, 1.0, 0.0, 0.0, 0.0, -from.x * to.x, -from.y * to.x, to.x),
                    doubleArrayOf(0.0, 0.0, 0.0, from.x, from.y, 1.0, -from.x * to.y, -from.y * to.y, to.y),
                )
            }.toMutableList()
            for (column in 0 until UNKNOWNS) {
                val pivot = (column until UNKNOWNS).maxBy { abs(rows[it][column]) }
                require(abs(rows[pivot][column]) > EPSILON) { "The corners are degenerate" }
                rows[column] = rows[pivot].also { rows[pivot] = rows[column] }
                val divisor = rows[column][column]
                for (entry in column..UNKNOWNS) rows[column][entry] /= divisor
                for (row in 0 until UNKNOWNS) {
                    if (row == column) continue
                    val factor = rows[row][column]
                    for (entry in column..UNKNOWNS) rows[row][entry] -= factor * rows[column][entry]
                }
            }
            return ProjectiveMatrix(rows.map { it[UNKNOWNS] } + 1.0)
        }

        private fun around(centreX: Double, centreY: Double, matrix: ProjectiveMatrix): ProjectiveMatrix =
            translation(centreX, centreY) * matrix * translation(-centreX, -centreY)

        private const val CORNERS = 4
    }
}

data class GeometryRecipe(
    val rotation: Rotation = Rotation.DEGREES_0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val perspectiveHorizontal: Double = 0.0,
    val perspectiveVertical: Double = 0.0,
    val straightenDegrees: Double = 0.0,
    val crop: CropRegion = CropRegion.FULL,
)

data class GeometryTransform(
    val sourceToOutput: ProjectiveMatrix,
    val outputToSource: ProjectiveMatrix,
    val width: Int,
    val height: Int,
)

object ProjectiveGeometry {
    private const val PERSPECTIVE_REACH = 0.4

    fun create(width: Int, height: Int, recipe: GeometryRecipe): GeometryTransform {
        var matrix = ProjectiveMatrix.rotation(recipe.rotation.degrees.toDouble())
        val bounds = corners(width.toDouble(), height.toDouble()).map(matrix::map)
        val left = bounds.minOf { it.x }
        val top = bounds.minOf { it.y }
        val turnedWidth = (bounds.maxOf { it.x } - left).roundToInt().coerceAtLeast(1)
        val turnedHeight = (bounds.maxOf { it.y } - top).roundToInt().coerceAtLeast(1)
        val centreX = turnedWidth / 2.0
        val centreY = turnedHeight / 2.0
        matrix = ProjectiveMatrix.translation(-left, -top) * matrix
        matrix = ProjectiveMatrix.scale(
            if (recipe.flipHorizontal) -1.0 else 1.0,
            if (recipe.flipVertical) -1.0 else 1.0,
            centreX,
            centreY,
        ) * matrix
        perspective(recipe, turnedWidth, turnedHeight)?.let { matrix = it * matrix }
        if (recipe.straightenDegrees != 0.0) {
            val radians = Math.toRadians(recipe.straightenDegrees)
            val cosine = abs(cos(radians))
            val sine = abs(sin(radians))
            val scale = max(
                cosine + turnedHeight.toDouble() / turnedWidth * sine,
                cosine + turnedWidth.toDouble() / turnedHeight * sine,
            )
            matrix = ProjectiveMatrix.scale(scale, scale, centreX, centreY) * matrix
            matrix = ProjectiveMatrix.rotation(recipe.straightenDegrees, centreX, centreY) * matrix
        }
        fun scaled(fixed: Int, side: Int) = (fixed.toDouble() / FIXED_POINT_UNIT * side).roundToInt()
        val x = scaled(recipe.crop.left, turnedWidth).coerceIn(0, turnedWidth - 1)
        val y = scaled(recipe.crop.top, turnedHeight).coerceIn(0, turnedHeight - 1)
        val right = scaled(recipe.crop.right, turnedWidth).coerceIn(x + 1, turnedWidth)
        val bottom = scaled(recipe.crop.bottom, turnedHeight).coerceIn(y + 1, turnedHeight)
        matrix = ProjectiveMatrix.translation(-x.toDouble(), -y.toDouble()) * matrix
        return GeometryTransform(matrix, matrix.inverse(), right - x, bottom - y)
    }

    private fun perspective(recipe: GeometryRecipe, width: Int, height: Int): ProjectiveMatrix? {
        val vertical = recipe.perspectiveVertical * width * PERSPECTIVE_REACH
        val horizontal = recipe.perspectiveHorizontal * height * PERSPECTIVE_REACH
        if (vertical == 0.0 && horizontal == 0.0) return null
        val top = max(0.0, -vertical)
        val bottom = max(0.0, vertical)
        val left = max(0.0, -horizontal)
        val right = max(0.0, horizontal)
        return ProjectiveMatrix.between(
            corners(width.toDouble(), height.toDouble()),
            listOf(
                ProjectivePoint(-top, -left),
                ProjectivePoint(width + top, -right),
                ProjectivePoint(width + bottom, height + right),
                ProjectivePoint(-bottom, height + left),
            ),
        )
    }

    private fun corners(width: Double, height: Double): List<ProjectivePoint> =
        listOf(
            ProjectivePoint(0.0, 0.0),
            ProjectivePoint(width, 0.0),
            ProjectivePoint(width, height),
            ProjectivePoint(0.0, height),
        )
}
