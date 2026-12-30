package com.headliners.game

enum class Who(val title: String, val style: String, val hp: Int, val walk: Float, val power: Float, val reach: Float, val line: String) {
    FLAG("Flagman", "Kickboxer", 1040, 5.5f, 1.05f, 1.08f, "Front row. Every time."),
    BASS("Bassline", "Heavyweight", 1060, 4.3f, 1.08f, 1f, "Did you feel that drop?"),
    RED("Red Bucket", "Showman", 1000, 6.3f, 1f, 1.04f, "Stay hydrated."),
}

/** How a blow has to be blocked. */
enum class Guard { ANY, LOW, HIGH, NONE }

enum class ShotKind { SPLASH, WAVE, BEAM, BUCKET, ROCKET, KI, RAY, BOMB }

/** One attack. Times are in ticks, sixty a second; the box is measured forward and up from the attacker's feet. */
class Move(
    val id: String, val name: String, val startup: Int, val active: Int, val recovery: Int, val dmg: Int,
    val x0: Float = 0f, val x1: Float = 0f, val y0: Float = 0f, val y1: Float = 0f,
    val guard: Guard = Guard.ANY, val stun: Int = 16, val push: Float = 6f, val pop: Float = 0f, val down: Boolean = false,
    val lunge: Float = 0f, val hop: Float = 0f, val hits: Int = 1, val every: Int = 8,
    val shot: ShotKind? = null, val shots: Int = 1, val armor: Boolean = false, val safe: Int = 0, val counter: Boolean = false,
    val grab: Boolean = false, val rank: Int = 0, val chain: String? = null, val air: Boolean = false,
) {
    val length get() = startup + active + recovery
    val heavy get() = dmg >= 60 || hits > 1
}

object Moves {
    private val normals = listOf(
        Move("jab", "Jab", 4, 3, 8, 34, 20f, 132f, 160f, 290f, stun = 14, push = 4f, chain = "cross"),
        Move("cross", "Cross", 5, 3, 11, 44, 20f, 145f, 155f, 290f, stun = 17, push = 4.5f, chain = "hook"),
        Move("hook", "Hook", 7, 4, 17, 64, 10f, 140f, 150f, 290f, stun = 21, push = 9f),
        Move("kick", "Roundhouse", 9, 4, 16, 78, 20f, 172f, 130f, 295f, stun = 19, push = 9f),
        Move("axe", "Axe Kick", 17, 4, 17, 84, 10f, 160f, 60f, 290f, guard = Guard.HIGH, stun = 22, push = 6f, lunge = 3f),
        Move("upper", "Uppercut", 6, 5, 21, 68, 0f, 120f, 110f, 335f, stun = 20, push = 3f, pop = 13.5f),
        Move("sweep", "Sweep", 8, 4, 19, 58, 10f, 168f, 0f, 70f, guard = Guard.LOW, down = true, push = 5f),
        Move("airpunch", "Air Punch", 5, 40, 0, 52, 0f, 115f, -20f, 150f, guard = Guard.HIGH, stun = 19, push = 5f, air = true),
        Move("airkick", "Flying Kick", 7, 40, 0, 70, 10f, 140f, -30f, 120f, guard = Guard.HIGH, stun = 21, push = 7f, air = true),
        Move("grab", "Throw", 5, 2, 20, 110, 0f, 112f, 60f, 260f, guard = Guard.NONE, grab = true),
    ).associateBy { it.id }

    private val special = mapOf(
        Who.FLAG to listOf(
            Move("whip", "Flag Whip", 13, 5, 16, 90, 30f, 320f, 95f, 245f, stun = 24, push = 10f, rank = 1),
            Move("surf", "Crowd Surf", 12, 20, 18, 92, 0f, 150f, 20f, 200f, down = true, lunge = 14f, hop = 6.5f, push = 9f, rank = 1),
            Move("pyro", "Pyro", 5, 16, 24, 100, -20f, 120f, 60f, 350f, pop = 15f, hop = 14f, lunge = 2f, safe = 9, rank = 1),
            Move("finale", "Grand Finale", 18, 70, 16, 52, shot = ShotKind.ROCKET, shots = 7, every = 10, safe = 40, rank = 2),
        ),
        Who.BASS to listOf(
            Move("drop", "Bass Drop", 20, 4, 24, 70, shot = ShotKind.WAVE, rank = 1),
            Move("charge", "Shoulder Charge", 13, 18, 18, 100, 0f, 120f, 40f, 250f, down = true, lunge = 14.5f, push = 11f, armor = true, rank = 1),
            Move("hug", "Group Hug", 10, 3, 30, 145, 0f, 138f, 40f, 260f, guard = Guard.NONE, grab = true, rank = 1),
            Move("wall", "Wall of Sound", 24, 56, 22, 48, shot = ShotKind.BEAM, safe = 40, rank = 2),
        ),
        Who.RED to listOf(
            Move("toss", "Bucket Toss", 12, 3, 16, 76, shot = ShotKind.SPLASH, rank = 1),
            Move("swing", "Bucket Swing", 8, 24, 13, 44, -30f, 165f, 80f, 240f, stun = 18, push = 3f, lunge = 6.5f, hits = 3, every = 8, rank = 1),
            Move("puff", "Puffer Up", 3, 26, 13, 118, -130f, 150f, 0f, 290f, push = 15f, down = true, counter = true, rank = 1),
            Move("ice", "Ice Bucket", 20, 30, 24, 290, shot = ShotKind.BUCKET, safe = 40, rank = 2),
        ),
    )

    // What Z Mode adds. The first four are the same for everyone; the last is each fighter's own.
    private val zed = listOf(
        Move("ki", "Ki Blasts", 8, 17, 14, 26, shot = ShotKind.KI, shots = 3, every = 8, stun = 15, push = 4f, rank = 1),
        Move("kame", "Kamehameha", 40, 44, 20, 34, shot = ShotKind.RAY, stun = 20, push = 5f, rank = 1),
        Move("warp", "Instant Transmission", 9, 6, 10, 0, rank = 1),
        Move("power", "Power Up", 8, 22, 10, 0, rank = 1),
    )
    private val zedSuper = mapOf(
        Who.FLAG to Move("bomb", "Spirit Bomb", 62, 4, 26, 330, shot = ShotKind.BOMB, down = true, push = 14f, safe = 66, rank = 2),
        Who.BASS to Move("flash", "Final Flash", 38, 46, 22, 58, shot = ShotKind.RAY, stun = 22, push = 7f, safe = 44, rank = 2),
        Who.RED to Move("cannon", "Special Beam Cannon", 30, 24, 22, 270, shot = ShotKind.RAY, guard = Guard.NONE, down = true, push = 12f, safe = 34, rank = 2),
    )
    /** Ki blasts, forward, back, down, and down with the super button. */
    fun zed(w: Who) = zed + zedSuper.getValue(w)

    /** Neutral, forward, down, super. */
    fun specials(w: Who) = special.getValue(w)
    fun normal(id: String) = normals.getValue(id)
    fun all(w: Who) = normals.values + specials(w) + zed(w)
}
