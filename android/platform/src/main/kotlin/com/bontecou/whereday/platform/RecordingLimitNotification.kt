package com.bontecou.whereday.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * The one quiet note after a timed recording ends on its own: "Recording stopped". Tapping it opens the map with the
 * start-recording confirmation (the launcher's Start action); nothing ever restarts without the person's tap.
 */
object RecordingLimitNotification {
    const val CHANNEL="recording-stopped"
    /** LauncherAction.start in the app module: opens the map and asks before recording. */
    const val START_ACTION="com.bontecou.whereday.shortcut.START"
    private const val ID=41

    /** False when notifications are off for the app or this channel. */
    fun allowed(context:Context):Boolean {
        if(!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val channel=context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(CHANNEL)
        return channel==null || channel.importance!=NotificationManager.IMPORTANCE_NONE
    }

    fun title(context:Context):String=context.getString(R.string.recording_limit_title)
    fun text(context:Context,hours:Int):String=context.getString(R.string.recording_limit_text,hours)

    fun post(context:Context,hours:Int) {
        val manager=context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL,context.getString(R.string.recording_limit_channel),NotificationManager.IMPORTANCE_LOW))
        val open=context.packageManager.getLaunchIntentForPackage(context.packageName)?.setAction(START_ACTION)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            ?.let {PendingIntent.getActivity(context,5,it,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)}
        try {
            manager.notify(ID,NotificationCompat.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle(title(context)).setContentText(text(context,hours))
                .setContentIntent(open).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_STATUS).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).build())
        } catch(_:SecurityException) {} // Notification permission revoked between the check and the post.
    }
}
