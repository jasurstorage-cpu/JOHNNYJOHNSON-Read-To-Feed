package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "imported_backups")
data class ImportedBackupEntity(
    @PrimaryKey
    @ColumnInfo(name = "backupKey")
    val backupKey: String,

    @ColumnInfo(name = "importedAt")
    val importedAt: Long = System.currentTimeMillis()
)
