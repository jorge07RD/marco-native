package com.example.sparkling.go

import kotlin.math.floor
import kotlin.math.max

// Lógica del widget "Hoy y ayer", sin Android para probarla en la JVM.

data class HabitoDelDia(
    val id: Long,
    val nombre: String,
    val color: String,
    val meta: Double,
    val unidad: String,
    val valor: Double,
    val completado: Boolean,
) {
    /** Empezado pero sin llegar a la meta. */
    val parcial get() = !completado && valor > 0

    /** Parte de la meta hecha, para el arco del anillo. */
    val fraccion get() = if (completado) 1.0 else if (meta > 0) (valor / meta).coerceIn(0.0, 1.0) else 0.0

    val avance get() = "${Tomas.numero(valor, 2)} de ${Tomas.numero(meta, 2)} $unidad"

    /** Lo que lee TalkBack. */
    val descripcion get() = "$nombre, " + when {
        completado -> "hecho"
        parcial -> avance
        else -> "pendiente"
    }
}

/** Un día y si alguien lo repasó: `null` si ese día no tocaba ningún hábito. */
data class DiaRevisado(val fecha: String, val revisado: Boolean?)

/** Cuántos hábitos caben y en qué rejilla. Medidas en dp. */
data class PlanoHoy(val columnas: Int, val filas: Int, val mostrados: Int, val conPie: Boolean, val altoFila: Float) {
    companion object {
        const val MARGEN = 12f
        const val CABECERA = 40f
        const val PIE = 40f
        const val HUECO = 4f
        /** Alto mínimo de una fila, que es también el área del toque. */
        const val FILA_MIN = 42f
        const val FILA_MAX = 60f
        private const val DOS_COLUMNAS = 260f

        fun para(w: Float, h: Float, total: Int, hayPendientes: Boolean): PlanoHoy {
            val libre = h - 2 * MARGEN - CABECERA - HUECO
            // Los hábitos van antes: el aviso solo sale si deja tres filas.
            val conPie = hayPendientes && libre - PIE >= 3 * FILA_MIN
            val alto = if (conPie) libre - PIE else libre
            val filasMax = max(1, floor(alto / FILA_MIN).toInt())
            val columnas = if (total <= filasMax || w < DOS_COLUMNAS) 1 else 2
            val caben = filasMax * columnas
            // Si no caben todos, la última casilla es "y 3 más".
            val mostrados = if (total <= caben) total else caben - 1
            val casillas = if (total <= caben) total else caben
            val filas = max(1, (casillas + columnas - 1) / columnas)
            return PlanoHoy(columnas, filas, mostrados, conPie, (alto / filas).coerceAtMost(FILA_MAX))
        }
    }
}

object Hoy {
    /** Días hacia atrás en los que se busca alguno sin cerrar. */
    const val DIAS_ATRAS = 30

    /** Fechas sin repasar, de la más antigua a la más reciente. */
    fun sinCerrar(dias: List<DiaRevisado>): List<String> =
        dias.filter { it.revisado == false }.map { it.fecha }.sorted()

    fun textoSinCerrar(n: Int): String = if (n == 1) "1 día sin cerrar" else "$n días sin cerrar"

    fun cuenta(habitos: List<HabitoDelDia>): String {
        val hechos = habitos.count { it.completado }
        return when {
            habitos.isEmpty() -> ""
            hechos == habitos.size -> "Día completo"
            else -> "$hechos de ${habitos.size}"
        }
    }
}
