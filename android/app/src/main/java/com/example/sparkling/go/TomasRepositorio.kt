package com.example.sparkling.go

import android.content.Context
import android.database.Cursor
import java.util.Calendar

data class HabitoTomas(val config: ConfigTomas, val color: String)

/** Lo que pinta el widget: el valor de hoy y los últimos 7 días (hoy al final). */
data class EstadoTomas(
    val config: ConfigTomas,
    val valorHoy: Double,
    val semana: List<DiaTomas>,
    /** Días atrás del primer registro con tomas (60 como mucho), o null. */
    val primerRegistro: Int?,
)

// Lectura y escritura de las tomas sobre marco.db. Usa su propio helper, y por
// tanto su propia conexión, a propósito: NativeDatabaseModule lee
// last_insert_rowid() después de cada INSERT, y con la conexión compartida un
// toque en el widget podría colarse en medio y devolverle el id equivocado.
class TomasRepositorio(context: Context) {
    private val helper = MarcoDbHelper(context.applicationContext)

    fun cerrar() = helper.close()

    /** Hábitos que puede mostrar un widget. Los ocultos se quedan fuera: la
     *  pantalla de inicio la ve cualquiera. */
    fun habitos(): List<HabitoTomas> =
        helper.readableDatabase
            .rawQuery("SELECT * FROM habitos WHERE activo = 1 AND oculto = 0 ORDER BY id", null)
            .use { c -> generateSequence { if (c.moveToNext()) leerHabito(c) else null }.toList() }
            .sortedByDescending { esDeAgua(it.config) }

    /** El hábito elegido o, si el widget no tiene ninguno, el primero de agua. */
    fun habito(id: Long?): ConfigTomas? {
        val todos = habitos().map { it.config }
        return if (id != null) todos.find { it.habitoId == id } else todos.firstOrNull(::esDeAgua)
    }

    private fun esDeAgua(c: ConfigTomas) =
        Tomas.esLiquido(c.unidadHabito) || c.nombre.contains("agua", ignoreCase = true)

    private fun leerHabito(c: Cursor): HabitoTomas {
        fun col(nombre: String) = c.getColumnIndexOrThrow(nombre)
        fun texto(nombre: String) = col(nombre).let { if (c.isNull(it)) null else c.getString(it) }
        return HabitoTomas(
            ConfigTomas.de(
                habitoId = c.getLong(col("id")),
                nombre = c.getString(col("nombre")),
                unidadHabito = c.getString(col("unidad_medida")),
                metaHabito = c.getDouble(col("meta_diaria")),
                unidad = texto("toma_unidad"),
                cantidad = col("toma_cantidad").let { if (c.isNull(it)) null else c.getDouble(it) },
                desde = texto("toma_desde"),
                hasta = texto("toma_hasta"),
            ),
            color = c.getString(col("color")),
        )
    }

    fun estado(config: ConfigTomas, ahora: Calendar): EstadoTomas {
        val fechas = (0 until Tomas.DIAS_HISTORIAL).map { RegistroDiario.haceDias(ahora, it) }
        val valores = helper.readableDatabase.rawQuery(
            """
            SELECT r.fecha, p.valor FROM progreso_habitos p
            JOIN registros r ON r.id = p.registro_id
            WHERE p.habito_id = ? AND r.fecha BETWEEN ? AND ?
            """.trimIndent(),
            arrayOf(config.habitoId.toString(), RegistroDiario.fechaISO(fechas.last()), RegistroDiario.fechaISO(fechas.first())),
        ).use { c ->
            generateSequence { if (c.moveToNext()) c.getString(0) to c.getDouble(1) else null }.toMap()
        }
        val semana = fechas.take(7).reversed().map { dia ->
            DiaTomas(DIAS[dia.get(Calendar.DAY_OF_WEEK) - 1], RegistroDiario.letra(dia), Tomas.tomas(config, valores[RegistroDiario.fechaISO(dia)] ?: 0.0))
        }
        return EstadoTomas(
            config = config,
            valorHoy = valores[RegistroDiario.fechaISO(fechas.first())] ?: 0.0,
            semana = semana,
            primerRegistro = fechas.indexOfLast { (valores[RegistroDiario.fechaISO(it)] ?: 0.0) > 0 }.takeIf { it >= 0 },
        )
    }

    /** Suma (o quita, con delta -1) una toma al día de hoy. */
    fun cambiar(config: ConfigTomas, ahora: Calendar, delta: Int) =
        RegistroDiario.escribir(helper.writableDatabase, ahora, config.habitoId) { valor, _ ->
            // Mismo criterio que setProgresoValor en src/api/registros.ts.
            Tomas.nuevoValor(config, valor, delta)
                .takeIf { it != valor }
                ?.let { it to (it >= config.metaHabito - 1e-9) }
        }

    private companion object {
        val DIAS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
    }
}
