package com.gymapp.data

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Opens the database at its usual place ("gym.db"), upgrading older versions step by step. */
fun openAndroidDatabase(context: Context): GymDatabase =
    Room.databaseBuilder(context.applicationContext, GymDatabase::class.java, "gym.db")
        .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
        .build()


/**
 * v11 auto-saves named meals: every meal name already logged becomes a saved food
 * (with its most recent values) unless a saved food of that name exists.
 */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val uuid = "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || substr(hex(randomblob(2)), 2) || '-' || " +
            "substr('89ab', 1 + (abs(random()) % 4), 1) || substr(hex(randomblob(2)), 2) || '-' || hex(randomblob(6)))"
        db.execSQL(
            """
            INSERT INTO `saved_item` (`uuid`, `kind`, `name`, `createdAt`, `calories`, `fatG`, `proteinG`, `carbsG`, `ml`, `creatineG`)
            SELECT $uuid, 'FOOD', trim(m.`name`), m.`loggedAt`, m.`calories`, m.`fatG`, m.`proteinG`, m.`carbsG`, 0, 0.0
            FROM `meal` m
            WHERE trim(m.`name`) != ''
              AND m.`id` = (SELECT m2.`id` FROM `meal` m2 WHERE lower(trim(m2.`name`)) = lower(trim(m.`name`))
                            ORDER BY m2.`loggedAt` DESC, m2.`id` DESC LIMIT 1)
              AND NOT EXISTS (SELECT 1 FROM `saved_item` s WHERE s.`kind` = 'FOOD' AND lower(trim(s.`name`)) = lower(trim(m.`name`)))
            """.trimIndent(),
        )
    }
}

/** v10 lets one exercise belong to several supersets (each over its own run of sets). */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("DROP INDEX IF EXISTS `index_superset_member_entryId`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_superset_member_entryId` ON `superset_member` (`entryId`)")
    }
}

/** v9 lets a superset be ended at a set. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `superset_member` ADD COLUMN `endSetIndex` INTEGER")
    }
}

/** v8 adds progress photos. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `progress_photo` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `takenAt` INTEGER NOT NULL, `photoPath` TEXT NOT NULL, `title` TEXT NOT NULL, `muscleGroup` TEXT, `description` TEXT NOT NULL, `weightLb` REAL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_progress_photo_date` ON `progress_photo` (`date`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_progress_photo_uuid` ON `progress_photo` (`uuid`)")
    }
}

/** v7 adds saved foods and drinks for quick re-logging. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `saved_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `calories` INTEGER NOT NULL, `fatG` REAL NOT NULL, `proteinG` REAL NOT NULL, `carbsG` REAL NOT NULL, `ml` INTEGER NOT NULL, `creatineG` REAL NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_saved_item_uuid` ON `saved_item` (`uuid`)")
    }
}

/** v6 remembers which routine start an entry came from, for dividers between routines. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise_entry` ADD COLUMN `routineRun` TEXT")
        db.execSQL("ALTER TABLE `exercise_entry` ADD COLUMN `routineName` TEXT")
    }
}

/** v5 lets routines contain supersets. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `routine_exercise` ADD COLUMN `supersetGroup` INTEGER")
    }
}

/** v4 drops supplements and records creatine mixed into water. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `water` ADD COLUMN `creatineG` REAL NOT NULL DEFAULT 0")
        db.execSQL("DROP TABLE IF EXISTS `supplement`")
    }
}

/** v3 adds food tracking: body weight, meals, water and supplements. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `body_weight` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL, `weightLb` REAL NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_body_weight_date` ON `body_weight` (`date`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_body_weight_uuid` ON `body_weight` (`uuid`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `meal` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL, `name` TEXT NOT NULL, `photoPath` TEXT, `calories` INTEGER NOT NULL, `fatG` REAL NOT NULL, `proteinG` REAL NOT NULL, `carbsG` REAL NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_date` ON `meal` (`date`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_meal_uuid` ON `meal` (`uuid`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `water` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL, `ml` INTEGER NOT NULL, `calories` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_water_date` ON `water` (`date`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_water_uuid` ON `water` (`uuid`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `supplement` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `uuid` TEXT NOT NULL, `date` INTEGER NOT NULL, `loggedAt` INTEGER NOT NULL, `name` TEXT NOT NULL, `amount` TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplement_date` ON `supplement` (`date`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_supplement_uuid` ON `supplement` (`uuid`)")
    }
}

/** v2 adds routines. Existing workout data is untouched. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `routine` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`uuid` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_routine_uuid` ON `routine` (`uuid`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `routine_exercise` (`routineId` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                "`exerciseId` INTEGER NOT NULL, PRIMARY KEY(`routineId`, `position`), " +
                "FOREIGN KEY(`routineId`) REFERENCES `routine`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`exerciseId`) REFERENCES `exercise`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_routine_exercise_exerciseId` ON `routine_exercise` (`exerciseId`)")
    }
}
