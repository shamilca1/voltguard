package dev.voltguard

enum class Phase { Disconnected, Ready, Arming, Protected, Alarm, Unavailable }
enum class Presence { Unknown, Present, Absent, Fault }
data class Connection(val powered: Boolean, val percent: Int, val presence: Presence = Presence.Unknown)

data class Guard(
    val phase: Phase = Phase.Disconnected,
    val connection: Connection = Connection(false, -1),
    val seconds: Int = 0,
    val since: Long = 0,
    val volumeLimited: Boolean = false,
    val message: String = ""
) {
    val running get() = phase in listOf(Phase.Arming, Phase.Protected, Phase.Alarm)
    fun idle() = Guard(if (connection.powered) Phase.Ready else Phase.Disconnected, connection)
    fun signal(c: Connection): Guard {
        val next = copy(connection = c)
        return when (phase) {
            Phase.Alarm, Phase.Unavailable -> next
            Phase.Protected -> if (c.powered) next else next.copy(phase = Phase.Alarm)
            Phase.Arming -> if (c.powered) next else next.idle().copy(message = "Arming cancelled. Power lost.")
            else -> next.idle()
        }
    }
    fun arm(delay: Int) = if (phase == Phase.Ready && connection.powered)
        copy(phase = Phase.Arming, seconds = delay, message = "") else this
    fun activate(now: Long) = if (phase == Phase.Arming && connection.powered && seconds == 0)
        copy(phase = Phase.Protected, since = now) else this
    fun stop(authenticated: Boolean) = if (phase == Phase.Arming || authenticated) idle() else this
}
