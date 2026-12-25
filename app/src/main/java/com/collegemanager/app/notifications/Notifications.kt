package com.collegemanager.app.notifications

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build

/**
 * Permission-safe notification posting. On Android 13+ (API 33) posting without
 * POST_NOTIFICATIONS throws SecurityException — every notify() in the app must
 * go through here so a missing grant can never crash the process.
 */
object Notifications {

    /** True when this app may post notifications (always true below API 33). */
    fun canPost(context: Context): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        return try {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || nm.areNotificationsEnabled()
        } catch (e: Exception) {
            false
        }
    }

    /** Posts [notification] if permitted; swallows permission/OS failures. */
    fun notify(context: Context, id: Int, notification: Notification) {
        if (!canPost(context)) return
        try {
            context.getSystemService(NotificationManager::class.java)?.notify(id, notification)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the post.
        } catch (e: Exception) {
            // A notification failure must never crash the app.
        }
    }
}
