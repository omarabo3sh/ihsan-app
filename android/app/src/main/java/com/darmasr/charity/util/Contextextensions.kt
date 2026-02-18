package com.darmasr.charity.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/**
 * Extension functions for Context
 */

/**
 * Find the Activity from a Context
 *
 * This is needed in Compose because LocalContext.current may return
 * a ContextWrapper instead of the actual Activity.
 *
 * Usage in Compose:
 * ```
 * val context = LocalContext.current
 * val activity = context.findActivity()
 * activity?.let {
 *     // do something with activity
 * }
 * ```
 */
fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

/**
 * Get Activity or throw exception
 * Use this when you're sure the context has an Activity
 */
fun Context.requireActivity(): Activity {
    return findActivity() ?: throw IllegalStateException(
        "Context $this is not associated with an Activity"
    )
}