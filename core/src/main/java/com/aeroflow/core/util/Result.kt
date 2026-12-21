package com.aeroflow.core.util

/**
 * Lightweight sealed result wrapper shared across AeroFlow modules.
 */
sealed class AeroResult<out T> {
    data class Success<T>(val data: T) : AeroResult<T>()
    data class Error(val message: String, val cause: Throwable? = null) : AeroResult<Nothing>()

    val isSuccess: Boolean get() = this is Success
    val isError: Boolean get() = this is Error

    fun getOrNull(): T? = when (this) {
        is Success -> data
        is Error -> null
    }

    inline fun <R> map(transform: (T) -> R): AeroResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Error -> this
    }

    inline fun onSuccess(block: (T) -> Unit): AeroResult<T> {
        if (this is Success) block(data)
        return this
    }

    inline fun onError(block: (String, Throwable?) -> Unit): AeroResult<T> {
        if (this is Error) block(message, cause)
        return this
    }
}

/**
 * One-shot event wrapper for UI snackbars, navigation signals, or transient alerts.
 */
class AeroEvent<out T>(private val content: T) {
    private var handled = false

    fun getContentIfNotHandled(): T? {
        return if (handled) {
            null
        } else {
            handled = true
            content
        }
    }

    fun peekContent(): T = content
}
