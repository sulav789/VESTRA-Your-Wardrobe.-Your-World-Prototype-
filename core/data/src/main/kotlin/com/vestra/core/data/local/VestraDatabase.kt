package com.vestra.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        BodyModelEntity::class,
        ClothingItemEntity::class,
        GarmentMetadataEntity::class,
        SavedOutfitEntity::class,
        OutfitGarmentEntity::class,
        UserPreferencesEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(VestraTypeConverters::class)
abstract class VestraDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun bodyModelDao(): BodyModelDao
    abstract fun clothingItemDao(): ClothingItemDao
    abstract fun savedOutfitDao(): SavedOutfitDao
    abstract fun userPreferencesDao(): UserPreferencesDao

    companion object {
        const val DATABASE_NAME = "vestra_local.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE body_models ADD COLUMN anatomyProfile TEXT NOT NULL DEFAULT '{}'"
                )
                db.execSQL(
                    "ALTER TABLE garment_metadata ADD COLUMN partLayout TEXT NOT NULL DEFAULT '{}'"
                )
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        fun create(context: Context): VestraDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                VestraDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(*MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys=ON;")
                    }
                })
                .build()
    }
}
