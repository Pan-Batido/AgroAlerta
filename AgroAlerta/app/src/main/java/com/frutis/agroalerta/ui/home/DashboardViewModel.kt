package com.frutis.agroalerta.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frutis.agroalerta.data.TelemetryRepository
import com.frutis.agroalerta.data.local.ActuatorEntity
import com.frutis.agroalerta.data.local.SensorEntity
import com.frutis.agroalerta.data.model.Actuator
import com.frutis.agroalerta.data.model.SensorReading
import com.frutis.agroalerta.data.model.SensorType
import com.frutis.agroalerta.data.model.Station
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardState(
    val stations: List<Station>,
    val station: Station,
    val readings: List<SensorReading>,
    val actuators: List<Actuator>,
    val allSensors: List<SensorEntity> = emptyList(),
    val allActuators: List<ActuatorEntity> = emptyList(),
    val lastSync: String,
    val offline: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(private val repository: TelemetryRepository) : ViewModel() {

    private val selectedStationId = MutableStateFlow("c3")

    val state: StateFlow<DashboardState> = selectedStationId
        .flatMapLatest { stationId ->
            val station = repository.station(stationId)
            combine(
                repository.observeReadings(stationId),
                repository.observeActuators(stationId),
                repository.observeAllSensors(),
                repository.observeAllActuators()
            ) { readings, actuators, allSensors, allActuators ->
                DashboardState(
                    stations = repository.stations,
                    station = station,
                    readings = readings,
                    actuators = actuators,
                    allSensors = allSensors,
                    allActuators = allActuators,
                    lastSync = repository.lastSync,
                    offline = false
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardState(
                stations = repository.stations,
                station = repository.station("c3"),
                readings = emptyList(),
                actuators = emptyList(),
                lastSync = repository.lastSync,
                offline = false
            )
        )

    fun selectStation(stationId: String) {
        selectedStationId.value = stationId
    }

    fun updateSensorStatus(type: SensorType, newStatus: String) {
        viewModelScope.launch {
            repository.updateSensorStatus(selectedStationId.value, type, newStatus)
        }
    }

    fun toggleActuator(actuator: Actuator) {
        viewModelScope.launch {
            repository.toggleActuator(actuator.id, !actuator.isOn)
        }
    }

    fun readingHistory(type: SensorType) =
        repository.readingHistory(selectedStationId.value, type)
}