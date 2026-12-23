package com.example.sparkling.go

import android.content.Context
import java.util.Calendar

// Lectura y marcado de los hábitos de un día para el widget "Hoy y ayer". Con su
// propia conexión por lo mismo que TomasRepositorio.
class HoyRepositorio(context: Context) {
    private val helper = MarcoDbHelper(context.applicationContext)

    fun cerrar() = helper.close()

    /** Los hábitos del día, sin los ocultos. Mirar no crea el registro: si aún
     *  no existe, se enseñan los que le tocarían. */
    fun habitos(dia: Calendar): List<HabitoDelDia> {
        val db = helper.readableDatabase
        val fecha = RegistroDiario.fechaISO(dia)
        val registro = db.rawQuery("SELECT id FROM registros WHERE fecha = ?", arrayOf(fecha))
            .use { if (it.moveToFirst()) it.getLong(0) else null }
        val columnas = "h.id, h.nombre, h.color, h.meta_diaria, h.unidad_medida, h.dias, h.marcado_por_defecto"
        val cursor = if (registro != null) {
            db.rawQuery(
                """
                SELECT $columnas, p.valor, p.completado FROM progreso_habitos p
                JOIN habitos h ON h.id = p.habito_id
                WHERE p.registro_id = ? AND h.oculto = 0 ORDER BY p.id
                """.trimIndent(),
                arrayOf(registro.toString()),
            )
        } else {
            db.rawQuery(
                "SELECT $columnas, 0, 0 FROM habitos h WHERE h.activo = 1 AND h.oculto = 0 ORDER BY h.id", null,
            )
        }
        val letra = RegistroDiario.letra(dia)
        return cursor.use { c ->
            val lista = mutableListOf<HabitoDelDia>()
            while (c.moveToNext()) {
                if (registro == null && letra !in RegistroDiario.dias(c.getString(5))) continue
                val porDefecto = registro == null && c.getInt(6) == 1
                lista += HabitoDelDia(
                    id = c.getLong(0),
                    nombre = c.getString(1),
                    color = c.getString(2),
                    meta = c.getDouble(3),
                    unidad = c.getString(4),
                    valor = if (porDefecto) c.getDouble(3) else c.getDouble(7),
                    completado = porDefecto || c.getInt(8) == 1,
                )
            }
            lista
        }
    }

    /** Lleva el hábito a hecho o pendiente. Dice el estado final y no "alterna",
     *  para que un doble toque no se deshaga solo. */
    fun marcar(habitoId: Long, dia: Calendar, hecho: Boolean) {
        val db = helper.writableDatabase
        val meta = db.rawQuery("SELECT meta_diaria FROM habitos WHERE id = ?", arrayOf(habitoId.toString()))
            .use { if (it.moveToFirst()) it.getDouble(0) else return }
        RegistroDiario.escribir(db, dia, habitoId) { _, completado ->
            // Mismos valores que toggleProgreso en src/api/registros.ts.
            if (completado == hecho) null else (if (hecho) meta else 0.0) to hecho
        }
    }

    /** Estado de los días anteriores a ayer, desde el primero registrado.
     *
     *  Un día está repasado si se tocó algún hábito (`updated_at`), aunque se
     *  dejara sin hacer. No cuentan los de `aparte`: el agua se suma durante el
     *  día desde su propio widget, y eso no es haber repasado los demás. */
    fun revision(ahora: Calendar, aparte: Set<Long>): List<DiaRevisado> {
        val db = helper.readableDatabase
        val primero = db.rawQuery("SELECT MIN(fecha) FROM registros", null)
            .use { if (it.moveToFirst() && !it.isNull(0)) it.getString(0) else return emptyList() }
        val fuera = aparte.joinToString(",").ifEmpty { "-1" }
        val tocados = db.rawQuery(
            """
            SELECT r.fecha, MAX(p.updated_at IS NOT NULL) FROM registros r
            JOIN progreso_habitos p ON p.registro_id = r.id
            WHERE p.habito_id NOT IN ($fuera) AND r.fecha >= ? GROUP BY r.fecha
            """.trimIndent(),
            arrayOf(RegistroDiario.fechaISO(RegistroDiario.haceDias(ahora, Hoy.DIAS_ATRAS))),
        ).use { c -> generateSequence { if (c.moveToNext()) c.getString(0) to (c.getInt(1) == 1) else null }.toMap() }
        val conRegistro = db.rawQuery("SELECT fecha FROM registros", null)
            .use { c -> generateSequence { if (c.moveToNext()) c.getString(0) else null }.toSet() }
        val letras = db.rawQuery("SELECT dias FROM habitos WHERE activo = 1 AND oculto = 0 AND id NOT IN ($fuera)", null)
            .use { c -> generateSequence { if (c.moveToNext()) RegistroDiario.dias(c.getString(0)) else null }.flatten().toSet() }

        return (1..Hoy.DIAS_ATRAS).map { RegistroDiario.haceDias(ahora, it) }.mapNotNull { dia ->
            val fecha = RegistroDiario.fechaISO(dia)
            if (fecha < primero) return@mapNotNull null
            val sinRegistro = if (fecha !in conRegistro && RegistroDiario.letra(dia) in letras) false else null
            DiaRevisado(fecha, tocados[fecha] ?: sinRegistro)
        }
    }
}
