package io.github.apollodaniel.frostnap.screen

/** Something that is changed in the phone only while it is in Doze. Both calls may come more than once in a row. */
interface DozeWork {
    /** Right before Doze starts, because in it the phone may sleep between two steps. */
    suspend fun start()

    /** Doze ended, or did not start, or the screen turned on. Not in the maintenance moments. */
    suspend fun end()
}
