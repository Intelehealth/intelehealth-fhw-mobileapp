package org.intelehealth.cms.java

import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult

/** The result of one SDK call, delivered on the main thread. */
public fun interface CmsCallback<T> {
    public fun onResult(result: CmsResult<T>)
}

/** Each update of a list or event stream, delivered on the main thread. */
public fun interface CmsListener<T> {
    public fun onUpdate(value: T)

    /** The stream failed and has stopped; no more updates come. Default: ignored. */
    public fun onError(error: CmsError) {}
}

/** The outcome of a call that returns nothing: [error] is null when it worked. */
public fun interface CmsDoneCallback {
    public fun onDone(error: CmsError?)
}

/** A running call or subscription; cancel it when the screen goes away. */
public fun interface CmsTask {
    public fun cancel()
}
