package de.vikueb.dlrglernen.data.ondevice

import android.os.storage.StorageManager
import java.io.File
import java.io.IOException

/**
 * The bytes the system can make available in [dir]: the unused space plus cached data of other apps it would clear.
 * Falls back to the unused space if the volume is unknown to the storage manager.
 */
internal fun StorageManager.allocatableBytes(dir: File): Long =
    try {
        getAllocatableBytes(getUuidForPath(dir))
    } catch (_: IOException) {
        dir.usableSpace
    }
