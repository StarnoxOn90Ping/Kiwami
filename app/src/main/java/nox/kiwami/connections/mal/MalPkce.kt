package nox.kiwami.connections.mal

import java.security.SecureRandom

object MalPkce {
    private const val VERIFIER_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
    private const val STATE_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    private const val VERIFIER_LENGTH = 128
    private const val STATE_LENGTH = 32

    private val random = SecureRandom()

    fun newVerifier(): String = randomString(VERIFIER_ALPHABET, VERIFIER_LENGTH)

    fun newState(): String = randomString(STATE_ALPHABET, STATE_LENGTH)

    fun challengeFor(verifier: String): String = verifier

    private fun randomString(alphabet: String, length: Int): String {
        val out = StringBuilder(length)
        repeat(length) { out.append(alphabet[random.nextInt(alphabet.length)]) }
        return out.toString()
    }
}
