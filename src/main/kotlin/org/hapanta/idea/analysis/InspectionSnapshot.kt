package org.hapanta.idea.analysis

import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path

/** A consistent inspect --batch request. Counts are UTF-8 byte lengths even on Windows. */
internal object InspectionSnapshot {
    const val MAX_SOURCE_BYTES = 8 * 1024 * 1024
    private const val MAX_FIELDS_BYTES = 32 * 1024 * 1024
    private const val MAX_DOCUMENTS = 512

    fun write(out: OutputStream, root: Path, overlays: Map<Path, CharSequence>) =
        write(out, listOf(root), overlays)

    fun write(out: OutputStream, roots: List<Path>, overlays: Map<Path, CharSequence>) {
        require(roots.size in 1..MAX_DOCUMENTS) { "A compiler snapshot needs 1 to $MAX_DOCUMENTS roots." }
        require(overlays.size <= MAX_DOCUMENTS) { "Too many open documents for a compiler snapshot." }
        var used = 0
        fun field(bytes: ByteArray, limit: Int) {
            require(bytes.size <= limit) { "A path or document exceeds the compiler's inspection limit." }
            used += bytes.size
            require(used <= MAX_FIELDS_BYTES) { "Open documents exceed the compiler's inspection limit." }
            out.write("${bytes.size}\n".toByteArray())
            out.write(bytes)
        }

        out.write("${roots.size}\n".toByteArray())
        for (root in roots) field(root.toString().toByteArray(), 32_768)
        for ((file, text) in overlays) {
            field(file.toString().toByteArray(), 32_768)
            field(text.toString().toByteArray(), MAX_SOURCE_BYTES)
        }
    }

    fun <T> withFile(root: Path, overlays: Map<Path, CharSequence>, action: (Path) -> T): T =
        withFile(listOf(root), overlays, action)

    fun <T> withFile(roots: List<Path>, overlays: Map<Path, CharSequence>, action: (Path) -> T): T {
        val file = Files.createTempFile("hapanta-inspect-", ".snapshot")
        try {
            Files.newOutputStream(file).buffered().use { write(it, roots, overlays) }
            return action(file)
        } finally {
            Files.deleteIfExists(file)
        }
    }
}
