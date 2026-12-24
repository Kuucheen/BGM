package io.github.kuucheen.bettergithub.core.common

/** Escapes everything with a meaning in addresses, but keeps the slashes between folders. */
fun String.encodePath(): String = split('/').joinToString("/") { it.encodeSegment() }

/** Escapes everything with a meaning in addresses, including slashes. */
fun String.encodeSegment(): String = encodeToByteArray().joinToString("") { byte ->
    val char = (byte.toInt() and 0xFF).toChar()
    if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in "-_.~") {
        char.toString()
    } else {
        "%" + char.code.toString(16).uppercase().padStart(2, '0')
    }
}
