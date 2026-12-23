package com.example.sparkling.go

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Lógica del widget de tomas ("potes de agua"), sin nada de Android para poder
// probarla en la JVM (ver TomasLogicaTest). Una toma es una unidad fija de la
// meta de un hábito: un pote son 0,6 de los 3 litros.
//
// El widget no guarda ningún contador propio. Las tomas salen de
// `progreso_habitos.valor`, el mismo dato que enseña la app.

/** Cómo se reparte la meta de un hábito a lo largo del día. */
data class ConfigTomas(
    val habitoId: Long,
    val nombre: String,
    val unidadHabito: String,
    val metaHabito: Double,
    /** Nombre de una toma, en singular: "pote". */
    val unidad: String,
    /** Cuánto suma cada toma, en la unidad del hábito: 0.6 (litros). */
    val cantidad: Double,
    val desdeMin: Int,
    val hastaMin: Int,
) {
    /** Tomas que hacen falta para llegar a la meta. */
    val meta: Int = ceil(metaHabito / cantidad - 1e-6).toInt().coerceIn(1, Tomas.MAXIMO)

    companion object {
        const val DESDE = 7 * 60
        const val HASTA = 21 * 60

        /** Rellena con valores por defecto lo que el hábito no tenga configurado.
         *  Los mismos valores están en src/lib/tomas.ts, para el formulario. */
        fun de(
            habitoId: Long,
            nombre: String,
            unidadHabito: String,
            metaHabito: Double,
            unidad: String?,
            cantidad: Double?,
            desde: String?,
            hasta: String?,
        ): ConfigTomas {
            val cantidadBase = when (unidadHabito.trim().lowercase()) {
                "litros", "litro", "l" -> 0.6
                "mililitros", "ml" -> 600.0
                else -> if (metaHabito <= 12) 1.0 else metaHabito / 5
            }
            val desdeMin = Tomas.minutos(desde) ?: DESDE
            val hastaMin = Tomas.minutos(hasta) ?: HASTA
            val horarioValido = hastaMin > desdeMin
            return ConfigTomas(
                habitoId = habitoId,
                nombre = nombre,
                unidadHabito = unidadHabito,
                metaHabito = metaHabito,
                unidad = unidad?.trim()?.takeIf { it.isNotEmpty() }
                    ?: if (Tomas.esLiquido(unidadHabito)) "pote" else "toma",
                cantidad = cantidad?.takeIf { it > 0 } ?: cantidadBase,
                desdeMin = if (horarioValido) desdeMin else DESDE,
                hastaMin = if (horarioValido) hastaMin else HASTA,
            )
        }
    }
}

/** Un día de la semana del widget. */
data class DiaTomas(val nombre: String, val inicial: String, val tomas: Double)

object Tomas {
    const val MAXIMO = 99
    const val DIAS_HISTORIAL = 60
    const val REFRESCO_MIN = 40

    private val COLORES = listOf(
        0.00 to 0x1257C2, 0.03 to 0x2A4CC6, 0.06 to 0x4A41C6, 0.09 to 0x6E38BC,
        0.12 to 0x9230A8, 0.15 to 0xB02A8A, 0.18 to 0xC82866, 0.21 to 0xD7263D,
        0.40 to 0xB81F30, 0.60 to 0x8C1725, 0.80 to 0x65101A, 1.00 to 0x4A0A10,
    )

    fun esLiquido(unidad: String): Boolean =
        unidad.trim().lowercase() in setOf("litros", "litro", "l", "mililitros", "ml")

    /** "07:30" → 450. */
    fun minutos(hora: String?): Int? {
        val partes = hora?.trim()?.split(':') ?: return null
        val h = partes.getOrNull(0)?.toIntOrNull() ?: return null
        val m = partes.getOrNull(1)?.toIntOrNull() ?: return null
        return if (h in 0..23 && m in 0..59) h * 60 + m else null
    }

    /** Tomas que ya tocaban a esta hora, repartidas por igual en el horario. */
    fun debido(c: ConfigTomas, minutoDelDia: Double): Double =
        c.meta * ((minutoDelDia - c.desdeMin) / (c.hastaMin - c.desdeMin)).coerceIn(0.0, 1.0)

    fun atraso(c: ConfigTomas, minutoDelDia: Double, n: Double): Double =
        ((debido(c, minutoDelDia) - n) / c.meta).coerceIn(0.0, 1.0)

    /** % de lo tomado contra lo que tocaba. Con menos de media toma debida
     *  devuelve 100: si no, a primera hora saltaría entre 0 % y 999 %. */
    fun ritmo(c: ConfigTomas, minutoDelDia: Double, n: Double): Int {
        val debido = debido(c, minutoDelDia)
        return if (debido < 0.5) 100 else min(999, (100 * n / debido).roundToInt())
    }

    /** Color del agua (0xRRGGBB) según el atraso, de 0 a 1. */
    fun colorAgua(atraso: Double): Int {
        val a = atraso.coerceIn(0.0, 1.0)
        val i = COLORES.indexOfLast { it.first <= a }.coerceIn(0, COLORES.size - 2)
        val (a0, c0) = COLORES[i]
        val (a1, c1) = COLORES[i + 1]
        val t = (a - a0) / (a1 - a0)
        return canales(c0).zip(canales(c1)) { x, y -> (x + (y - x) * t).roundToInt() }.aColor()
    }

