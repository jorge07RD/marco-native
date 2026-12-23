package com.example.sparkling.go

import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// Reglas del registro de un día que los widgets comparten con la app. Son las
// de src/api/registros.ts y src/lib/date.ts: si cambian allí, cambian aquí.
object RegistroDiario {
    // Índice de Calendar.DAY_OF_WEEK - 1. Mismas letras que src/lib/date.ts.
    private val LETRAS = listOf("D", "L", "M", "X", "J", "V", "S")

    fun letra(dia: Calendar): String = LETRAS[dia.get(Calendar.DAY_OF_WEEK) - 1]

    /** Fecha local, como todayISO en src/lib/date.ts. */
    fun fechaISO(c: Calendar): String = String.format(
        Locale.US, "%04d-%02d-%02d",
        c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
    )

    /** Mediodía de "2026-12-22", o null si no es una fecha. */
    fun parseFecha(fecha: String?): Calendar? {
        val (a, m, d) = Regex("""(\d{4})-(\d{2})-(\d{2})""").matchEntire(fecha ?: "")?.destructured ?: return null
        return Calendar.getInstance().apply {
            clear()
            set(a.toInt(), m.toInt() - 1, d.toInt(), 12, 0)
        }
    }

    fun haceDias(ahora: Calendar, dias: Int): Calendar =
        (ahora.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -dias) }

    /** Mismo formato que Date.toISOString() de JS. */
    fun ahoraISO(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date())

    /** `habitos.dias` ('["L","M"]'). Un JSON inválido es "ningún día". */
    fun dias(json: String): List<String> = try {
        JSONArray(json).let { a -> List(a.length()) { a.optString(it) } }
    } catch (e: JSONException) {
        emptyList()
    }

    /** Id del registro del día. Si la app aún no lo creó, lo crea como
     *  getRegistroPorFecha: con TODOS los hábitos que tocan, porque la app da
     *  por completo un registro que ya existe. */
    fun registroDe(db: SQLiteDatabase, dia: Calendar): Long {
        val fecha = fechaISO(dia)
        db.rawQuery("SELECT id FROM registros WHERE fecha = ?", arrayOf(fecha)).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        db.execSQL(
            "INSERT INTO registros (usuario_id, fecha, created_at) VALUES (1, ?, ?)",
            arrayOf<Any>(fecha, ahoraISO()),
        )
        val registroId = ultimoId(db)
        val letra = letra(dia)
        db.rawQuery("SELECT id, dias, meta_diaria, marcado_por_defecto FROM habitos WHERE activo = 1", null).use { c ->
            while (c.moveToNext()) {
                if (letra !in dias(c.getString(1))) continue
                val marcado = c.getInt(3) == 1
                insertarProgreso(db, registroId, c.getLong(0), if (marcado) c.getDouble(2) else 0.0, marcado)
            }
        }
        return registroId
    }

    /** Escribe el valor de un hábito en un día, creando lo que falte. `cambio`
     *  recibe el valor actual y si estaba completado, y devuelve lo nuevo, o
     *  null para no tocar nada. */
    fun escribir(
        db: SQLiteDatabase,
        dia: Calendar,
        habitoId: Long,
        cambio: (valor: Double, completado: Boolean) -> Pair<Double, Boolean>?,
    ) {
        db.beginTransaction()
        try {
            val registroId = registroDe(db, dia)
            val fila = db.rawQuery(
                "SELECT id, valor, completado FROM progreso_habitos WHERE registro_id = ? AND habito_id = ?",
                arrayOf(registroId.toString(), habitoId.toString()),
            ).use { c -> if (c.moveToFirst()) Triple(c.getLong(0), c.getDouble(1), c.getInt(2) == 1) else null }
                // Ese día no estaba entre los del hábito, pero se está haciendo.
                ?: Triple(insertarProgreso(db, registroId, habitoId, 0.0, false), 0.0, false)

            cambio(fila.second, fila.third)?.let { (valor, completado) ->
                db.execSQL(
                    "UPDATE progreso_habitos SET valor = ?, completado = ?, updated_at = ? WHERE id = ?",
                    arrayOf<Any>(valor, if (completado) 1 else 0, ahoraISO(), fila.first),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun insertarProgreso(
        db: SQLiteDatabase, registro: Long, habito: Long, valor: Double, completado: Boolean,
    ): Long {
        db.execSQL(
            "INSERT INTO progreso_habitos (registro_id, habito_id, valor, completado, created_at) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any>(registro, habito, valor, if (completado) 1 else 0, ahoraISO()),
        )
        return ultimoId(db)
    }

    private fun ultimoId(db: SQLiteDatabase): Long =
        db.rawQuery("SELECT last_insert_rowid()", null).use { it.moveToFirst(); it.getLong(0) }
}
