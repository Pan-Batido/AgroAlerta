package com.frutis.agroalerta.data

import com.frutis.agroalerta.data.local.ActuatorDao
import com.frutis.agroalerta.data.local.ActuatorEntity
import com.frutis.agroalerta.data.local.SensorDao
import com.frutis.agroalerta.data.local.SensorEntity
import com.frutis.agroalerta.data.model.Actuator
import com.frutis.agroalerta.data.model.ActuatorType
import com.frutis.agroalerta.data.model.Alert
import com.frutis.agroalerta.data.model.AlertCategory
import com.frutis.agroalerta.data.model.AlertStatus
import com.frutis.agroalerta.data.model.EventType
import com.frutis.agroalerta.data.model.HistoryEvent
import com.frutis.agroalerta.data.model.ReadingPoint
import com.frutis.agroalerta.data.model.SensorReading
import com.frutis.agroalerta.data.model.SensorStatus
import com.frutis.agroalerta.data.model.SensorType
import com.frutis.agroalerta.data.model.Severity
import com.frutis.agroalerta.data.model.Station
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlin.math.roundToInt

class TelemetryRepository(
    private val sensorDao: SensorDao,
    private val actuatorDao: ActuatorDao
) {

    val stations: List<Station> = listOf(
        Station("c1", "Cuartel 1", "Sur"),
        Station("c2", "Cuartel 2", "Oriente"),
        Station("c3", "Cuartel 3", "Norte"),
        Station("ep", "Estación principal", "Bombas")
    )

    val lastSync: String = "BD Local SQLite"

    fun station(id: String): Station = stations.firstOrNull { it.id == id } ?: stations[2]

    fun readings(stationId: String): List<SensorReading> = runBlocking {
        sensorDao.getByStation(stationId).map { it.toDomain() }
    }

    fun observeReadings(stationId: String): Flow<List<SensorReading>> =
        sensorDao.observeByStation(stationId).map { list ->
            list.map { it.toDomain() }
        }

    fun observeAllSensors(): Flow<List<SensorEntity>> = sensorDao.observeAll()

    fun observeActuators(stationId: String): Flow<List<Actuator>> =
        actuatorDao.observeByStation(stationId).map { list ->
            list.map { it.toDomain() }
        }

    fun observeAllActuators(): Flow<List<ActuatorEntity>> = actuatorDao.observeAll()

    suspend fun updateSensorStatus(stationId: String, type: SensorType, newStatus: String) {
        sensorDao.updateStatus(stationId, type.name, newStatus)
    }

    suspend fun toggleActuator(actuatorId: String, newIsOn: Boolean) {
        actuatorDao.updateState(actuatorId, newIsOn)
    }

    fun readingHistory(stationId: String, type: SensorType): List<ReadingPoint> {
        val base = when (type) {
            SensorType.HUMEDAD_SUELO -> 62.0
            SensorType.TEMPERATURA -> 13.5
            SensorType.HUMEDAD_RELATIVA -> 76.0
            SensorType.RADIACION -> 290.0
            SensorType.NIVEL_ESTANQUE -> 52.0
            SensorType.CAUDAL -> 15.5
        }
        val step = (type.max - type.min) * 0.03
        val offsets = listOf(4.0, 3.0, 2.5, 1.0, 0.5, -0.5, -1.0, 0.0)
        return offsets.mapIndexed { i, offset ->
            ReadingPoint(time = "%02d:00".format(i * 3), value = round1(base + offset * step))
        }
    }

    val alerts: List<Alert> = listOf(
        Alert(
            id = "a1",
            title = "Riesgo severo de helada",
            category = AlertCategory.HELADA,
            severity = Severity.CRITICA,
            location = "Cuartel 3",
            stationId = "c3",
            dayLabel = "Hoy",
            time = "04:15",
            status = AlertStatus.PENDIENTE,
            description = "La temperatura descendió bajo el umbral de seguridad y el pronóstico indica " +
                    "valores bajo 0 °C antes del amanecer.",
            recommendation = "Verificar la activación del sistema anti-heladas y el caudal disponible " +
                    "en el estanque.",
            relatedSensors = listOf(SensorType.TEMPERATURA, SensorType.HUMEDAD_RELATIVA, SensorType.NIVEL_ESTANQUE),
            cachedLocally = true
        ),
        Alert(
            id = "a2",
            title = "Fuga / obstrucción detectada",
            category = AlertCategory.FUGA,
            severity = Severity.CRITICA,
            location = "Bombas de impulsión",
            stationId = "ep",
            dayLabel = "Ayer",
            time = "18:42",
            status = AlertStatus.ATENDIDA,
            description = "Caudal fuera de rango en la estación principal mientras la bomba de " +
                    "impulsión se encontraba activa.",
            recommendation = "Revisar filtros y matrices de riego; inspeccionar posibles roturas en la " +
                    "línea principal.",
            relatedSensors = listOf(SensorType.CAUDAL, SensorType.NIVEL_ESTANQUE),
            cachedLocally = true
        ),
        Alert(
            id = "a3",
            title = "Nivel de estanque bajo",
            category = AlertCategory.NIVEL_AGUA,
            severity = Severity.ADVERTENCIA,
            location = "Estación principal",
            stationId = "ep",
            dayLabel = "Hoy",
            time = "02:30",
            status = AlertStatus.PENDIENTE,
            description = "El nivel del estanque se encuentra bajo el 25 % de su capacidad.",
            recommendation = "Programar llenado del estanque antes del próximo ciclo de riego.",
            relatedSensors = listOf(SensorType.NIVEL_ESTANQUE),
            cachedLocally = true
        ),
        Alert(
            id = "a4",
            title = "Humedad de suelo bajo el óptimo",
            category = AlertCategory.SENSOR,
            severity = Severity.ADVERTENCIA,
            location = "Cuartel 1",
            stationId = "c1",
            dayLabel = "Ayer",
            time = "15:10",
            status = AlertStatus.ATENDIDA,
            description = "La humedad de suelo se acercó al límite inferior configurado.",
            recommendation = "Evaluar adelantar el riego del sector.",
            relatedSensors = listOf(SensorType.HUMEDAD_SUELO),
            cachedLocally = false
        ),
        Alert(
            id = "a5",
            title = "Sincronización completada",
            category = AlertCategory.SISTEMA,
            severity = Severity.INFORMATIVA,
            location = "Plataforma central",
            stationId = "c3",
            dayLabel = "Hoy",
            time = "07:00",
            status = AlertStatus.ATENDIDA,
            description = "Se sincronizaron las últimas lecturas con la plataforma de supervisión.",
            recommendation = "Sin acciones requeridas.",
            relatedSensors = emptyList(),
            cachedLocally = false
        )
    )

    val history: List<HistoryEvent> = listOf(
        HistoryEvent("h1", EventType.ALERTA, "Hoy", "04:15", "Riesgo severo de helada", "Temperatura 0,8 °C · severidad crítica", "Cuartel 3"),
        HistoryEvent("h2", EventType.ACCION, "Hoy", "04:20", "Anti-heladas activado", "Acción automática del sistema local", "Cuartel 3"),
        HistoryEvent("h3", EventType.LECTURA, "Hoy", "04:00", "Lectura programada", "Temperatura 1,2 °C · HR 92 %", "Cuartel 3"),
        HistoryEvent("h4", EventType.ALERTA, "Hoy", "02:30", "Nivel de estanque bajo", "Nivel 22 % · severidad advertencia", "Estación principal"),
        HistoryEvent("h5", EventType.LECTURA, "Hoy", "00:00", "Lectura programada", "Humedad suelo 66 % · Caudal 18,1 L/s", "Cuartel 2"),
        HistoryEvent("h6", EventType.ACCION, "Ayer", "19:05", "Alerta atendida", "Fuga / obstrucción · registrada por Supervisor", "Bombas de impulsión"),
        HistoryEvent("h7", EventType.ALERTA, "Ayer", "18:42", "Fuga / obstrucción detectada", "Caudal 3,8 L/s fuera de rango", "Bombas de impulsión"),
        HistoryEvent("h8", EventType.ALERTA, "Ayer", "15:10", "Humedad de suelo bajo el óptimo", "Humedad suelo 33 %", "Cuartel 1"),
        HistoryEvent("h9", EventType.LECTURA, "Ayer", "12:00", "Lectura programada", "Radiación 920 W/m² · Temp. 24,3 °C", "Cuartel 1")
    )

    private fun SensorEntity.toDomain() = SensorReading(
        type = SensorType.valueOf(typeName),
        value = value,
        status = SensorStatus.fromLabel(statusLabel),
        sensorCode = sensorCode,
        battery = battery,
        lastUpdate = lastUpdate
    )

    private fun ActuatorEntity.toDomain() = Actuator(
        id = id,
        name = name,
        type = ActuatorType.valueOf(typeName),
        isOn = isOn,
        detail = detail
    )

    private fun round1(value: Double): Double = (value * 10).roundToInt() / 10.0
}