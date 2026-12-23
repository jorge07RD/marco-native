package com.example.sparkling.go

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Convierte un `Plano` y un `EstadoTomas` en las vistas del widget.
//
// Las zonas del layout ocupan todo el widget y se colocan con padding, que es lo
// único que RemoteViews deja mover en Android 7–11. El agua son dos máscaras
// ALPHA_8 teñidas aparte: así el sistema cambia solo entre claro y oscuro sin
// repintar, y pesan la cuarta parte que un bitmap a color.
class TomasWidgetVista(private val context: Context) {
    private val metrics = context.resources.displayMetrics

    private fun px(dp: Float) = (dp * metrics.density).roundToInt()

    /** El lanzador reutiliza las vistas del dibujo anterior: lo que no se fija
     *  aquí se queda como estaba, aunque el widget haya cambiado de tamaño o de
     *  hábito. Por eso cada dibujo dice qué piezas se ven y cuáles no. */
    private fun lienzo(visibles: Set<Int>) = RemoteViews(context.packageName, R.layout.widget_tomas).apply {
        for (id in PIEZAS) setViewVisibility(id, if (id in visibles) View.VISIBLE else View.GONE)
    }

    fun vacio(): RemoteViews = lienzo(setOf(R.id.linea)).apply {
        val texto = context.getString(R.string.widget_tomas_vacio)
        setContentDescription(R.id.zona_encabezado, texto)
        setTextViewText(R.id.linea, texto)
        setTextViewTextSize(R.id.linea, TypedValue.COMPLEX_UNIT_DIP, 17f)
        val m = px(Plano.MARGEN)
        setViewPadding(R.id.zona_encabezado, m, m, m, m)
    }

    fun para(estado: EstadoTomas, ahora: Calendar, ancho: Float, alto: Float): RemoteViews {
        val c = estado.config
        val minuto = ahora.get(Calendar.HOUR_OF_DAY) * 60 + ahora.get(Calendar.MINUTE) + ahora.get(Calendar.SECOND) / 60.0
        val n = Tomas.tomas(c, estado.valorHoy)
        val plano = Plano.para(ancho, alto)
        val resumen = Tomas.resumen(c, estado.semana, estado.primerRegistro).takeIf { plano.resumen != null }
        val unaLinea = plano.modoEncabezado == ModoEncabezado.UNA_LINEA
        val visibles = buildSet {
            addAll(listOf(R.id.ola_trasera, R.id.ola_delantera, R.id.zona_sumar))
            if (unaLinea) add(R.id.linea) else addAll(listOf(R.id.fila_titulo, R.id.numero))
            if (plano.modoEncabezado != ModoEncabezado.MINIMO) add(R.id.titulo)
            if (resumen != null) add(R.id.zona_resumen)
            if (plano.semana != null) add(R.id.zona_semana)
            if (plano.semanaConNumeros) addAll(NUMEROS)
            if (plano.deshacer != null) add(R.id.zona_deshacer)
        }
        return lienzo(visibles).apply {
            encabezado(this, plano, c, minuto, n, estado.valorHoy)
            agua(this, plano, n / c.meta, Tomas.colorAgua(Tomas.atraso(c, minuto, n)))
            semana(this, plano, estado, resumen)
            botones(this, plano, c, n)
        }
    }

    private fun colocar(rv: RemoteViews, id: Int, p: Plano, caja: Caja) =
        rv.setViewPadding(id, px(caja.izq), px(caja.arr), px(p.ancho - caja.der), px(p.alto - caja.aba))

    // ---- Encabezado

