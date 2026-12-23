package com.example.sparkling.go

import kotlin.math.max
import kotlin.math.min

// Dónde va cada pieza del widget de tomas para un tamaño dado. Todo en dp y sin
// Android, para probarlo en la JVM. `TomasWidgetVista` lo convierte en vistas.

data class Caja(val izq: Float, val arr: Float, val der: Float, val aba: Float) {
    val ancho get() = der - izq
    val alto get() = aba - arr
}

enum class ModoWidget { BAJO, MEDIANO, GRANDE }

enum class ModoEncabezado {
    /** "Potes hoy" y "85% del ritmo". */
    COMPLETO,

    /** "Ritmo" y "85%". */
    CORTO,

    /** Gota y "85%". */
    MINIMO,

    /** Sin alto para dos filas: "3 de 5 potes · 85%". */
    UNA_LINEA,
}

data class Plano(
    val ancho: Float,
    val alto: Float,
    val modo: ModoWidget,
    val encabezado: Caja,
    val modoEncabezado: ModoEncabezado,
    /** Tamaño de "3 de 5" antes de encogerlo para que quepa a lo ancho. */
    val numeroMax: Float,
    val resumen: Caja?,
    val semana: Caja?,
    val semanaConNumeros: Boolean,
    val barraAncho: Float,
    val barraAlto: Float,
    val vaso: Caja,
    /** Límite del agua bajo los textos y altura mínima, dentro del vaso. */
    val top: Float,
    val low: Float,
    /** null cuando solo cabe el botón de sumar (ver `bajo`). */
    val deshacer: Caja?,
    val sumar: Caja,
) {
    companion object {
        const val MARGEN = 16f
        const val FILA_TITULO = 20f
        const val HUECO_TITULO = 6f
        const val NUMERO = 34f
        const val NUMERO_BAJO = 28f
        const val NUMERO_MIN = 17f
        /** Alto de línea de Roboto sin el relleno extra de la fuente. */
        const val LINEA = 1.18f
        private const val ETIQUETA = 13f * LINEA
        private const val HUECO_ETIQUETA = 6f
        private const val HUECO_NUMERO = 4f

        fun para(w: Float, h: Float): Plano = when {
            h < 160 && w >= 240 -> bajo(w, h)
            // Estrecho y de una sola celda de alto (2×1): encabezado y botones
            // no caben uno encima del otro.
            h < 110 -> bajo(w, h)
            h < 280 -> mediano(w, h)
            else -> grande(w, h)
        }

        private fun margenTexto(w: Float, h: Float) = MARGEN + if (w >= 150 && h >= 130) 4 else 0

        private fun modoEncabezado(ancho: Float, alto: Float) = when {
            alto < 62 -> ModoEncabezado.UNA_LINEA
            ancho >= 230 -> ModoEncabezado.COMPLETO
            ancho >= 120 -> ModoEncabezado.CORTO
            else -> ModoEncabezado.MINIMO
        }

        private fun numeroMax(alto: Float) =
            if (alto >= FILA_TITULO + HUECO_TITULO + NUMERO * LINEA) NUMERO else NUMERO_BAJO

        private fun altoEncabezado(modo: ModoEncabezado, numero: Float) =
            if (modo == ModoEncabezado.UNA_LINEA) numero * LINEA
            else FILA_TITULO + HUECO_TITULO + numero * LINEA

        /** Botones de izquierda a derecha: círculo de deshacer y píldora. */
        private fun botones(izq: Float, der: Float, aba: Float, alto: Float, w: Float): Pair<Caja, Caja> {
            val separacion = if (w < 150) 8f else 12f
            val arr = aba - alto
            return Caja(izq, arr, izq + alto, aba) to Caja(izq + alto + separacion, arr, der, aba)
        }

        private fun bajo(w: Float, h: Float): Plano {
            val soloSumar = w < 240
            val zona = if (soloSumar) 40f else if (w >= 340) 144f else 92f
            val vaso = Caja(w - zona - 2 * MARGEN, 0f, w, h)
            val mt = margenTexto(w, h)
            // En una sola celda de alto no caben los márgenes de 16.
            val my = min(mt, max(4f, (h - 40) / 2))
            val encabezado = Caja(mt, my, vaso.izq - 8, h - my)
            val modo = modoEncabezado(encabezado.ancho, encabezado.alto)
            val abajo = h - min(MARGEN, my)
            val (deshacer, sumar) =
                if (soloSumar) null to Caja(w - MARGEN - 40, abajo - 40, w - MARGEN, abajo)
                else botones(w - MARGEN - zona, w - MARGEN, abajo, 40f, w)
            return Plano(
                w, h, ModoWidget.BAJO, encabezado, modo, numeroMax(encabezado.alto),
                resumen = null, semana = null, semanaConNumeros = false, barraAncho = 10f, barraAlto = 0f,
                vaso = vaso, top = 2f, low = h * 0.25f, deshacer = deshacer, sumar = sumar,
            )
        }

        private fun mediano(w: Float, h: Float): Plano {
            val mt = margenTexto(w, h)
            val conSemana = w >= 300
            val der = if (conSemana) w - MARGEN - 148 - MARGEN else w - MARGEN
            val (deshacer, sumar) = botones(MARGEN, der, h - MARGEN, 40f, w)
            val encabezado = Caja(mt, mt, if (conSemana) der else w - mt, sumar.arr - 8)
            val modo = modoEncabezado(encabezado.ancho, encabezado.alto)
            val numero = numeroMax(encabezado.alto)
            val semana = if (conSemana) Caja(w - MARGEN - 148, mt, w - MARGEN, h - MARGEN) else null
            return Plano(
                w, h, ModoWidget.MEDIANO, encabezado, modo, numero,
                resumen = null, semana = semana, semanaConNumeros = false, barraAncho = 14f,
                barraAlto = semana?.let { it.alto - ETIQUETA - HUECO_ETIQUETA } ?: 0f,
                vaso = Caja(0f, 0f, w, h),
                top = encabezado.arr + altoEncabezado(modo, numero) + 4, low = 80f,
                deshacer = deshacer, sumar = sumar,
            )
        }

        private fun grande(w: Float, h: Float): Plano {
            val mt = margenTexto(w, h)
            val alto = if (w < 150) 40f else 44f
            val altoEnc = FILA_TITULO + HUECO_TITULO + NUMERO * LINEA
            val encabezado = Caja(mt, mt, w - mt, mt + altoEnc)
            var y = encabezado.aba
            val resumen = if (w >= 250 && h >= 360) {
                Caja(mt, y + 6, w - mt, y + 26).also { y = it.aba }
            } else {
                null
            }
            y += 16
            val low = alto + 24
            val resto = h - y - 12
            val altoVaso = max(low + 36, max(resto * 0.5f, resto - 180))
            val semana = Caja(MARGEN, y, w - MARGEN, h - altoVaso - 12)
            val sinNumeros = semana.alto - ETIQUETA - HUECO_ETIQUETA
            val conNumeros = sinNumeros - ETIQUETA - HUECO_NUMERO
            val caben = conNumeros >= 40 && semana.ancho / 7 >= 22
            val (deshacer, sumar) = botones(MARGEN, w - MARGEN, h - MARGEN, alto, w)
            return Plano(
                w, h, ModoWidget.GRANDE, encabezado, modoEncabezado(encabezado.ancho, 62f), NUMERO,
                resumen = resumen, semana = semana, semanaConNumeros = caben, barraAncho = 16f,
                barraAlto = if (caben) conNumeros else sinNumeros,
                vaso = Caja(0f, h - altoVaso, w, h), top = 8f, low = low,
                deshacer = deshacer, sumar = sumar,
            )
        }
    }
}

/** Superficie del agua dentro de un vaso de `h` dp de alto. */
data class Olas(val trasera: Float, val delantera: Float) {
    companion object {
        const val CRESTA = 13f

        fun para(h: Float, top: Float, low: Float, fraccion: Double): Olas {
            val base = h - max(8f, min(low, h - top - 27))
            val y = base - min(1.0, fraccion).toFloat() * max(0f, base - top - 7)
            return Olas(trasera = y, delantera = min(h - 5, y + 16))
        }

        fun largo(w: Float) = max(100f, w / 1.5f)
    }
}
