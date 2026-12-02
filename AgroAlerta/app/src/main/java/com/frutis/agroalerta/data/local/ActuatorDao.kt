package com.frutis.agroalerta.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "actuators")
data class ActuatorEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "station_id") val stationId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "type_name") val typeName: String,
    @ColumnInfo(name = "is_on") val isOn: Boolean,
    @ColumnInfo(name = "detail") val detail: String
)

@Dao
interface ActuatorDao {
    @Query("SELECT * FROM actuators WHERE station_id = :stationId")
    fun observeByStation(stationId: String): Flow<List<ActuatorEntity>>

    @Query("SELECT * FROM actuators")
    fun observeAll(): Flow<List<ActuatorEntity>>

    @Query("SELECT * FROM actuators WHERE station_id = :stationId")
    suspend fun getByStation(stationId: String): List<ActuatorEntity>

    @Query("UPDATE actuators SET is_on = :isOn WHERE id = :actuatorId")
    suspend fun updateState(actuatorId: String, isOn: Boolean)
}