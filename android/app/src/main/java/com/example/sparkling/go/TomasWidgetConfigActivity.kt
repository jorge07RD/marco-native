package com.example.sparkling.go

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

// Elige qué hábito muestra un widget de tomas. Meta, horario, unidad y cantidad
// son del hábito, no del widget: se cambian en su formulario dentro de la app.
class TomasWidgetConfigActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        val resultado = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        // Salir sin elegir cancela el widget que se estaba poniendo.
        setResult(RESULT_CANCELED, resultado)
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setContentView(R.layout.activity_tomas_config)

        val repo = TomasRepositorio(this)
        val habitos = try {
            repo.habitos()
        } finally {
            repo.cerrar()
        }
        val lista = findViewById<LinearLayout>(R.id.lista)
        findViewById<View>(R.id.sin_habitos).visibility = if (habitos.isEmpty()) View.VISIBLE else View.GONE
        for (habito in habitos) {
            lista.addView(fila(lista, habito) {
                TomasWidget.elegirHabito(this, widgetId, habito.config.habitoId)
                setResult(RESULT_OK, resultado)
                finish()
            })
        }
    }

    private fun fila(lista: ViewGroup, habito: HabitoTomas, alElegir: () -> Unit): View {
        val c = habito.config
        val fila = LayoutInflater.from(this).inflate(R.layout.item_tomas_habito, lista, false)
        val unidades = if (c.meta == 1) c.unidad else Tomas.plural(c.unidad)
        fila.findViewById<TextView>(R.id.nombre).text = c.nombre
        fila.findViewById<TextView>(R.id.detalle).text =
            "${c.meta} $unidades de ${Tomas.numero(c.cantidad, 2)} ${c.unidadHabito}"
        fila.findViewById<View>(R.id.punto).background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(runCatching { Color.parseColor(habito.color) }.getOrDefault(Color.WHITE))
        }
        fila.setOnClickListener { alElegir() }
        return fila
    }
}
