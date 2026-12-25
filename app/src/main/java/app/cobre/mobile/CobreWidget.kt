package app.cobre.mobile

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.KeyEvent
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaButtonReceiver
import java.io.File

internal data class WidgetState(val title: String, val artist: String, val playing: Boolean, val hasQueue: Boolean)

/** Controles do Cobre na tela inicial. Só é redesenhado quando a faixa ou a reprodução muda. */
class CobreWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (!PlaybackService.refreshWidget()) show(context, savedState(context), savedCover(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_NEXT, ACTION_PREVIOUS ->
                if (!PlaybackService.skip(forward = intent.action == ACTION_NEXT)) context.sendBroadcast(playIntent(context))
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        private const val ACTION_NEXT = "app.cobre.mobile.widget.PROXIMA"
        private const val ACTION_PREVIOUS = "app.cobre.mobile.widget.ANTERIOR"
        private const val COVER_EDGE = 256

        private fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, CobreWidget::class.java)) ?: IntArray(0)

        fun inUse(context: Context) = ids(context).isNotEmpty()

        internal fun savedState(context: Context): WidgetState = PlaybackMemory.read(context)?.let { saved ->
            val track = saved.tracks[saved.currentIndex]
            WidgetState(track.title, track.artist, playing = false, hasQueue = true)
        } ?: WidgetState("Cobre", "Toque para escolher uma música", playing = false, hasQueue = false)

        private fun coverFile(context: Context) = File(context.cacheDir, "widget-capa.jpg")
        private fun savedCover(context: Context): Bitmap? = runCatching { BitmapFactory.decodeFile(coverFile(context).path) }.getOrNull()

        /** Reduz a capa antes de mandar: o sistema limita o tamanho e ela aparece pequena. */
        fun shrink(cover: Bitmap): Bitmap {
            val edge = maxOf(cover.width, cover.height)
            if (edge <= COVER_EDGE) return cover
            return Bitmap.createScaledBitmap(cover, (cover.width * COVER_EDGE / edge).coerceAtLeast(1), (cover.height * COVER_EDGE / edge).coerceAtLeast(1), true)
        }

        fun rememberCover(context: Context, cover: Bitmap?) {
            val file = coverFile(context)
            if (cover == null) file.delete()
            else runCatching { file.outputStream().use { cover.compress(Bitmap.CompressFormat.JPEG, 85, it) } }
        }

        internal fun show(context: Context, state: WidgetState, cover: Bitmap?) {
            val ids = ids(context)
            if (ids.isNotEmpty()) AppWidgetManager.getInstance(context).updateAppWidget(ids, views(context, state, cover))
        }

        internal fun views(context: Context, state: WidgetState, cover: Bitmap?) = RemoteViews(context.packageName, R.layout.widget_cobre).apply {
            setTextViewText(R.id.widget_title, state.title)
            setTextViewText(R.id.widget_artist, state.artist)
            if (cover != null) setImageViewBitmap(R.id.widget_cover, cover) else setImageViewResource(R.id.widget_cover, R.drawable.ic_stat_cobre)
            setImageViewResource(R.id.widget_play, if (state.playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            setContentDescription(R.id.widget_play, if (state.playing) "Pausar" else "Tocar")
            val controls = if (state.hasQueue) View.VISIBLE else View.GONE
            for (id in listOf(R.id.widget_previous, R.id.widget_play, R.id.widget_next)) setViewVisibility(id, controls)
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS)
            setOnClickPendingIntent(R.id.widget_root, open)
            setOnClickPendingIntent(R.id.widget_play, PendingIntent.getBroadcast(context, 1, playIntent(context), FLAGS))
            setOnClickPendingIntent(R.id.widget_next, action(context, 2, ACTION_NEXT))
            setOnClickPendingIntent(R.id.widget_previous, action(context, 3, ACTION_PREVIOUS))
        }

        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        private fun action(context: Context, code: Int, name: String) =
            PendingIntent.getBroadcast(context, code, Intent(context, CobreWidget::class.java).setAction(name), FLAGS)

        private fun playIntent(context: Context) = Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(ComponentName(context, ResumeReceiver::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
    }
}

/** Retoma a última fila pelo botão do fone, pelo carro ou pelo widget. Sem fila guardada, não liga o serviço à toa. */
@OptIn(UnstableApi::class)
class ResumeReceiver : MediaButtonReceiver() {
    override fun shouldStartForegroundService(context: Context, intent: Intent) =
        PlaybackService.isRunning() || PlaybackMemory.exists(context)
}
