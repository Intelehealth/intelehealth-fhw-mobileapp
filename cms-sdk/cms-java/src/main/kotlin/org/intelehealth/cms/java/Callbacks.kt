package org.intelehealth.cms.java

import org.intelehealth.cms.core.CmsResult

/** The result of one SDK call, delivered on the main thread. */
public fun interface CmsCallback<T> {
    public fun onResult(result: CmsResult<T>)
}

/** Each update of a list or event stream, delivered on the main thread. */
public fun interface CmsListener<T> {
    public fun onUpdate(value: T)
}

/** A running call or subscription; cancel it when the screen goes away. */
public fun interface CmsTask {
    public fun cancel()
}
