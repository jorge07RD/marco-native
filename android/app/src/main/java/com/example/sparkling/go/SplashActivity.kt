// Copyright (c) 2025 TikTok Pte. Ltd.
// Licensed under the Apache License Version 2.0 that can be found in the
// LICENSE file in the root directory of this source tree.
package com.example.sparkling.go

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.tiktok.sparkling.Sparkling
import com.tiktok.sparkling.SparklingContext
import com.tiktok.sparkling.method.registry.core.utils.JsonUtils

class SplashActivity : AppCompatActivity() {
    companion object {
        private const val EXTRA_FECHA = "fecha"

        /** Lo recoge la app al arrancar (ver src/native/apertura.ts). */
        var fechaInicial: String? = null

        /** Abre la app en el Progreso de un día. Tarea limpia: si ya había una
         *  copia abierta, se sustituye en vez de quedar otra encima. */
        fun abrirDia(context: Context, fecha: String): Intent = Intent(context, SplashActivity::class.java)
            .putExtra(EXTRA_FECHA, fecha)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // La actividad es pública: cualquiera puede mandar el extra.
        fechaInicial = intent.getStringExtra(EXTRA_FECHA)?.takeIf { RegistroDiario.parseFecha(it) != null }
        gotoSparklingPage()
    }

    private fun gotoSparklingPage() {
        val initData = mapOf<Any, Any>()
        val initialData: String = JsonUtils.toJson(initData)

        val context = SparklingContext()
        context.scheme = "hybrid://lynxview_page?bundle=main.lynx.bundle&hide_nav_bar=1&screen_orientation=portrait"
        context.withInitData("{ \"initial_data\":$initialData}")
        Sparkling.build(this, context).navigate()
        finish()
    }
}
