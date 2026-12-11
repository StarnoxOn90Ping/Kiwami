package nox.kiwami.connections.mal

sealed interface MalResult<out T> {
    data class Success<out T>(val value: T) : MalResult<T>
    data class Failure(val code: Int?, val message: String?) : MalResult<Nothing>
}
