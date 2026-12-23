package com.example.sparkling.go

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TomasLogicaTest {
    private fun agua(meta: Double = 3.0, cantidad: Double? = null, unidad: String? = null) =
        ConfigTomas.de(1, "tomar agua", "litros", meta, unidad, cantidad, null, null)

    private val c = agua()

    @Test
    fun `valores por defecto del agua`() {
        assertEquals(5, c.meta)
        assertEquals("pote", c.unidad)
        assertEquals(0.6, c.cantidad, 0.0)
        assertEquals(7 * 60, c.desdeMin)
        assertEquals(21 * 60, c.hastaMin)
    }

    @Test
    fun `casos de prueba de ritmo y color`() {
        // hora, potes, ritmo, color base
        val casos = listOf(
            listOf(7, 0, 100, 0x1257C2),
            listOf(12, 1, 56, 0xB62A81),
            listOf(14, 2, 80, 0x7A35B5),
            listOf(14, 3, 120, 0x1257C2),
            listOf(18, 1, 25, 0x8F1826),
            listOf(21, 0, 0, 0x4A0A10),
        )
        for ((hora, n, ritmo, color) in casos) {
            val minuto = hora * 60.0
            assertEquals("ritmo $hora h, $n", ritmo, Tomas.ritmo(c, minuto, n.toDouble()))
            val obtenido = Tomas.colorAgua(Tomas.atraso(c, minuto, n.toDouble()))
            assertEquals("color $hora h, $n", "%06X".format(color), "%06X".format(obtenido))
        }
    }

    @Test
    fun `a primera hora el ritmo no salta`() {
        assertEquals(100, Tomas.ritmo(c, 8 * 60.0, 0.0))
        assertEquals(100, Tomas.ritmo(c, 8 * 60.0, 2.0))
        assertEquals(0, Tomas.ritmo(c, 8 * 60.0 + 30, 0.0))
    }

    @Test
    fun `cinco potes cumplen la meta exacta y se deshacen hasta cero`() {
        var valor = 0.0
        repeat(5) { valor = Tomas.nuevoValor(c, valor, 1) }
        assertEquals(3.0, valor, 0.0)
        repeat(7) { valor = Tomas.nuevoValor(c, valor, -1) }
        assertEquals(0.0, valor, 0.0)
        repeat(120) { valor = Tomas.nuevoValor(c, valor, 1) }
        assertEquals(99.0, Tomas.tomas(c, valor), 0.0)
    }

    @Test
    fun `una meta que no es multiplo exacto redondea hacia arriba`() {
        assertEquals(4, agua(meta = 2.0).meta)
        assertEquals(8, agua(meta = 2.0, cantidad = 0.25, unidad = "vaso").meta)
    }

    @Test
    fun `horario invertido o ilegible vuelve al de siempre`() {
        val raro = ConfigTomas.de(1, "x", "ml", 3000.0, null, null, "21:00", "07:00")
        assertEquals(7 * 60, raro.desdeMin)
        assertEquals(5, raro.meta)
        assertNull(Tomas.minutos("25:00"))
        assertNull(Tomas.minutos("hola"))
    }

    @Test
    fun `descripcion del encabezado`() {
        assertEquals(
            "3 de 5 potes de agua hoy, 1,8 de 3 litros, al 120% del ritmo, vas al día",
            Tomas.descripcion(c, 14 * 60.0, 1.8),
        )
        assertEquals(
            "1 de 5 potes de agua hoy, 0,6 de 3 litros, al 45% del ritmo, vas atrasado 1,2 potes",
            Tomas.descripcion(c, 7 * 60 + 14 * 60 * 0.44, 0.6),
        )
        assertTrue(Tomas.descripcion(c, 14 * 60.0, 3.0).endsWith("meta cumplida"))
    }

    @Test
    fun `resumen desde el primer registro`() {
        fun dias(vararg n: Int) = n.map { DiaTomas("lunes", "L", it.toDouble()) }
        assertEquals("Prom. 3,9 al día · 2 de 7 en meta", Tomas.resumen(c, dias(5, 4, 5, 4, 3, 4, 2), 40))
        assertEquals("Prom. 3 al día · 0 de 2 en meta", Tomas.resumen(c, dias(0, 0, 0, 0, 0, 4, 2), 1))
        assertNull(Tomas.resumen(c, dias(0, 0, 0, 0, 0, 0, 2), 0))
        assertNull(Tomas.resumen(c, dias(0, 0, 0, 0, 0, 0, 0), null))
    }

    @Test
    fun `plurales`() {
        assertEquals("potes", Tomas.plural("pote"))
        assertEquals("veces", Tomas.plural("vez"))
        assertEquals("termos", Tomas.plural("termo"))
        assertEquals("Sumar una botella", Tomas.textoSumar(agua(unidad = "botella")))
    }

    @Test
    fun `refresco cada 40 minutos en horario y tras medianoche`() {
        assertEquals(60, Tomas.minutosHastaRefresco(listOf(c), 6 * 60))
        assertEquals(40, Tomas.minutosHastaRefresco(listOf(c), 7 * 60))
        assertEquals(20, Tomas.minutosHastaRefresco(listOf(c), 8 * 60))
        assertEquals(180, Tomas.minutosHastaRefresco(listOf(c), 21 * 60))
        assertEquals(1440, Tomas.minutosHastaRefresco(emptyList(), 0))
    }
}
