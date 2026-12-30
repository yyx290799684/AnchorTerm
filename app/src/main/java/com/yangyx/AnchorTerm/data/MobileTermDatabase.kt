package com.yangyx.AnchorTerm.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID

@Database(
    entities = [
        SessionEntity::class,
        KnownHostEntity::class,
        SshKeyEntity::class,
        TransferRecordEntity::class,
        CredentialEntity::class,
        GroupEntity::class,
        ShortcutProfileEntity::class,
        MacroEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class MobileTermDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun knownHostDao(): KnownHostDao
    abstract fun sshKeyDao(): SshKeyDao
    abstract fun transferRecordDao(): TransferRecordDao
    abstract fun credentialDao(): CredentialDao
    abstract fun groupDao(): GroupDao
    abstract fun shortcutProfileDao(): ShortcutProfileDao
    abstract fun macroDao(): MacroDao

    companion object {
        @Volatile
        private var INSTANCE: MobileTermDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `credentials` (
                        `id` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `authType` TEXT NOT NULL,
                        `keyId` TEXT,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `session_groups` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_session_groups_name` ON `session_groups` (`name`)"
                )
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `credentialId` TEXT")

                // Preserve existing distinct session group names as managed groups.
                val now = System.currentTimeMillis()
                val existingGroups = mutableListOf<String>()
                db.query("SELECT DISTINCT `groupName` FROM `sessions`").use { cursor ->
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(0)?.trim().orEmpty()
                        if (name.isNotEmpty()) existingGroups.add(name)
                    }
                }
                if ("Default" !in existingGroups) {
                    existingGroups.add(0, "Default")
                }
                existingGroups.distinct().forEachIndexed { idx, groupName ->
                    db.execSQL(
                        "INSERT OR IGNORE INTO `session_groups` (`id`, `name`, `notes`, `sortOrder`, `createdAt`) VALUES (?, ?, ?, ?, ?)",
                        arrayOf<Any>(UUID.randomUUID().toString(), groupName, "", idx, now)
                    )
                }
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `shortcut_profiles` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `itemsJson` TEXT NOT NULL,
                        `isBuiltIn` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `shortcutProfileId` TEXT")
                db.execSQL("ALTER TABLE `session_groups` ADD COLUMN `shortcutProfileId` TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `shortcut_profiles` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'COMBO'")
                db.execSQL("ALTER TABLE `shortcut_profiles` ADD COLUMN `keyProfileId` TEXT")
                db.execSQL("ALTER TABLE `shortcut_profiles` ADD COLUMN `phraseProfileId` TEXT")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `portForwardsJson` TEXT NOT NULL DEFAULT '[]'")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sessions` ADD COLUMN `logonActionsJson` TEXT NOT NULL DEFAULT '[]'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `macros` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `isSecret` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_macros_name` ON `macros` (`name`)")
            }
        }

        fun getInstance(context: Context): MobileTermDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MobileTermDatabase::class.java,
                    "mobileterm.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
