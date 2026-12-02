package com.frutis.agroalerta.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sensors")
data class SensorEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "station_id") val stationId: String,
    @ColumnInfo(name = "type_name") val typeName: String,
    @ColumnInfo(name = "value") val value: Double,
    @ColumnInfo(name = "status_label") val statusLabel: String, // "OK", "En mantención", "Error"
    @ColumnInfo(name = "sensor_code") val sensorCode: String,
    @ColumnInfo(name = "battery") val battery: Int,
    @ColumnInfo(name = "last_update") val lastUpdate: String
)

@Dao
interface SensorDao {
    @Query("SELECT * FROM sensors WHERE station_id = :stationId")
    fun observeByStation(stationId: String): Flow<List<SensorEntity>>

    @Query("SELECT * FROM sensors")
    fun observeAll(): Flow<List<SensorEntity>>

    @Query("SELECT * FROM sensors WHERE station_id = :stationId")
    suspend fun getByStation(stationId: String): List<SensorEntity>

    @Query("UPDATE sensors SET status_label = :newStatus WHERE station_id = :stationId AND type_name = :typeName")
    suspend fun updateStatus(stationId: String, typeName: String, newStatus: String)
}