package com.example.sistemafarmacia.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.sistemafarmacia.util.SeguridadContrasenas

@Database(
    entities = [MedicamentoEntity::class, CartItemEntity::class, UserEntity::class, PedidoEntity::class, AppMetadataEntity::class, FotoMedicamentoEntity::class],
    version = 5,
    exportSchema = true
)
abstract class FarmaciaDatabase : RoomDatabase() {

    abstract fun farmaciaDao(): FarmaciaDao

    companion object {
        // Compatibilidad con las versiones que pueden seguir instaladas.
        val MIGRACION_1_3 = object : Migration(1, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS users (
                        username TEXT NOT NULL PRIMARY KEY,
                        passwordHash TEXT NOT NULL, salt TEXT NOT NULL,
                        fullName TEXT NOT NULL, email TEXT NOT NULL,
                        role TEXT NOT NULL, direccionEnvio TEXT NOT NULL
                    )
                """.trimIndent())
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS pedidos (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        username TEXT NOT NULL, fechaFormatted TEXT NOT NULL,
                        totalFormatted TEXT NOT NULL, itemsSummary TEXT NOT NULL,
                        direccionEnvio TEXT NOT NULL
                    )
                """.trimIndent())
            }
        }

        val MIGRACION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE cart_items_new (
                        medicamentoId INTEGER NOT NULL PRIMARY KEY,
                        quantity INTEGER NOT NULL,
                        FOREIGN KEY(medicamentoId) REFERENCES medicamentos(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                // Las referencias huérfanas de la base anterior no pasan al nuevo carrito.
                db.execSQL("""
                    INSERT INTO cart_items_new (medicamentoId, quantity)
                    SELECT c.medicamentoId, c.quantity
                    FROM cart_items c INNER JOIN medicamentos m ON m.id = c.medicamentoId
                    WHERE c.quantity > 0
                """.trimIndent())
                db.execSQL("DROP TABLE cart_items")
                db.execSQL("ALTER TABLE cart_items_new RENAME TO cart_items")
                db.execSQL("CREATE TABLE IF NOT EXISTS app_metadata (`key` TEXT NOT NULL PRIMARY KEY, value TEXT NOT NULL)")
                // Un inventario vacío no debe recuperar los productos de demostración.
                db.execSQL("INSERT OR IGNORE INTO app_metadata (`key`, value) VALUES ('initial_data_seeded', 'true')")
            }
        }

        val MIGRACION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // El carrito anterior era compartido. Se conserva a nombre de admin,
                // sin copiarlo a los clientes que se registren a partir de esta versión.
                val existeAdmin = db.query("SELECT 1 FROM users WHERE username = 'admin' LIMIT 1").use { it.moveToFirst() }
                if (!existeAdmin) {
                    val sal = SeguridadContrasenas.generarSal()
                    db.execSQL(
                        "INSERT INTO users (username, passwordHash, salt, fullName, email, role, direccionEnvio) VALUES (?, ?, ?, ?, ?, ?, ?)",
                        arrayOf("admin", SeguridadContrasenas.calcularHash("Farmacia123!", sal), sal,
                            "Administrador GestorPharma", "admin@gestorpharma.com", "Administrador",
                            "Calle 12 # 34 - 56, Barrio Centro")
                    )
                }
                db.execSQL("""
                    CREATE TABLE cart_items_por_usuario (
                        username TEXT NOT NULL,
                        medicamentoId INTEGER NOT NULL,
                        quantity INTEGER NOT NULL,
                        PRIMARY KEY(username, medicamentoId),
                        FOREIGN KEY(medicamentoId) REFERENCES medicamentos(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(username) REFERENCES users(username) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO cart_items_por_usuario (username, medicamentoId, quantity)
                    SELECT 'admin', c.medicamentoId, c.quantity
                    FROM cart_items c INNER JOIN medicamentos m ON m.id = c.medicamentoId
                    WHERE c.quantity > 0
                """.trimIndent())
                db.execSQL("DROP TABLE cart_items")
                db.execSQL("ALTER TABLE cart_items_por_usuario RENAME TO cart_items")
                db.execSQL("CREATE INDEX index_cart_items_medicamentoId ON cart_items (medicamentoId)")
                db.execSQL("""
                    CREATE TABLE fotos_medicamentos (
                        medicamentoId INTEGER NOT NULL PRIMARY KEY,
                        uri TEXT NOT NULL,
                        FOREIGN KEY(medicamentoId) REFERENCES medicamentos(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
            }
        }

        @Volatile
        private var instancia: FarmaciaDatabase? = null

        fun obtenerInstancia(contexto: Context): FarmaciaDatabase {
            return instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    contexto.applicationContext,
                    FarmaciaDatabase::class.java,
                    "farmacia_database"
                )
                    .addMigrations(MIGRACION_1_3, MIGRACION_3_4, MIGRACION_4_5)
                    .build()
                    .also { instancia = it }
            }
        }
    }
}
