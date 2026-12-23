package com.example.sparkling.go

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.RemoteViews
import kotlin.math.max
import kotlin.math.roundToInt

// Dibuja el widget "Hoy y ayer". Los anillos son los de Progreso en la app:
// vacío es pendiente, arco es parcial y lleno del color del hábito es hecho.
class HoyWidgetVista(private val context: Context) {
    private val densidad = context.resources.displayMetrics.density

    private fun px(dp: Float) = (dp * densidad).roundToInt()
    private fun nuevo(layout: Int) = RemoteViews(context.packageName, layout)

    fun para(estado: EstadoHoy, acciones: HoyWidget.Acciones, ancho: Float, alto: Float): RemoteViews {
        val total = estado.habitos.size
        val plano = PlanoHoy.para(ancho, alto, total, estado.sinCerrar.isNotEmpty())
        return nuevo(R.layout.widget_hoy).apply {
            cabecera(this, estado, acciones, conCuenta = ancho >= 230)
            pie(this, estado, acciones, plano)

            setViewVisibility(R.id.vacio, if (total == 0) View.VISIBLE else View.GONE)
            setViewVisibility(R.id.lista, if (total == 0) View.GONE else View.VISIBLE)
            removeAllViews(R.id.lista)
            for (fila in 0 until (if (total == 0) 0 else plano.filas)) {
                val vistaFila = nuevo(R.layout.widget_hoy_fila)
                vistaFila.removeAllViews(R.id.fila)
                for (columna in 0 until plano.columnas) {
                    val i = fila * plano.columnas + columna
                    val celda = when {
                        i < plano.mostrados -> habito(estado.habitos[i], acciones)
                        i == plano.mostrados && plano.mostrados < total -> mas(total - plano.mostrados, acciones)
                        // Hueco del mismo ancho, para que la otra columna no se estire.
                        else -> nuevo(R.layout.widget_hoy_celda).apply { setViewVisibility(R.id.celda, View.INVISIBLE) }
                    }
                    anadir(vistaFila, R.id.fila, celda, columna)
                }
                anadir(this, R.id.lista, vistaFila, fila)
            }
            // Con pocos hábitos las filas no se estiran sin límite.
            val usado = plano.altoFila * plano.filas
            val disponible = alto - 2 * PlanoHoy.MARGEN - PlanoHoy.CABECERA - PlanoHoy.HUECO -
                (if (plano.conPie) PlanoHoy.PIE else 0f)
            setViewPadding(R.id.lista, 0, 0, 0, px(max(0f, disponible - usado)))
        }
    }

