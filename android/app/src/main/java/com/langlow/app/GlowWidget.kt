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
        render(context, lastLight, "Refresh")
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == null || action !in commands) {
            super.onReceive(context, intent)
            return
        }
        val app = context.applicationContext
        val slots = WidgetPreferences.load(app)
        val pendingResult = goAsync()
        // Enqueue in tap order. Only WorkManager owns the LAN operation, so a
        // slow Bridge reply can outlive the broadcast without replaying a tap.
        CoroutineScope(Dispatchers.IO).launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                render(app, null, "Connecting…")
                val request = OneTimeWorkRequestBuilder<WidgetWorker>()
                    .setInputData(workDataOf("action" to action, "issued" to System.currentTimeMillis(),
                        "slots" to slots.encode()))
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
            "toggle" to R.id.widget_toggle, "slot_a" to R.id.widget_slot_a, "slot_b" to R.id.widget_slot_b,
            "white" to R.id.widget_white, "refresh" to R.id.widget_refresh
        )

        @Volatile private var lastLight: Light? = null

        fun updateSlots(context: Context) = render(context, lastLight, "Refresh")

        fun render(context: Context, light: Light?, fallback: String = "Offline") {
            lastLight = light
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, GlowWidget::class.java))
            if (ids.isEmpty()) return
            val view = RemoteViews(context.packageName, R.layout.widget)
            val label = when {
                light == null -> fallback
                light.on -> "On · ${light.brightness}%"
                else -> "Off"
            }
            view.setContentDescription(R.id.widget_title, "LanGlow · $label")
            view.setContentDescription(R.id.widget_refresh, "Refresh · $label")
            val on = light?.on == true
            val status = when {
                on -> R.drawable.widget_dot_green
                light != null -> R.drawable.widget_dot_muted
                fallback == "Offline" -> R.drawable.widget_dot_red
                else -> R.drawable.widget_dot_amber
            }
            view.setImageViewResource(R.id.widget_status, status)
            view.setInt(R.id.widget_toggle, "setBackgroundResource",
                if (on) R.drawable.widget_on else R.drawable.widget_action)
            view.setImageViewResource(R.id.widget_toggle_dot,
                if (on) R.drawable.widget_dot_on else R.drawable.widget_dot_power)
            view.setTextColor(R.id.widget_toggle_label,
                context.getColor(if (on) R.color.widget_action else R.color.widget_action_text))
            view.setContentDescription(R.id.widget_toggle, "Power · $label")

            fun highlight(id: Int, active: Boolean) {
                view.setInt(id, "setBackgroundResource",
                    if (active) R.drawable.widget_active else R.drawable.widget_action)
            }
            highlight(R.id.widget_white, light != null && on && !light.color && light.temp >= 90)
            val slots = WidgetPreferences.load(context)
            fun slot(id: Int, text: Int, dot: Int, color: QuickColor) {
                view.setTextViewText(text, color.label)
                view.setContentDescription(id, color.title)
                view.setImageViewResource(dot, color.dotResource())
                highlight(id, light != null && color.matches(light))
            }
            slot(R.id.widget_slot_a, R.id.widget_slot_a_label, R.id.widget_slot_a_dot, slots.a)
            slot(R.id.widget_slot_b, R.id.widget_slot_b_label, R.id.widget_slot_b_dot, slots.b)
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
        val slots = QuickSlots.decode(inputData.getString("slots"))
        val action = slots.command(inputData.getString("action").orEmpty())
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

internal object WidgetPreferences {
    private fun store(context: Context) =
        SlotStore(context.getSharedPreferences("widget", Context.MODE_PRIVATE))

    fun load(context: Context) = store(context).load()

    fun save(context: Context, slots: QuickSlots) {
        store(context).save(slots)
        GlowWidget.updateSlots(context)
    }
}

private fun QuickColor.dotResource() = when (this) {
    QuickColor.BLUE -> R.drawable.widget_dot_blue
    QuickColor.PURPLE -> R.drawable.widget_dot_purple
    QuickColor.RED -> R.drawable.widget_dot_red
    QuickColor.WARM -> R.drawable.widget_dot_warm
    QuickColor.CYAN -> R.drawable.widget_dot_cyan
    QuickColor.AMBER -> R.drawable.widget_dot_amber
    QuickColor.PINK -> R.drawable.widget_dot_pink
    QuickColor.GREEN -> R.drawable.widget_dot_green
}
