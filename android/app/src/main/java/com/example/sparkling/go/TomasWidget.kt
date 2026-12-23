package com.example.sparkling.go

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import java.util.Calendar

// Widget de tomas: "potes de agua" en la pantalla de inicio. Lee y escribe el
// progreso del hábito directamente en marco.db, sin abrir la app.
class TomasWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACCION_SUMAR -> Widgets.enSegundoPlano(this) { cambiar(context, intent, +1) }
            ACCION_DESHACER -> Widgets.enSegundoPlano(this) { cambiar(context, intent, -1) }
            Widgets.ACCION_REFRESCAR, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED ->
                Widgets.enSegundoPlano(this) { Widgets.pintar(context) }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        Widgets.enSegundoPlano(this) { Widgets.pintar(context) }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, opciones: Bundle) =
        Widgets.enSegundoPlano(this) { Widgets.pintar(context) }

    override fun onDeleted(context: Context, ids: IntArray) {
        prefs(context).edit().apply { ids.forEach { remove(clave(it)) } }.apply()
    }

    override fun onDisabled(context: Context) = Widgets.enSegundoPlano(this) { Widgets.pintar(context) }

    private fun cambiar(context: Context, intent: Intent, delta: Int) {
        val habitoId = intent.getLongExtra(EXTRA_HABITO, -1)
        val repo = TomasRepositorio(context)
        try {
            repo.habito(habitoId)?.let { repo.cambiar(it, Calendar.getInstance(), delta) }
        } finally {
            repo.cerrar()
        }
        Widgets.pintar(context)
        NativeDatabaseModule.avisarCambioExterno()
    }

    companion object {
        private const val ACCION_SUMAR = "com.example.sparkling.go.TOMAS_SUMAR"
        private const val ACCION_DESHACER = "com.example.sparkling.go.TOMAS_DESHACER"
        private const val EXTRA_HABITO = "habito"

        private fun prefs(context: Context) = context.getSharedPreferences("MarcoTomasWidget", Context.MODE_PRIVATE)
        private fun clave(widgetId: Int) = "habito_$widgetId"

        fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, TomasWidget::class.java))

        fun elegirHabito(context: Context, widgetId: Int, habitoId: Long) {
            prefs(context).edit().putLong(clave(widgetId), habitoId).apply()
            Widgets.pintarLuego(context)
        }

        /** Repinta todos los widgets de tomas y devuelve lo que muestran. */
        fun pintar(context: Context, ahora: Calendar): List<ConfigTomas> {
            val ids = ids(context)
            if (ids.isEmpty()) return emptyList()
            val manager = AppWidgetManager.getInstance(context)
            val repo = TomasRepositorio(context)
            val configs = mutableListOf<ConfigTomas>()
            try {
                for (id in ids) {
                    val elegido = prefs(context).getLong(clave(id), -1).takeIf { it >= 0 }
                    val config = repo.habito(elegido)
                    if (config == null) {
                        manager.updateAppWidget(id, vacio(context, id))
                        continue
                    }
                    configs += config
                    manager.updateAppWidget(id, vistas(context, manager.getAppWidgetOptions(id), repo.estado(config, ahora), ahora))
                }
            } finally {
                repo.cerrar()
            }
            return configs
        }

        private fun vacio(context: Context, id: Int) = TomasWidgetVista(context).vacio().apply {
            val elegir = Intent(context, TomasWidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            setOnClickPendingIntent(
                R.id.zona_encabezado, PendingIntent.getActivity(context, id, elegir, Widgets.BANDERAS),
            )
        }

        private fun vistas(context: Context, opciones: Bundle, estado: EstadoTomas, ahora: Calendar): RemoteViews {
            val vista = TomasWidgetVista(context)
            return Widgets.porTamano(opciones) { w, h ->
                vista.para(estado, ahora, w, h).also { conectar(context, it, estado.config.habitoId) }
            }
        }

        private fun conectar(context: Context, rv: RemoteViews, habitoId: Long) {
            fun toque(accion: String) = PendingIntent.getBroadcast(
                context,
                habitoId.toInt(),
                Intent(context, TomasWidget::class.java).setAction(accion).putExtra(EXTRA_HABITO, habitoId),
                Widgets.BANDERAS,
            )
            rv.setOnClickPendingIntent(R.id.sumar, toque(ACCION_SUMAR))
            rv.setOnClickPendingIntent(R.id.deshacer, toque(ACCION_DESHACER))
            rv.setOnClickPendingIntent(R.id.zona_encabezado, Widgets.refresco(context))
        }
    }
}
