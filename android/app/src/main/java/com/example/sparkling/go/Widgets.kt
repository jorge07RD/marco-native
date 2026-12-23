package com.example.sparkling.go

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import java.util.Calendar
import java.util.concurrent.Executors

// Lo común a los widgets: repintado, refresco programado y tamaños. Se repintan
// siempre todos juntos, porque marcar algo en uno puede cambiar el otro.
object Widgets {
    const val ACCION_REFRESCAR = "com.example.sparkling.go.WIDGETS_REFRESCAR"
    const val BANDERAS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private const val TAG = "Widgets"
    private const val ESPERA_MS = 400L
    private const val MARGEN_ALARMA_MS = 10 * 60 * 1000L

    private val hilo = Executors.newSingleThreadExecutor()
    private val principal = Handler(Looper.getMainLooper())

    /** SQLite y el dibujo fuera del hilo principal, con el receptor vivo hasta
     *  que terminen. Un solo hilo: dos toques seguidos se aplican en orden. */
    fun enSegundoPlano(receptor: AppWidgetProvider, tarea: () -> Unit) {
        val pendiente = receptor.goAsync()
        hilo.execute {
            try {
                tarea()
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo actualizar el widget", e)
            } finally {
                // null si onReceive no viene de un broadcast real.
                pendiente?.finish()
            }
        }
    }

    fun pintarLuego(context: Context) {
        val app = context.applicationContext
        hilo.execute { pintar(app) }
    }

    /** La app escribió en la base. Guardar un día son varias consultas seguidas,
     *  así que se espera a que terminen y se repinta una vez. */
    fun datosCambiados(context: Context) {
        val app = context.applicationContext
        principal.removeCallbacksAndMessages(TAG)
        principal.postAtTime({ pintarLuego(app) }, TAG, SystemClock.uptimeMillis() + ESPERA_MS)
    }

    /** Solo desde el hilo de los widgets. */
    fun pintar(context: Context) {
        val ahora = Calendar.getInstance()
        // Si uno falla, el otro se pinta igual.
        val tomas = intentar { TomasWidget.pintar(context, ahora) }.orEmpty()
        intentar { HoyWidget.pintar(context, ahora, tomas.map { it.habitoId }.toSet()) }

        val alarmas = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (TomasWidget.ids(context).isEmpty() && HoyWidget.ids(context).isEmpty()) {
            alarmas.cancel(refresco(context))
        } else {
            programar(alarmas, context, tomas, ahora)
        }
    }

    private fun <T> intentar(tarea: () -> T): T? =
        runCatching(tarea).onFailure { Log.e(TAG, "No se pudo pintar un widget", it) }.getOrNull()

    fun refresco(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, TomasWidget::class.java).setAction(ACCION_REFRESCAR), BANDERAS,
    )

    /** Alarma inexacta y sin despertar el teléfono: con la pantalla apagada
     *  nadie mira el widget, y al encenderla se entrega la pendiente. */
    private fun programar(alarmas: AlarmManager, context: Context, tomas: List<ConfigTomas>, ahora: Calendar) {
        val minuto = ahora.get(Calendar.HOUR_OF_DAY) * 60 + ahora.get(Calendar.MINUTE)
        val proximo = (ahora.clone() as Calendar).apply {
            set(Calendar.SECOND, 5)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, Tomas.minutosHastaRefresco(tomas, minuto))
        }
        // Con set() a secas el margen crece con la espera: el refresco de
        // medianoche, pedido a las 21:00, podría llegar dos horas tarde.
        alarmas.setWindow(AlarmManager.RTC, proximo.timeInMillis, MARGEN_ALARMA_MS, refresco(context))
    }

    /** Una versión por cada tamaño que el lanzador puede pedir (vertical y
     *  apaisado); él elige la que toca al girar. */
    fun porTamano(opciones: Bundle, una: (ancho: Float, alto: Float) -> RemoteViews): RemoteViews {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            val tamanos = opciones.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                ?.filter { it.width > 0 && it.height > 0 }?.distinct()?.take(4)
            if (!tamanos.isNullOrEmpty()) {
                return RemoteViews(tamanos.associateWith { una(it.width, it.height) })
            }
        }
        fun dp(clave: String, defecto: Int) = (opciones.getInt(clave).takeIf { it > 0 } ?: defecto).toFloat()
        val minW = dp(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
        val maxW = dp(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 250)
        val minH = dp(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        val maxH = dp(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
        return RemoteViews(una(maxW, minH), una(minW, maxH))
    }
}