    fun oscurecer(color: Int, fraccion: Double): Int =
        canales(color).map { (it * (1 - fraccion)).roundToInt() }.aColor()

    private fun canales(c: Int) = listOf(c shr 16 and 0xFF, c shr 8 and 0xFF, c and 0xFF)
    private fun List<Int>.aColor() = (this[0] shl 16) or (this[1] shl 8) or this[2]

    /** Valor del hábito tras sumar (o quitar, con -1) una toma. */
    fun nuevoValor(c: ConfigTomas, valor: Double, delta: Int): Double {
        if (delta > 0 && valor / c.cantidad >= MAXIMO) return valor
        val nuevo = max(0.0, valor + delta * c.cantidad)
        // 0,6 × 5 en coma flotante puede quedarse en 2,9999999999999996 y dejar
        // la meta sin cumplir por nada.
        return redondear(nuevo, 10_000.0)
    }

    fun tomas(c: ConfigTomas, valor: Double): Double =
        min(MAXIMO.toDouble(), redondear(valor / c.cantidad, 100.0))

    private fun redondear(v: Double, escala: Double) = floor(v * escala + 0.5) / escala

    /** 3 → "3", 3.75 → "3,8". Con coma, como el resto de la app. */
    fun numero(v: Double, decimales: Int = 1): String {
        val escala = if (decimales == 1) 10.0 else 100.0
        val r = redondear(v, escala)
        if (abs(r - floor(r)) < 1e-9) return r.toInt().toString()
        return r.toString().replace('.', ',')
    }

    fun plural(unidad: String): String = when {
        unidad.isEmpty() -> unidad
        unidad.last().lowercaseChar() in "aeiouáéíóú" -> unidad + "s"
        unidad.last().lowercaseChar() == 'z' -> unidad.dropLast(1) + "ces"
        unidad.last().lowercaseChar() == 's' -> unidad
        else -> unidad + "es"
    }

    fun mayuscula(s: String): String = s.replaceFirstChar { it.uppercaseChar() }

    private fun articulo(unidad: String) = if (unidad.endsWith("a")) "una" else "un"

    fun textoSumar(c: ConfigTomas) = "Sumar ${articulo(c.unidad)} ${c.unidad}"

    /** Lo que lee TalkBack en el encabezado. */
    fun descripcion(c: ConfigTomas, minutoDelDia: Double, valor: Double): String {
        val n = tomas(c, valor)
        val falta = debido(c, minutoDelDia) - n
        val estado = when {
            n >= c.meta -> "meta cumplida"
            falta >= 0.5 -> {
                val f = numero(falta)
                "vas atrasado $f ${if (f == "1") c.unidad else plural(c.unidad)}"
            }
            else -> "vas al día"
        }
        val deQue = if (c.nombre.contains("agua", ignoreCase = true)) " de agua" else ""
        val unidades = if (c.meta == 1) c.unidad else plural(c.unidad)
        return "${numero(n)} de ${c.meta} $unidades$deQue hoy, " +
            "${numero(valor, 2)} de ${numero(c.metaHabito, 2)} ${c.unidadHabito}, " +
            "al ${ritmo(c, minutoDelDia, n)}% del ritmo, $estado"
    }

    fun descripcionDia(c: ConfigTomas, dia: DiaTomas): String {
        if (dia.tomas <= 0) return "${dia.nombre}, sin registro"
        val n = numero(dia.tomas)
        return "${dia.nombre}, $n ${if (n == "1") c.unidad else plural(c.unidad)}"
    }

    /** "Prom. 3,8 al día · 2 de 7 en meta", contando desde el primer registro.
     *  Los días van del más antiguo a hoy; `primerRegistro` es cuántos días
     *  atrás está el primero con tomas, o null si no hay ninguno. */
    fun resumen(c: ConfigTomas, semana: List<DiaTomas>, primerRegistro: Int?): String? {
        if (primerRegistro == null) return null
        val dias = semana.takeLast(min(semana.size, primerRegistro + 1))
        if (dias.size < 2) return null
        val enMeta = dias.count { it.tomas >= c.meta }
        return "Prom. ${numero(dias.sumOf { it.tomas } / dias.size)} al día · $enMeta de ${dias.size} en meta"
    }

    /** Minutos que faltan para el próximo refresco: cada 40 min dentro del
     *  horario y, fuera de él, justo después de medianoche. */
    fun minutosHastaRefresco(configs: List<ConfigTomas>, minutoDelDia: Int): Int {
        val medianoche = 24 * 60 - minutoDelDia
        return configs.mapNotNull { c ->
            (c.desdeMin..c.hastaMin step REFRESCO_MIN).plus(c.hastaMin)
                .firstOrNull { it > minutoDelDia }
                ?.minus(minutoDelDia)
        }.plus(medianoche).min()
    }
}
