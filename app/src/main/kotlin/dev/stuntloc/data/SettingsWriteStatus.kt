package dev.stuntloc.data

/** Settings writes have independent result histories; an older result cannot clear a newer failure. */
enum class SettingsField { Notice, Target, Radius, MapStyle, PanelMode, Speed, Loop }

data class SettingsWriteStatus(
    private val generations: Map<SettingsField, Long> = emptyMap(),
    val failures: Set<SettingsField> = emptySet(),
) {
    fun begin(field: SettingsField): SettingsWriteStatus =
        copy(generations = generations + (field to (generation(field) + 1L)))

    fun generation(field: SettingsField): Long = generations[field] ?: 0L

    fun complete(field: SettingsField, generation: Long, ok: Boolean): SettingsWriteStatus {
        if (generation != this.generation(field)) return this
        return copy(failures = if (ok) failures - field else failures + field)
    }
}