    private fun encabezado(rv: RemoteViews, p: Plano, c: ConfigTomas, minuto: Double, n: Double, valor: Double) {
        colocar(rv, R.id.zona_encabezado, p, p.encabezado)
        rv.setContentDescription(R.id.zona_encabezado, Tomas.descripcion(c, minuto, valor))

        val ritmo = "${Tomas.ritmo(c, minuto, n)}%"
        val cuenta = "${Tomas.numero(n)} de ${c.meta}"
        val unidades = Tomas.plural(c.unidad)
        val ancho = p.encabezado.ancho

        if (p.modoEncabezado == ModoEncabezado.UNA_LINEA) {
            // La frase más larga que quepa sin bajar de 17.
            val opciones = listOf("$cuenta $unidades · $ritmo", "$cuenta · $ritmo", cuenta)
            val texto = opciones.firstOrNull { medir(it, Plano.NUMERO_MIN) <= ancho } ?: cuenta
            rv.setTextViewText(R.id.linea, texto)
            val maximo = min(Plano.NUMERO_BAJO, p.encabezado.alto / Plano.LINEA)
            rv.setTextViewTextSize(R.id.linea, TypedValue.COMPLEX_UNIT_DIP, ajustar(texto, maximo, ancho))
            return
        }

        rv.setTextViewText(R.id.numero, cuenta)
        rv.setTextViewTextSize(R.id.numero, TypedValue.COMPLEX_UNIT_DIP, ajustar(cuenta, p.numeroMax, ancho))
        rv.setTextViewText(R.id.ritmo, if (p.modoEncabezado == ModoEncabezado.COMPLETO) "$ritmo del ritmo" else ritmo)
        when (p.modoEncabezado) {
            ModoEncabezado.COMPLETO -> rv.setTextViewText(R.id.titulo, "${Tomas.mayuscula(unidades)} hoy")
            ModoEncabezado.CORTO -> rv.setTextViewText(R.id.titulo, "Ritmo")
            else -> Unit
        }
    }

