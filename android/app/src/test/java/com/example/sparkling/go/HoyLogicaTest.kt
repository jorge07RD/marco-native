package com.example.sparkling.go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HoyLogicaTest {
    private fun h(valor: Double, completado: Boolean = false) =
        HabitoDelDia(1, "Leer", "#ff6b35", 30.0, "minutos", valor, completado)

    @Test
    fun `descripcion y cuenta`() {
        assertEquals("Leer, pendiente", h(0.0).descripcion)
        assertEquals("Leer, 12,5 de 30 minutos", h(12.5).descripcion)
        assertEquals("Leer, hecho", h(30.0, true).descripcion)
        assertEquals("1 de 2", Hoy.cuenta(listOf(h(0.0), h(30.0, true))))
        assertEquals("Día completo", Hoy.cuenta(listOf(h(30.0, true))))
        assertEquals("", Hoy.cuenta(emptyList()))
    }

    @Test
    fun `los dias sin tocar salen del mas antiguo al mas reciente`() {
        val dias = listOf(
            DiaRevisado("2026-12-20", false), DiaRevisado("2026-12-19", true),
            DiaRevisado("2026-12-18", null), DiaRevisado("2026-12-17", false),
        )
        assertEquals(listOf("2026-12-17", "2026-12-20"), Hoy.sinCerrar(dias))
        assertEquals("1 día sin cerrar", Hoy.textoSinCerrar(1))
    }

    @Test
    fun `la rejilla nunca pierde habitos ni baja de 42`() {
        for (w in 150..420 step 10) for (alto in 110..640 step 10) for (total in 1..20) for (pie in listOf(true, false)) {
            val p = PlanoHoy.para(w.toFloat(), alto.toFloat(), total, pie)
            val t = "${w}x$alto total=$total $p"
            val casillas = p.mostrados + if (p.mostrados < total) 1 else 0
            assertTrue(t, casillas <= p.filas * p.columnas)
            assertTrue(t, p.mostrados >= 0 && p.altoFila >= 42)
        }
    }

    @Test
    fun `nueve habitos caben en 4x3`() {
        val p = PlanoHoy.para(368f, 320f, 9, hayPendientes = true)
        assertEquals(2, p.columnas)
        assertEquals(9, p.mostrados)
        assertTrue(p.conPie)
        assertEquals(1, PlanoHoy.para(368f, 320f, 4, false).columnas)
    }

    @Test
    fun `fechas`() {
        assertEquals("2026-12-31", RegistroDiario.fechaISO(RegistroDiario.haceDias(RegistroDiario.parseFecha("2027-01-01")!!, 1)))
        assertEquals("X", RegistroDiario.letra(RegistroDiario.parseFecha("2026-12-23")!!))
        assertEquals(null, RegistroDiario.parseFecha("2026-12-23'; --"))
    }
}
