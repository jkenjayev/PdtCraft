package uz.bellissimo.pdfcraft.domain

/** A byte count reduced to the unit it is shown in. The UI picks the matching string resource. */
sealed interface FileSize {
    data class Bytes(val value: Long) : FileSize
    data class Kilobytes(val value: Double) : FileSize
    data class Megabytes(val value: Double) : FileSize

    companion object {
        fun of(bytes: Long): FileSize {
            val safe = bytes.coerceAtLeast(0)
            return when {
                safe < 1024 -> Bytes(safe)
                safe < 1024 * 1024 -> Kilobytes(safe / 1024.0)
                else -> Megabytes(safe / (1024.0 * 1024.0))
            }
        }
    }
}