    private fun medir(texto: String, tamano: Float, negrita: Boolean = true): Float =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = if (negrita) Typeface.DEFAULT_BOLD else Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = tamano
        }.measureText(texto)

    /** Tamaño más grande, entre 17 y `maximo`, con el que el texto cabe. */
    private fun ajustar(texto: String, maximo: Float, ancho: Float): Float {
        val natural = medir(texto, maximo)
        if (natural <= ancho) return maximo
        return max(Plano.NUMERO_MIN, maximo * ancho / natural * 0.98f)
    }

    // ---- Agua

    private fun agua(rv: RemoteViews, p: Plano, fraccion: Double, color: Int) {
        val v = p.vaso
        val olas = Olas.para(v.alto, p.top, p.low, fraccion)
        val largo = Olas.largo(v.ancho)
        colocar(rv, R.id.ola_trasera, p, v)
        colocar(rv, R.id.ola_delantera, p, v)
        rv.setImageViewBitmap(R.id.ola_trasera, ola(p, -largo, olas.trasera, largo))
        rv.setImageViewBitmap(R.id.ola_delantera, ola(p, -largo + largo / 3, olas.delantera, largo))
        tenir(rv, R.id.ola_trasera, claro = color, oscuro = Tomas.oscurecer(color, 0.18))
        tenir(rv, R.id.ola_delantera, claro = Tomas.oscurecer(color, 0.27), oscuro = color)
    }

    private fun tenir(rv: RemoteViews, id: Int, claro: Int, oscuro: Int) {
        val opaco = 0xFF000000.toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            rv.setColorInt(id, "setColorFilter", claro or opaco, oscuro or opaco)
        } else {
            val noche = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                Configuration.UI_MODE_NIGHT_YES
            rv.setInt(id, "setColorFilter", (if (noche) oscuro else claro) or opaco)
        }
    }

    private fun ola(p: Plano, inicio: Float, y: Float, largo: Float): Bitmap {
        val w = p.vaso.ancho
        val h = p.vaso.alto
        val bitmap = mascara(w, h)
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width / w, bitmap.height / h)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            // Desde Android 12 el lanzador recorta las esquinas; antes, no.
            val radio = context.resources.getDimension(R.dimen.widget_radio) / metrics.density
            canvas.clipPath(Path().apply {
                addRoundRect(RectF(-p.vaso.izq, -p.vaso.arr, w, h), radio, radio, Path.Direction.CW)
            })
        }
        val camino = Path().apply {
            moveTo(inicio, y)
            var x = inicio
            var cresta = -Olas.CRESTA
            while (x < w) {
                quadTo(x + largo / 4, y + cresta, x + largo / 2, y)
                x += largo / 2
                cresta = -cresta
            }
            lineTo(x, h)
            lineTo(inicio, h)
            close()
        }
        canvas.drawPath(camino, Paint(Paint.ANTI_ALIAS_FLAG))
        return bitmap
    }

    private fun mascara(w: Float, h: Float): Bitmap =
        Bitmap.createBitmap(max(1, px(w)), max(1, px(h)), Bitmap.Config.ALPHA_8)
            .apply { density = metrics.densityDpi }

    // ---- Semana

    private fun semana(rv: RemoteViews, p: Plano, estado: EstadoTomas, resumen: String?) {
        val c = estado.config
        if (p.resumen != null && resumen != null) {
            colocar(rv, R.id.zona_resumen, p, p.resumen)
            rv.setTextViewText(R.id.resumen, resumen)
            rv.setTextViewTextSize(R.id.resumen, TypedValue.COMPLEX_UNIT_DIP, if (p.ancho >= 300) 15f else 13f)
        }

        val caja = p.semana ?: return
        colocar(rv, R.id.zona_semana, p, caja)
        estado.semana.forEachIndexed { i, dia ->
            rv.setContentDescription(DIAS[i], Tomas.descripcionDia(c, dia))
            rv.setTextViewText(LETRAS[i], dia.inicial)
            rv.setImageViewBitmap(BARRAS[i], barra(p, dia.tomas / c.meta, hoy = i == estado.semana.lastIndex))
            rv.setInt(BARRAS[i], "setColorFilter", 0xFFFFFFFF.toInt())
            rv.setTextViewText(NUMEROS[i], Tomas.numero(dia.tomas))
        }
    }

    private fun barra(p: Plano, fraccion: Double, hoy: Boolean): Bitmap {
        val w = p.barraAncho
        val h = p.barraAlto
        val bitmap = mascara(w, h)
        val canvas = Canvas(bitmap)
        canvas.scale(bitmap.width / w, bitmap.height / h)
        val radio = min(9f, w / 2)
        val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = (255 * 0.25f).roundToInt() }
        canvas.drawRoundRect(RectF(0f, 0f, w, h), radio, radio, pintura)
        if (fraccion > 0) {
            val alto = h * fraccion.coerceIn(0.12, 1.0).toFloat()
            // El relleno sustituye a la pista en vez de sumarse a ella: así el
            // 55 % es 55 % y no 66 %.
            pintura.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC)
            pintura.alpha = if (hoy) 255 else (255 * 0.55f).roundToInt()
            canvas.drawRoundRect(RectF(0f, h - alto, w, h), radio, radio, pintura)
        }
        return bitmap
    }

    // ---- Botones

    private fun botones(rv: RemoteViews, p: Plano, c: ConfigTomas, n: Double) {
        p.deshacer?.let { colocar(rv, R.id.zona_deshacer, p, it) }
        // Sin tomas se oculta, pero el de sumar no se mueve de sitio.
        rv.setViewVisibility(R.id.deshacer, if (n > 0) View.VISIBLE else View.INVISIBLE)
        colocar(rv, R.id.zona_sumar, p, p.sumar)
        rv.setContentDescription(R.id.sumar, Tomas.textoSumar(c))
        val palabra = Tomas.mayuscula(c.unidad)
        val cabe = 20 + 6 + medir(palabra, 15f, negrita = false) + 2 * 12 <= p.sumar.ancho
        rv.setTextViewText(R.id.sumar_texto, palabra)
        rv.setViewVisibility(R.id.sumar_texto, if (cabe) View.VISIBLE else View.GONE)
    }

    private companion object {
        val DIAS = listOf(R.id.dia1, R.id.dia2, R.id.dia3, R.id.dia4, R.id.dia5, R.id.dia6, R.id.dia7)
        val NUMEROS = listOf(R.id.num1, R.id.num2, R.id.num3, R.id.num4, R.id.num5, R.id.num6, R.id.num7)
        val BARRAS = listOf(R.id.barra1, R.id.barra2, R.id.barra3, R.id.barra4, R.id.barra5, R.id.barra6, R.id.barra7)
        /** Todo lo que unas veces se ve y otras no (ver `lienzo`). */
        val PIEZAS = NUMEROS + listOf(
            R.id.ola_trasera, R.id.ola_delantera, R.id.fila_titulo, R.id.titulo, R.id.numero, R.id.linea,
            R.id.zona_resumen, R.id.zona_semana, R.id.zona_deshacer, R.id.zona_sumar,
        )
        val LETRAS = listOf(R.id.letra1, R.id.letra2, R.id.letra3, R.id.letra4, R.id.letra5, R.id.letra6, R.id.letra7)
    }
}
