package org.intelehealth.cms.core

/**
 * Result of every one-shot SDK call. Plain classes, not data classes, so
 * fields can be added later without breaking callers.
 */
public sealed interface CmsResult<out T> {
    public class Success<T>(
        public val value: T,
    ) : CmsResult<T>

    public class Failure(
        public val error: CmsError,
    ) : CmsResult<Nothing>
}
