package com.github.jvsena42.loopky.ui.nav

import com.github.jvsena42.loopky.ui.importflow.IncomingFile

internal sealed interface PendingOpen {
    data class File(val state: IncomingFile) : PendingOpen
}
