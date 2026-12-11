package org.intelehealth.cms.core

/**
 * Result of every one-shot SDK call. Plain classes, not data classes, so
 * fields can be added later without breaking callers.
 */
public sealed interface CmsResult<out T> {
    public class Success<T>(
        public val value: T,
    ) : CmsResult<T> {
        override fun toString(): String = "Success($value)"
    }

    public class Failure(
        public val error: CmsError,
    ) : CmsResult<Nothing> {
        override fun toString(): String = "Failure($error)"
    }
}

public inline fun <T, R> CmsResult<T>.map(transform: (T) -> R): CmsResult<R> =
    when (this) {
        is CmsResult.Success -> CmsResult.Success(transform(value))
        is CmsResult.Failure -> this
    }

public fun <T> CmsResult<T>.getOrNull(): T? = (this as? CmsResult.Success)?.value

public fun CmsResult<*>.errorOrNull(): CmsError? = (this as? CmsResult.Failure)?.error
