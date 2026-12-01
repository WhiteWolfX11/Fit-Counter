package com.fitcounter.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Product::class, FoodPackage::class, Entry::class, Meal::class, MealItem::class, Goals::class, MealLog::class, WeightEntry::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): FitDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "fitcounter.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build().also { instance = it }
        }
    }
}

/** v1 → v2: typy produktów, sztuki, instancje (daty), grupowanie posiłków. Zachowuje dane użytkownika. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE products ADD COLUMN kind INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE products ADD COLUMN pieces INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE packages ADD COLUMN isOpened INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE packages ADD COLUMN purchasedAt INTEGER")
        db.execSQL("ALTER TABLE packages ADD COLUMN expiresAt INTEGER")
        db.execSQL("ALTER TABLE entries ADD COLUMN mealLogId INTEGER")
        db.execSQL("ALTER TABLE goals ADD COLUMN male INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE goals ADD COLUMN age INTEGER NOT NULL DEFAULT 30")
        db.execSQL("ALTER TABLE goals ADD COLUMN heightCm REAL NOT NULL DEFAULT 180")
        db.execSQL("ALTER TABLE goals ADD COLUMN activity REAL NOT NULL DEFAULT 1.55")
        db.execSQL("ALTER TABLE goals ADD COLUMN weeklyChangeKg REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE goals ADD COLUMN targetWeightKg REAL")
        db.execSQL("ALTER TABLE goals ADD COLUMN autoTune INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE goals ADD COLUMN lastTunedAt INTEGER")
        db.execSQL("CREATE TABLE IF NOT EXISTS weights (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, timestamp INTEGER NOT NULL, kg REAL NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_weights_timestamp ON weights (timestamp)")
        db.execSQL("CREATE TABLE IF NOT EXISTS meal_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, mealId INTEGER, name TEXT NOT NULL, timestamp INTEGER NOT NULL)")
    }
}

/** v2 → v3: skład produktu (do oceny). */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE products ADD COLUMN ingredients TEXT")
    }
}