    /** Desde Android 12 las celdas se reutilizan entre repintados. Si se crearan
     *  de nuevo, un toque rápido en otro hábito caería en una vista ya quitada
     *  y se perdería. */
    private fun anadir(padre: RemoteViews, id: Int, hija: RemoteViews, posicion: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) padre.addStableView(id, hija, posicion)
        else padre.addView(id, hija)
    }

    private fun colorTexto(rv: RemoteViews, id: Int, color: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rv.setColor(id, "setTextColor", color)
        else rv.setTextColor(id, context.getColor(color))
    }

    private fun cabecera(rv: RemoteViews, e: EstadoHoy, acciones: HoyWidget.Acciones, conCuenta: Boolean) {
        for ((id, elegido) in listOf(R.id.tab_hoy to !e.enAyer, R.id.tab_ayer to e.enAyer)) {
            rv.setInt(id, "setBackgroundResource", if (elegido) R.drawable.widget_hoy_tab else R.drawable.widget_hoy_toque)
            colorTexto(rv, id, if (elegido) R.color.hoy_elegido_texto else R.color.hoy_texto2)
        }
        rv.setOnClickPendingIntent(R.id.tab_hoy, acciones.ver(ayer = false))
        rv.setOnClickPendingIntent(R.id.tab_ayer, acciones.ver(ayer = true))
        rv.setTextViewText(
            R.id.tab_ayer,
            if (!e.ayerSinCerrar) "Ayer" else SpannableString("Ayer ●").apply {
                setSpan(ForegroundColorSpan(AMBAR), 5, 6, 0)
            },
        )
        rv.setContentDescription(R.id.tab_hoy, if (e.enAyer) "Hoy" else "Hoy, elegido")
        rv.setContentDescription(
            R.id.tab_ayer,
            "Ayer" + (if (e.enAyer) ", elegido" else "") + (if (e.ayerSinCerrar) ", sin cerrar" else ""),
        )

        val completo = e.habitos.isNotEmpty() && e.habitos.all { it.completado }
        rv.setViewVisibility(R.id.cuenta, if (conCuenta) View.VISIBLE else View.INVISIBLE)
        rv.setTextViewText(R.id.cuenta, Hoy.cuenta(e.habitos))
        colorTexto(rv, R.id.cuenta, if (completo) R.color.hoy_completo else R.color.hoy_texto)
        rv.setContentDescription(R.id.cuenta, listOf(Hoy.cuenta(e.habitos), "abrir Marco").filter { it.isNotEmpty() }.joinToString())
        rv.setOnClickPendingIntent(R.id.cuenta, acciones.abrir())
    }

    private fun pie(rv: RemoteViews, e: EstadoHoy, acciones: HoyWidget.Acciones, plano: PlanoHoy) {
        rv.setViewVisibility(R.id.pie, if (plano.conPie) View.VISIBLE else View.GONE)
        val primero = e.sinCerrar.firstOrNull() ?: return
        rv.setTextViewText(R.id.pie_texto, Hoy.textoSinCerrar(e.sinCerrar.size))
        rv.setContentDescription(R.id.pie, Hoy.textoSinCerrar(e.sinCerrar.size) + ", abrir el más antiguo")
        rv.setOnClickPendingIntent(R.id.pie, acciones.abrir(primero))
    }

    private fun habito(h: HabitoDelDia, acciones: HoyWidget.Acciones) = nuevo(R.layout.widget_hoy_celda).apply {
        setViewVisibility(R.id.celda, View.VISIBLE)
        setViewVisibility(R.id.anillo, View.VISIBLE)
        setImageViewBitmap(R.id.anillo, anillo(h))
        setTextViewText(R.id.nombre, h.nombre)
        colorTexto(this, R.id.nombre, if (h.completado) R.color.hoy_texto2 else R.color.hoy_texto)
        setViewVisibility(R.id.detalle, if (h.parcial) View.VISIBLE else View.GONE)
        setTextViewText(R.id.detalle, h.avance)
        setContentDescription(R.id.celda, h.descripcion)
        setOnClickPendingIntent(R.id.celda, acciones.marcar(h))
    }

    private fun mas(n: Int, acciones: HoyWidget.Acciones) = nuevo(R.layout.widget_hoy_celda).apply {
        setViewVisibility(R.id.celda, View.VISIBLE)
        setViewVisibility(R.id.anillo, View.GONE)
        setViewVisibility(R.id.detalle, View.GONE)
        setTextViewText(R.id.nombre, "y $n más")
        colorTexto(this, R.id.nombre, R.color.hoy_texto2)
        setContentDescription(R.id.celda, "$n hábitos más, abrir Marco")
        setOnClickPendingIntent(R.id.celda, acciones.abrir())
    }

    /** Solo lo que va del color del hábito; la pista vacía es el fondo de la
     *  vista, que cambia sola entre claro y oscuro. */
    private fun anillo(h: HabitoDelDia): Bitmap {
        val lado = px(ANILLO)
        val bitmap = Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(lado / ANILLO, lado / ANILLO)
        val color = runCatching { Color.parseColor(h.color) }.getOrDefault(0xFFE94560.toInt())
        val pintura = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        if (h.completado) {
            canvas.drawCircle(ANILLO / 2, ANILLO / 2, ANILLO / 2, pintura)
            canvas.drawPath(
                Path().apply { moveTo(8f, 14.5f); lineTo(12.2f, 18.6f); lineTo(20f, 10f) },
                trazo(textoSobre(color)),
            )
        } else if (h.parcial) {
            val r = RectF(1.5f, 1.5f, ANILLO - 1.5f, ANILLO - 1.5f)
            canvas.drawArc(r, -90f, 360f * h.fraccion.coerceIn(0.02, 0.999).toFloat(), false, trazo(color))
        }
        return bitmap
    }

    private fun trazo(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = 3f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /** Mismo criterio que textoSobre en src/lib/colors.ts. */
    private fun textoSobre(fondo: Int) = if (Color.luminance(fondo) > 0.4f) 0xFF1A1420.toInt() else Color.WHITE

    private companion object {
        const val ANILLO = 28f
        const val AMBAR = 0xFFD8A637.toInt()
    }
}
