package com.frutis.agroalerta.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.frutis.agroalerta.data.PasswordHasher
import com.frutis.agroalerta.data.model.ActuatorType
import com.frutis.agroalerta.data.model.Role
import com.frutis.agroalerta.data.model.SensorType

@Database(
    entities = [UserEntity::class, SensorEntity::class, ActuatorEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun userDao(): UserDao
    abstract fun sensorDao(): SensorDao
    abstract fun actuatorDao(): ActuatorDao

    companion object {
        private const val DB_NAME = "agroalerta.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration()
                    .addCallback(SeedCallback)
                    .build()
                    .also { instance = it }
            }

        /** Garantiza que usuarios, sensores y actuadores existan en SQLite siempre que se abra la BD. */
        private object SeedCallback : RoomDatabase.Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)

                // 1. Verificar si existen usuarios; si la tabla está vacía, precargar los 3 roles
                val userCursor = db.query("SELECT COUNT(*) FROM users")
                val userCount = if (userCursor.moveToFirst()) userCursor.getInt(0) else 0
                userCursor.close()

                if (userCount == 0) {
                    seedUser(db, "Supervisor Demo", "supervisor@frutis.cl", "super123", Role.SUPERVISOR)
                    seedUser(db, "Técnico Demo", "tecnico@frutis.cl", "tecnico123", Role.TECNICO)
                    seedUser(db, "Gerente Demo", "gerente@frutis.cl", "gerente123", Role.GERENTE)
                }

                // 2. Verificar si existen sensores; si está vacía, precargar sensores y actuadores
                val sensorCursor = db.query("SELECT COUNT(*) FROM sensors")
                val sensorCount = if (sensorCursor.moveToFirst()) sensorCursor.getInt(0) else 0
                sensorCursor.close()

                if (sensorCount == 0) {
                    seedSensorsAndActuators(db)
                }
            }

            private fun seedUser(
                db: SupportSQLiteDatabase,
                name: String,
                email: String,
                password: String,
                role: Role
            ) {
                val salt = PasswordHasher.newSalt()
                db.execSQL(
                    "INSERT INTO users (full_name, email, password_hash, salt, role, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                    arrayOf<Any>(
                        name,
                        email,
                        PasswordHasher.hash(password, salt),
                        salt,
                        role.name,
                        System.currentTimeMillis()
                    )
                )
            }

            private fun seedSensorsAndActuators(db: SupportSQLiteDatabase) {
                val baseReadings: Map<String, Map<SensorType, Double>> = mapOf(
                    "c1" to mapOf(
                        SensorType.HUMEDAD_SUELO to 58.0, SensorType.TEMPERATURA to 14.1,
                        SensorType.HUMEDAD_RELATIVA to 76.0, SensorType.RADIACION to 310.0,
                        SensorType.NIVEL_ESTANQUE to 64.0, SensorType.CAUDAL to 15.2
                    ),
                    "c2" to mapOf(
                        SensorType.HUMEDAD_SUELO to 71.0, SensorType.TEMPERATURA to 13.4,
                        SensorType.HUMEDAD_RELATIVA to 79.0, SensorType.RADIACION to 280.0,
                        SensorType.NIVEL_ESTANQUE to 55.0, SensorType.CAUDAL to 17.0
                    ),
                    "c3" to mapOf(
                        SensorType.HUMEDAD_SUELO to 67.0, SensorType.TEMPERATURA to 12.4,
                        SensorType.HUMEDAD_RELATIVA to 81.0, SensorType.RADIACION to 245.0,
                        SensorType.NIVEL_ESTANQUE to 42.0, SensorType.CAUDAL to 18.6
                    ),
                    "ep" to mapOf(
                        SensorType.HUMEDAD_SUELO to 49.0, SensorType.TEMPERATURA to 15.0,
                        SensorType.HUMEDAD_RELATIVA to 70.0, SensorType.RADIACION to 330.0,
                        SensorType.NIVEL_ESTANQUE to 22.0, SensorType.CAUDAL to 3.8
                    )
                )

                baseReadings.forEach { (stationId, valuesMap) ->
                    SensorType.entries.forEachIndexed { index, type ->
                        val sensorId = "${stationId}_${type.name}"
                        val value = valuesMap.getValue(type)
                        val code = "${stationId.uppercase()}-S0${index + 1}"
                        val battery = 95 - index * 7
                        val lastUpdate = "hace ${index % 3 + 1} min"

                        db.execSQL(
                            "INSERT INTO sensors (id, station_id, type_name, value, status_label, sensor_code, battery, last_update) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                            arrayOf<Any>(
                                sensorId,
                                stationId,
                                type.name,
                                value,
                                "OK",
                                code,
                                battery,
                                lastUpdate
                            )
                        )
                    }

                    val frost = stationId == "c3"
                    val actuators = listOf(
                        Triple("$stationId-ev1", "Electroválvula sector A", Pair(ActuatorType.ELECTROVALVULA.name, Pair(1, "Riego programado · 35 min"))),
                        Triple("$stationId-ev2", "Electroválvula sector B", Pair(ActuatorType.ELECTROVALVULA.name, Pair(0, "Cerrada"))),
                        Triple("$stationId-b1", "Bomba de impulsión", Pair(ActuatorType.BOMBA.name, Pair(if (stationId != "ep") 1 else 0, "Presión 2,4 bar"))),
                        Triple("$stationId-ah", "Sistema anti-heladas", Pair(ActuatorType.ANTIHELADA.name, Pair(if (frost) 1 else 0, if (frost) "Aspersión activa" else "En espera")))
                    )

                    actuators.forEach { (id, name, info) ->
                        val (typeName, stateAndDetail) = info
                        val (isOnInt, detail) = stateAndDetail
                        db.execSQL(
                            "INSERT INTO actuators (id, station_id, name, type_name, is_on, detail) VALUES (?, ?, ?, ?, ?, ?)",
                            arrayOf<Any>(id, stationId, name, typeName, isOnInt, detail)
                        )
                    }
                }
            }
        }
    }
}