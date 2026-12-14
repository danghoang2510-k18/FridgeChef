package com.example.util

import android.Manifest
import android.app.*
import android.app.job.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AppNotification
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await

object AppNotifications {
    private const val JOB_ID = 25010
    fun allowed(context: Context): Boolean = (Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    fun show(context: Context, key: String, title: String, text: String, timer: Boolean = false, postId: String? = null) {
        if (!allowed(context)) return
        val channel = if (timer) "cooking_timers" else "community_events"
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(channel,
            if (timer) "Hẹn giờ nấu ăn" else "Tương tác cộng đồng", if (timer) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT))
        val open = Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        postId?.let { open.putExtra("open_post", it) }
        val intent = PendingIntent.getActivity(context, key.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notice = NotificationCompat.Builder(context, channel).setSmallIcon(if (timer) R.drawable.ic_timer else R.drawable.ic_bell)
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(intent).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        try { manager.notify(key, 0, notice) } catch (_: SecurityException) { /* User can revoke notification access at any time. */ }
    }
    fun deliver(context: Context, uid: String, notices: List<AppNotification>) {
        if (!allowed(context) || Firebase.auth.currentUser?.uid != uid) return
        val prefs = context.getSharedPreferences("delivered_notifications", Context.MODE_PRIVATE)
        val delivered = prefs.getStringSet(uid, emptySet()).orEmpty().toMutableSet()
        notices.filter { it.unread && it.targetType == "post" && it.id !in delivered }.take(20).forEach {
            show(context, "event:$uid:${it.id}", it.title, it.body, postId = it.targetId)
            delivered += it.id
        }
        prefs.edit().putStringSet(uid, delivered.toList().takeLast(200).toSet()).apply()
    }
    fun schedule(context: Context) {
        if (!allowed(context)) return
        val job = JobInfo.Builder(JOB_ID, android.content.ComponentName(context, CommunityNotificationJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15 * 60 * 1000L).setPersisted(true).build()
        context.getSystemService(JobScheduler::class.java).schedule(job)
    }
    fun cancel(context: Context) {
        context.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
        NotificationManagerCompat.from(context).cancelAll()
    }
}

/** Periodic sync on Spark. This is not an FCM push transport; Android controls delivery latency. */
class CommunityNotificationJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        if (!AppNotifications.allowed(this)) return false
        configureAppCheck(this, null)
        val user = Firebase.auth.currentUser ?: return false
        if (user.providerData.any { it.providerId == "password" } && !user.isEmailVerified) return false
        job = CoroutineScope(Dispatchers.IO).launch {
            var retry = false
            try {
                val cursor = getSharedPreferences("notification_sync", Context.MODE_PRIVATE)
                val hasCursor = cursor.contains("${user.uid}_seconds")
                var query = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
                    .collection("users").document(user.uid).collection("notifications")
                    .orderBy("createdAt", if (hasCursor) Query.Direction.ASCENDING else Query.Direction.DESCENDING).limit(50)
                if (hasCursor) query = query.whereGreaterThan("createdAt", com.google.firebase.Timestamp(
                    cursor.getLong("${user.uid}_seconds", 0), cursor.getInt("${user.uid}_nanos", 0)))
                val snapshot = withTimeout(25_000) { query.get(com.google.firebase.firestore.Source.SERVER).await() }
                val blocked = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id)).collection("users").document(user.uid)
                    .collection("blocked_users").get(com.google.firebase.firestore.Source.SERVER).await().documents.map { it.id }.toSet()
                AppNotifications.deliver(this@CommunityNotificationJob, user.uid, snapshot.toObjects(AppNotification::class.java).filter { it.actorId !in blocked })
                if (Firebase.auth.currentUser?.uid == user.uid) snapshot.documents.mapNotNull { it.getTimestamp("createdAt") }.maxOrNull()?.let {
                    cursor.edit().putLong("${user.uid}_seconds", it.seconds).putInt("${user.uid}_nanos", it.nanoseconds).apply()
                }
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) { retry = true
            } finally { jobFinished(params, retry) }
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }
}
