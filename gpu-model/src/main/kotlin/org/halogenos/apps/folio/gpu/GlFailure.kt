// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.gpu

import java.io.IOException
import kotlinx.serialization.Serializable
import org.halogenos.apps.folio.core.bytes.ByteSize
import org.halogenos.apps.folio.core.failure.ClassifiedFailure
import org.halogenos.apps.folio.core.failure.FailureClass
import org.halogenos.apps.folio.core.media.PixelSize

enum class GlFailureEffect {
    BUILD,
    PROCESS,
    SOURCE,
}

@Serializable
enum class GlFailureKind(val evidence: Int, val effect: GlFailureEffect) {
    DEVICE(evidence = 2, GlFailureEffect.BUILD),
    INPUT(evidence = 1, GlFailureEffect.SOURCE),
    RUN(evidence = 0, GlFailureEffect.PROCESS),
}

private fun Int.hex(): String = "0x${toString(HEXADECIMAL)}"

private const val HEXADECIMAL = 16

sealed class GlFailure(message: String, val kind: GlFailureKind, cause: Throwable? = null) :
    Exception(message, cause),
    ClassifiedFailure {
    override val failureClass: FailureClass get() = FailureClass.GRAPHICS

    class Egl(val call: String, val eglError: Int) :
        GlFailure("$call failed with EGL error ${eglError.hex()}", GlFailureKind.RUN)

    class NoConfiguration :
        GlFailure("No EGL configuration renders OpenGL ES 3 into recordable windows", GlFailureKind.DEVICE)

    class ContextLost : GlFailure("The EGL context was lost", GlFailureKind.RUN)

    class MissingExtensions(val extensions: Set<RequiredExtension>) :
        GlFailure("The driver lacks ${extensions.map(RequiredExtension::extensionName)}", GlFailureKind.DEVICE)

    class Compile(val program: String, val shader: String, log: String) :
        GlFailure("$shader of $program does not compile: $log", GlFailureKind.DEVICE)

    class ShaderUnreadable(val program: String, val shader: String, cause: IOException) :
        GlFailure("$shader of $program cannot be read", GlFailureKind.DEVICE, cause)

    class Link(val program: String, log: String) : GlFailure("$program does not link: $log", GlFailureKind.DEVICE)

    class IncompleteFramebuffer(val status: Int) :
        GlFailure("The framebuffer is incomplete with status ${status.hex()}", GlFailureKind.RUN)

    class TooLarge(val size: PixelSize, val maxSide: Int) :
        GlFailure("${size.width} x ${size.height} exceeds the largest side of $maxSide", GlFailureKind.INPUT)

    sealed class OutOfMemory(message: String, kind: GlFailureKind) : GlFailure(message, kind) {
        class Budget(val requested: ByteSize, val charged: ByteSize, val limit: ByteSize) :
            OutOfMemory("$requested do not fit beside $charged of the $limit budget", GlFailureKind.INPUT)

        class LowMemory(val requested: ByteSize, val spare: ByteSize) :
            OutOfMemory("$requested exceed the $spare the system spares before low memory", GlFailureKind.RUN)

        class Driver(val call: String) : OutOfMemory("$call ran out of GPU memory", GlFailureKind.RUN)
    }

    class Error(val call: String, val errors: Set<Int>) :
        GlFailure("$call failed with GL errors ${errors.map { it.hex() }}", GlFailureKind.RUN)

    class BufferLost : GlFailure("A pixel-pack buffer lost its contents", GlFailureKind.RUN)

    class UnexpectedFrame(val expectedNs: Long, val latchedNs: Long) :
        GlFailure("Latched the frame at $latchedNs ns instead of $expectedNs ns", GlFailureKind.RUN)

    class Exhausted(val failures: List<GlFailure>) :
        GlFailure("Every attempt of the GPU stage failed", failures.maxBy { it.kind.evidence }.kind) {
        init {
            failures.forEach(::addSuppressed)
        }
    }
}
