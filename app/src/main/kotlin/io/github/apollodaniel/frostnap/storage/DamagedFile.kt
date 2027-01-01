package io.github.apollodaniel.frostnap.storage

import android.util.Log
import java.io.File
import java.io.IOException

/** Keeps a copy of a file that could not be read, before it starts again from nothing. */
fun keepDamaged(file: File) {
    try {
        file.copyTo(File(file.parentFile, "${file.name}.damaged"), overwrite = true)
    } catch (e: IOException) {
        Log.e("FrostnapStorage", "The damaged ${file.name} could not be kept", e)
    }
}
