package com.example.sparkling.go

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import java.util.Calendar

// Widget "Hoy y ayer": los hábitos del día para marcarlos con un toque, y un
// aviso de los días que quedaron sin repasar.
class HoyWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACCION_MARCAR -> Widgets.enSegundoPlano(this) { marcar(context, intent) }
            ACCION_DIA -> Widgets.enSegundoPlano(this) {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                verAyer(context, id, intent.getStringExtra(EXTRA_FECHA))
                Widgets.pintar(context)
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        Widgets.enSegundoPlano(this) { Widgets.pintar(context) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, opciones: Bundle) =
        Widgets.enSegundoPlano(this) { Widgets.pintar(context) }

    override fun onDeleted(context: Context, ids: IntArray) =
        prefs(context).edit().apply { ids.forEach { remove(clave(it)) } }.apply()

    override fun onDisabled(context: Context) = Widgets.enSegundoPlano(this) { Widgets.pintar(context) }

    private fun marcar(context: Context, intent: Intent) {
        val dia = RegistroDiario.parseFecha(intent.getStringExtra(EXTRA_FECHA)) ?: return
        val repo = HoyRepositorio(context)
        try {
            repo.marcar(intent.getLongExtra(EXTRA_HABITO, -1), dia, intent.getBooleanExtra(EXTRA_HECHO, true))
        } finally {
            repo.cerrar()
        }
        Widgets.pintar(context)
        NativeDatabaseModule.avisarCambioExterno()
    }

    companion object {
        private const val ACCION_MARCAR = "com.example.sparkling.go.HOY_MARCAR"
        private const val ACCION_DIA = "com.example.sparkling.go.HOY_DIA"
        private const val EXTRA_HABITO = "habito"
        private const val EXTRA_FECHA = "fecha"
        private const val EXTRA_HECHO = "hecho"

        private fun prefs(context: Context) = context.getSharedPreferences("MarcoHoyWidget", Context.MODE_PRIVATE)
        private fun clave(widgetId: Int) = "ayer_$widgetId"

        /** Se guarda la fecha y no "ayer": al cambiar el día deja de coincidir y
         *  el widget vuelve solo a Hoy. null = Hoy. */
        private fun verAyer(context: Context, widgetId: Int, fecha: String?) =
            prefs(context).edit().putString(clave(widgetId), fecha).apply()

        fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, HoyWidget::class.java))

        fun pintar(context: Context, ahora: Calendar, tomas: Set<Long>) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            val repo = HoyRepositorio(context)
            try {
                val ayer = RegistroDiario.haceDias(ahora, 1)
                val fechaAyer = RegistroDiario.fechaISO(ayer)
                val revision = repo.revision(ahora, tomas)
                val vista = HoyWidgetVista(context)
                for (id in ids) {
                    val enAyer = prefs(context).getString(clave(id), null) == fechaAyer
                    val estado = EstadoHoy(
                        enAyer = enAyer,
                        fecha = if (enAyer) fechaAyer else RegistroDiario.fechaISO(ahora),
                        habitos = repo.habitos(if (enAyer) ayer else ahora),
                        ayerSinCerrar = revision.any { it.fecha == fechaAyer && it.revisado == false },
                        sinCerrar = Hoy.sinCerrar(revision.filter { it.fecha != fechaAyer }),
                    )
                    val acciones = Acciones(context, id, estado.fecha, fechaAyer)
                    manager.updateAppWidget(
                        id,
                        Widgets.porTamano(manager.getAppWidgetOptions(id)) { w, h -> vista.para(estado, acciones, w, h) },
                    )
                }
            } finally {
                repo.cerrar()
            }
        }
    }

    /** Los toques del widget. Cada uno lleva su `data` porque Android considera
     *  iguales dos PendingIntent que solo difieren en los extras. */
    class Acciones(
        private val context: Context,
        private val widgetId: Int,
        private val fecha: String,
        private val fechaAyer: String,
    ) {
        private fun enviar(accion: String, ruta: String, extras: Intent.() -> Unit) = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, HoyWidget::class.java).setAction(accion).setData(Uri.parse("marco://hoy/$ruta")).apply(extras),
            Widgets.BANDERAS,
        )

        /** La fecha va fija en el toque: si medianoche pasa con el widget sin
         *  repintar, se marca el día que se está viendo. */
        fun marcar(habito: HabitoDelDia): PendingIntent = enviar(ACCION_MARCAR, "$fecha/${habito.id}/${!habito.completado}") {
            putExtra(EXTRA_HABITO, habito.id)
            putExtra(EXTRA_FECHA, fecha)
            putExtra(EXTRA_HECHO, !habito.completado)
        }

        fun ver(ayer: Boolean): PendingIntent = enviar(ACCION_DIA, "dia/$widgetId/$ayer") {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            putExtra(EXTRA_FECHA, if (ayer) fechaAyer else null)
        }

        fun abrir(dia: String = fecha): PendingIntent = PendingIntent.getActivity(
            context, 0, SplashActivity.abrirDia(context, dia).setData(Uri.parse("marco://dia/$dia")), Widgets.BANDERAS,
        )
    }
}

/** Lo que pinta el widget "Hoy y ayer". */
data class EstadoHoy(
    val enAyer: Boolean,
    val fecha: String,
    val habitos: List<HabitoDelDia>,
    val ayerSinCerrar: Boolean,
    /** Días anteriores a ayer sin repasar, del más antiguo al más reciente. */
    val sinCerrar: List<String>,
)
