package com.example.sparkling.go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TomasPlanoTest {
    @Test
    fun `nada se solapa ni se sale en ningun tamano`() {
        for (w in 120..420 step 10) for (h in 50..640 step 10) {
            val p = Plano.para(w.toFloat(), h.toFloat())
            val t = "${w}x$h"
            for (caja in listOfNotNull(p.encabezado, p.resumen, p.semana, p.vaso, p.deshacer, p.sumar)) {
                assertTrue("$t fuera: $caja", caja.izq >= 0 && caja.arr >= 0 && caja.der <= w && caja.aba <= h)
            }
            assertTrue("$t sumar estrecho ${p.sumar}", p.sumar.ancho >= p.sumar.alto - 0.01f)
            assertTrue("$t encabezado ${p.encabezado}", p.encabezado.alto >= 28)
            p.semana?.let {
                assertTrue("$t barras de ${p.barraAlto}", p.barraAlto >= 36)
                if (p.modo == ModoWidget.GRANDE) assertTrue("$t semana sobre el vaso", it.aba <= p.vaso.arr)
                else assertTrue("$t semana sobre botones", it.izq >= p.sumar.der)
            }
        }
    }

    @Test
    fun `cada tamano cae en su modo`() {
        assertEquals(ModoWidget.BAJO, Plano.para(360f, 100f).modo)
        assertEquals(ModoWidget.MEDIANO, Plano.para(170f, 150f).modo)
        assertEquals(ModoWidget.MEDIANO, Plano.para(360f, 200f).modo)
        assertEquals(ModoWidget.GRANDE, Plano.para(360f, 400f).modo)
        assertNotNull(Plano.para(300f, 200f).semana)
        assertNull(Plano.para(299f, 200f).semana)
        assertNotNull(Plano.para(250f, 360f).resumen)
        assertNull(Plano.para(250f, 350f).resumen)
        assertEquals(92f, Plano.para(339f, 100f).run { sumar.der - deshacer!!.izq }, 0.01f)
        assertEquals(144f, Plano.para(340f, 100f).run { sumar.der - deshacer!!.izq }, 0.01f)
        assertNull(Plano.para(170f, 80f).deshacer)
        assertEquals(ModoEncabezado.UNA_LINEA, Plano.para(360f, 80f).modoEncabezado)
    }

    @Test
    fun `cada toma sube el agua el mismo escalon`() {
        val y = (0..5).map { Olas.para(180f, 8f, 68f, it / 5.0).trasera }
        assertEquals(112f, y[0], 0.01f)
        assertEquals(15f, y[5], 0.01f)
        for (i in 1..5) assertEquals((112f - 15f) / 5, y[i - 1] - y[i], 0.01f)
        assertEquals(y[5], Olas.para(180f, 8f, 68f, 2.0).trasera, 0f)
    }
}
