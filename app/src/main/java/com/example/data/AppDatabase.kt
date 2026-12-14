package com.example.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserProfile::class,
        LevelProgress::class,
        PurchaseRecord::class,
        LoginHistoryRecord::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao

    companion object {
        private fun SupportSQLiteDatabase.existingColumns(tableName: String): Set<String> {
            val cols = mutableSetOf<String>()
            query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) cols.add(cursor.getString(nameIdx))
                }
            }
            return cols
        }

        private fun SupportSQLiteDatabase.addColumnIfMissing(
            tableName: String,
            columnName: String,
            definition: String
        ) {
            if (!existingColumns(tableName).contains(columnName)) {
                execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $definition")
            }
        }

        /**
         * Safe non-destructive bridge from legacy v1..v4 schemas to v5 without ever dropping user rows.
         */
        private fun upgradeLegacyToV5(db: SupportSQLiteDatabase) {
            db.addColumnIfMissing("user_profile", "maxLives", "INTEGER NOT NULL DEFAULT 5")
            db.addColumnIfMissing("user_profile", "lastLifeUpdate", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "magicWandCount", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "cosmicBlastCount", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "isVipSubscribed", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "vipExpiryTimestamp", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "infiniteLivesExpiryTimestamp", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "lastVipDailyClaim", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "lastDailyClaimDay", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "isLoggedIn", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "authProvider", "TEXT NOT NULL DEFAULT 'GUEST'")
            db.addColumnIfMissing("user_profile", "email", "TEXT")
            db.addColumnIfMissing("user_profile", "authUid", "TEXT")
            db.addColumnIfMissing("user_profile", "avatarUrl", "TEXT")
            db.addColumnIfMissing("user_profile", "lastCloudSyncTime", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "securitySignature", "TEXT NOT NULL DEFAULT ''")
            db.addColumnIfMissing("user_profile", "isCheatingDetected", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "lastSecurityScanTime", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "cheatAttemptsCount", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "lastPaymentMethod", "TEXT NOT NULL DEFAULT 'GOOGLE_PLAY'")
            db.addColumnIfMissing("user_profile", "paypalEmail", "TEXT")
            db.addColumnIfMissing("user_profile", "totalPurchasesCount", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "piggyBankCoins", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "piggyBankCapacity", "INTEGER NOT NULL DEFAULT 1000")
            db.addColumnIfMissing("user_profile", "lastLuckyWheelSpinDate", "INTEGER NOT NULL DEFAULT 0")
            db.addColumnIfMissing("user_profile", "freeLuckySpinsCount", "INTEGER NOT NULL DEFAULT 1")
        }

        val MIGRATION_1_5 = object : Migration(1, 5) {
            override fun migrate(db: SupportSQLiteDatabase) = upgradeLegacyToV5(db)
        }

        val MIGRATION_2_5 = object : Migration(2, 5) {
            override fun migrate(db: SupportSQLiteDatabase) = upgradeLegacyToV5(db)
        }

        val MIGRATION_3_5 = object : Migration(3, 5) {
            override fun migrate(db: SupportSQLiteDatabase) = upgradeLegacyToV5(db)
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) = upgradeLegacyToV5(db)
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.addColumnIfMissing("user_profile", "hasRemovedAds", "INTEGER NOT NULL DEFAULT 0")
                db.addColumnIfMissing("user_profile", "hapticsEnabled", "INTEGER NOT NULL DEFAULT 1")
                db.addColumnIfMissing("user_profile", "languageCode", "TEXT NOT NULL DEFAULT 'en'")
                db.addColumnIfMissing("user_profile", "hasAskedNotificationPermission", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.addColumnIfMissing("user_profile", "isAdmin", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_profile_authUid` ON `user_profile` (`authUid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_profile_email` ON `user_profile` (`email`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_user_profile_lastCloudSyncTime` ON `user_profile` (`lastCloudSyncTime`)")

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_level_progress_completed` ON `level_progress` (`completed`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_level_progress_stars` ON `level_progress` (`stars`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_level_progress_highScore` ON `level_progress` (`highScore`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `purchase_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `purchaseToken` TEXT NOT NULL,
                        `orderId` TEXT NOT NULL,
                        `productId` TEXT NOT NULL,
                        `isSubscription` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `entitledApplied` INTEGER NOT NULL,
                        `verificationSource` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_purchase_records_purchaseToken` ON `purchase_records` (`purchaseToken`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_records_orderId` ON `purchase_records` (`orderId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_records_productId` ON `purchase_records` (`productId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_records_status` ON `purchase_records` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_records_timestamp` ON `purchase_records` (`timestamp`)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.addColumnIfMissing("user_profile", "countryCode", "TEXT NOT NULL DEFAULT ''")
                db.addColumnIfMissing("user_profile", "avatarEmoji", "TEXT NOT NULL DEFAULT '🍬'")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `login_history` (
                        `sessionId` TEXT NOT NULL,
                        `accountKey` TEXT NOT NULL,
                        `authUid` TEXT,
                        `email` TEXT,
                        `displayName` TEXT NOT NULL,
                        `provider` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `restoredLevel` INTEGER NOT NULL,
                        `restoredCoins` INTEGER NOT NULL,
                        `restoredLevelsCount` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL,
                        PRIMARY KEY(`sessionId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_login_history_accountKey` ON `login_history` (`accountKey`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_login_history_authUid` ON `login_history` (`authUid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_login_history_timestamp` ON `login_history` (`timestamp`)")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_5,
            MIGRATION_2_5,
            MIGRATION_3_5,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10
        )
    }
}
