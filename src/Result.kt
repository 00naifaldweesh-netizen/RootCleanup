package org.questtools.rootcleanup

enum class Result(val label: String) {
    YES("Found"), NO("Not found"), UNKNOWN("Could not check")
}

fun uidResult(exit: Int, output: String): Result {
    val id = output.trim().toUIntOrNull()
    return when {
        exit != 0 || id == null -> Result.UNKNOWN
        id == 0u -> Result.YES
        else -> Result.NO
    }
}
