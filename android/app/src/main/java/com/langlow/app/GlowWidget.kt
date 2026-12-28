package com.langlow.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

class GlowWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, null, "Refresh")
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == null || action !in commands) {
            super.onReceive(context, intent)
            return
        }
        val app = context.applicationContext
        val pendingResult = goAsync()
        // Enqueue in tap order. Only WorkManager owns the LAN operation, so a
        // slow Bridge reply can outlive the broadcast without replaying a tap.
        CoroutineScope(Dispatchers.IO).launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                render(app, null, "Connecting…")
                val request = OneTimeWorkRequestBuilder<WidgetWorker>()
                    .setInputData(workDataOf("action" to action, "issued" to System.currentTimeMillis()))
                    .build()
                val manager = WorkManager.getInstance(app)
                manager.enqueueUniqueWork("com.langlow.app.widget", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
                withTimeoutOrNull(8000L) {
                    manager.getWorkInfoByIdFlow(request.id).first { it?.state?.isFinished == true }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                render(app, null)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val commands = mapOf(
            "toggle" to R.id.widget_toggle, "warm" to R.id.widget_warm,
            "white" to R.id.widget_white, "refresh" to R.id.widget_refresh
        )

        fun render(context: Context, light: Light?, fallback: String = "Offline") {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, GlowWidget::class.java))
            if (ids.isEmpty()) return
            val view = RemoteViews(context.packageName, R.layout.widget)
            val label = when {
                light == null -> fallback
                light.on -> "On · ${light.brightness}%"
                else -> "Off"
            }
            view.setTextViewText(R.id.widget_refresh, "↻  $label")
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            for ((command, id) in commands) {
                val intent = Intent(context, GlowWidget::class.java).setAction(command)
                view.setOnClickPendingIntent(id, PendingIntent.getBroadcast(context, id, intent, flags))
            }
            val open = Intent(context, MainActivity::class.java)
            view.setOnClickPendingIntent(R.id.widget_title, PendingIntent.getActivity(context, 0, open, flags))
            manager.updateAppWidget(ids, view)
        }
    }
}

class WidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val action = when (inputData.getString("action")) {
            "toggle" -> Action.Toggle
            "warm" -> Action.Adjust(moods[0].light)
            "white" -> Action.Adjust(moods[1].light)
            else -> Action.Status
        }
        try {
            val setup = Storage.load(ctx)
            if (setup == null) {
                GlowWidget.render(ctx, null, "Set up in app")
                return Result.success()
            }
            // Do not replay a delayed or restarted toggle.
            val age = System.currentTimeMillis() - inputData.getLong("issued", 0)
            if (action != Action.Status && age in 0L..30000L && runAttemptCount == 0) {
                Controller.execute(setup, action)
                delay(250)
            }
            GlowWidget.render(ctx, Controller.execute(setup, Action.Status))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            GlowWidget.render(ctx, null)
        }
        return Result.success()
    }
}
