package com.example.sparkling.go

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

// Esquema local de Marco — espejo del backend FastAPI original (ver
// marco/backend/app/models.py) menos lo que ya no aplica a un perfil local
// único sin servidor: no hay tabla `usuarios` (reemplazada por `perfil`,
// una sola fila), no hay `push_subscriptions` (recordatorios son locales,
// ver ReminderScheduler.kt), y se omiten `habito_dias`/`registro_habito_dias`
// (confirmado código muerto en el backend original).
//
// A diferencia del original, acá sí hay UNIQUE reales en `registros.fecha` y
// `progreso_habitos(registro_id, habito_id)` — el backend solo confiaba en
// lógica de aplicación para evitar duplicados ahí.
class MarcoDbHelper(context: Context) : SQLiteOpenHelper(context, "marco.db", null, 4) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE perfil (
                id INTEGER PRIMARY KEY CHECK (id = 1),
                nombre TEXT NOT NULL,
                ver_futuro INTEGER NOT NULL DEFAULT 0,
                notificaciones_activas INTEGER NOT NULL DEFAULT 0,
                hora_recordatorio TEXT NOT NULL DEFAULT '08:00',
                mostrar_ocultos INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                updated_at TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE categorias (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nombre TEXT NOT NULL UNIQUE,
                created_at TEXT NOT NULL,
                updated_at TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE habitos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                nombre TEXT NOT NULL,
                descripcion TEXT,
                categoria_id INTEGER NOT NULL REFERENCES categorias(id),
                usuario_id INTEGER NOT NULL DEFAULT 1,
                unidad_medida TEXT NOT NULL,
                meta_diaria REAL NOT NULL,
                dias TEXT NOT NULL,
                color TEXT NOT NULL,
                activo INTEGER NOT NULL DEFAULT 1,
                oculto INTEGER NOT NULL DEFAULT 0,
                marcado_por_defecto INTEGER NOT NULL DEFAULT 0,
                toma_unidad TEXT,
                toma_cantidad REAL,
                toma_desde TEXT,
                toma_hasta TEXT,
                created_at TEXT NOT NULL,
                updated_at TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE registros (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                usuario_id INTEGER NOT NULL DEFAULT 1,
                fecha TEXT NOT NULL UNIQUE,
                notas TEXT,
                created_at TEXT NOT NULL,
                updated_at TEXT
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE progreso_habitos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                registro_id INTEGER NOT NULL REFERENCES registros(id),
                habito_id INTEGER NOT NULL REFERENCES habitos(id),
                valor REAL NOT NULL DEFAULT 0,
                completado INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                updated_at TEXT,
                UNIQUE(registro_id, habito_id)
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE habitos ADD COLUMN oculto INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE perfil ADD COLUMN mostrar_ocultos INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE habitos ADD COLUMN marcado_por_defecto INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 4) {
            // Reparto de la meta en tomas para el widget (ver TomasLogica.kt).
            // NULL = valor por defecto según la unidad del hábito.
            //
            // El widget y la app abren la base cada uno por su lado, y tras
            // actualizar pueden llegar aquí a la vez: el segundo en entrar se
            // encuentra las columnas ya puestas.
            val existentes = db.rawQuery("PRAGMA table_info(habitos)", null).use { c ->
                val nombre = c.getColumnIndexOrThrow("name")
                generateSequence { if (c.moveToNext()) c.getString(nombre) else null }.toSet()
            }
            for ((columna, tipo) in listOf(
                "toma_unidad" to "TEXT",
                "toma_cantidad" to "REAL",
                "toma_desde" to "TEXT",
                "toma_hasta" to "TEXT",
            )) {
                if (columna !in existentes) db.execSQL("ALTER TABLE habitos ADD COLUMN $columna $tipo")
            }
        }
    }
}
