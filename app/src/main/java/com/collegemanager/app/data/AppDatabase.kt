package com.collegemanager.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Subject::class, ClassSchedule::class, Attendance::class, Marks::class, SemesterRecord::class,
        Holiday::class, ExtraClass::class, ExamEvent::class],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun subjectDao(): SubjectDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun marksDao(): MarksDao
    abstract fun semesterDao(): SemesterDao
    abstract fun holidayDao(): HolidayDao
    abstract fun extraClassDao(): ExtraClassDao
    abstract fun examEventDao(): ExamEventDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE marks ADD COLUMN internalsCombined INTEGER NOT NULL DEFAULT -1"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `semester_records` (" +
                        "`semesterNumber` INTEGER NOT NULL, " +
                        "`sgpa` REAL NOT NULL, " +
                        "`credits` INTEGER NOT NULL DEFAULT 20, " +
                        "PRIMARY KEY(`semesterNumber`))"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE marks ADD COLUMN directTotal INTEGER NOT NULL DEFAULT -1"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE class_schedules ADD COLUMN room TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `holidays` (" +
                        "`date` TEXT NOT NULL, PRIMARY KEY(`date`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `extra_classes` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`subjectId` INTEGER NOT NULL, " +
                        "`date` TEXT NOT NULL, " +
                        "`startMinutes` INTEGER NOT NULL, " +
                        "`endMinutes` INTEGER NOT NULL, " +
                        "`room` TEXT NOT NULL DEFAULT '')"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `exam_events` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`subjectName` TEXT NOT NULL DEFAULT '', " +
                        "`dateMillis` INTEGER NOT NULL, " +
                        "`type` TEXT NOT NULL DEFAULT 'EXAM')"
                )
            }
        }

        @Volatile private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "college_manager.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { instance = it }
            }
    }
}
