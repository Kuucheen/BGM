package io.github.kuucheen.bettergithub.feature.insights.advisories

/** One part of a CVSS vector in words, such as "Attack vector" and "Network". */
internal data class CvssMetric(val name: String, val value: String)

private val LEVELS = mapOf("N" to "None", "L" to "Low", "H" to "High")
private val VECTORS = mapOf("N" to "Network", "A" to "Adjacent", "L" to "Local", "P" to "Physical")
private val COMPLEXITIES = mapOf("L" to "Low", "H" to "High")

private val VERSION_3 = mapOf(
    "AV" to ("Attack vector" to VECTORS),
    "AC" to ("Attack complexity" to COMPLEXITIES),
    "PR" to ("Privileges required" to LEVELS),
    "UI" to ("User interaction" to mapOf("N" to "None", "R" to "Required")),
    "S" to ("Scope" to mapOf("U" to "Unchanged", "C" to "Changed")),
    "C" to ("Confidentiality" to LEVELS),
    "I" to ("Integrity" to LEVELS),
    "A" to ("Availability" to LEVELS),
)

private val VERSION_4 = mapOf(
    "AV" to ("Attack vector" to VECTORS),
    "AC" to ("Attack complexity" to COMPLEXITIES),
    "AT" to ("Attack requirements" to mapOf("N" to "None", "P" to "Present")),
    "PR" to ("Privileges required" to LEVELS),
    "UI" to ("User interaction" to mapOf("N" to "None", "P" to "Passive", "A" to "Active")),
    "VC" to ("Confidentiality" to LEVELS),
    "VI" to ("Integrity" to LEVELS),
    "VA" to ("Availability" to LEVELS),
    "SC" to ("Confidentiality of other systems" to LEVELS),
    "SI" to ("Integrity of other systems" to LEVELS),
    "SA" to ("Availability of other systems" to LEVELS),
)

/** Reads the base metrics of [vector], such as `CVSS:3.1/AV:N/AC:L`. Whatever the app doesn't know is left out. */
internal fun cvssMetrics(vector: String): List<CvssMetric> {
    val names = if (vector.startsWith("CVSS:4")) VERSION_4 else VERSION_3
    return vector.split('/').mapNotNull { part ->
        val (name, values) = names[part.substringBefore(':')] ?: return@mapNotNull null
        values[part.substringAfter(':')]?.let { CvssMetric(name, it) }
    }
}
