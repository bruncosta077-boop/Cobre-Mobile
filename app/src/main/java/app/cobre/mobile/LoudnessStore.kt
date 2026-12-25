package app.cobre.mobile

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

internal data class MeasuredLoudness(val gainDb: Float, val peak: Float, val heard: Float)

/** Volume medido nas faixas que não trazem a marca. Fica só neste celular. */
internal class LoudnessStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "cobre-loudness.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE loudness (track TEXT PRIMARY KEY NOT NULL, album TEXT NOT NULL, gain REAL NOT NULL, peak REAL NOT NULL, heard REAL NOT NULL)")
        db.execSQL("CREATE INDEX ix_loudness_album ON loudness(album)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun read(track: String): MeasuredLoudness? = readableDatabase
        .query("loudness", arrayOf("gain", "peak", "heard"), "track=?", arrayOf(track), null, null, null)
        .use { if (it.moveToFirst()) MeasuredLoudness(it.getFloat(0), it.getFloat(1), it.getFloat(2)) else null }

    /** A medição mais completa vence. */
    fun save(track: String, album: String, value: MeasuredLoudness) {
        val before = read(track)
        if (before != null && before.heard > value.heard + .02f) return
        writableDatabase.insertWithOnConflict("loudness", null, ContentValues().apply {
            put("track", track); put("album", album); put("gain", value.gainDb); put("peak", value.peak); put("heard", value.heard)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Palpite para a primeira vez: as outras faixas do mesmo disco. */
    fun guess(album: String): Float = readableDatabase
        .rawQuery("SELECT AVG(gain) FROM loudness WHERE album=?", arrayOf(album))
        .use { if (it.moveToFirst() && !it.isNull(0)) it.getFloat(0) else FIRST_LISTEN_DB }
}

/** Ponte entre a thread de áudio e o serviço de reprodução. */
internal object LoudnessBus {
    @Volatile var enabled = false
        set(value) { field = value; if (!value) synchronized(this) { meter = null } }
    private var meter: LoudnessMeter? = null
    private var rate = 0

    fun use(sampleRate: Int, work: (LoudnessMeter) -> Unit) = synchronized(this) {
        if (!enabled) return@synchronized
        if (rate != sampleRate) { rate = sampleRate; meter = null }
        work(meter ?: LoudnessMeter(sampleRate).also { meter = it })
    }

    /** Fecha a medição da faixa que terminou e começa outra. */
    fun take(): LoudnessReading? = synchronized(this) { meter?.reading().also { meter = null } }
}
