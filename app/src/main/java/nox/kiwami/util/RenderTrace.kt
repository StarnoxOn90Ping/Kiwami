package nox.kiwami.util

import android.os.Trace

internal inline fun <T> renderTrace(section: String, block: () -> T): T {
    Trace.beginSection(section)
    return try {
        block()
    } finally {
        Trace.endSection()
    }
}
