package org.questtools.rootcleanup

fun main() {
    check(uidResult(0, "0\n") == Result.YES)
    check(uidResult(0, "10234") == Result.NO)
    check(uidResult(1, "0") == Result.UNKNOWN)
    check(uidResult(0, "") == Result.UNKNOWN)
    check(uidResult(0, "denied") == Result.UNKNOWN)
    check(uidResult(0, "warning\n0") == Result.UNKNOWN)
    println("6 UID tests passed")
}
