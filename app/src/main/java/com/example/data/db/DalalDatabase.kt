package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserEntity::class,
        CategoryEntity::class,
        LocationEntity::class,
        ListingEntity::class,
        ListingImageEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        PackageEntity::class,
        WalletEntity::class,
        WalletLedgerEntity::class,
        PaymentRequestEntity::class,
        UserSubscriptionEntity::class,
        ListingPromotionEntity::class,
        ReportEntity::class,
        AuditLogEntity::class,
        IdempotencyKeyEntity::class,
        AppSettingEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class DalalDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun catalogDao(): CatalogDao
    abstract fun listingDao(): ListingDao
    abstract fun chatDao(): ChatDao
    abstract fun financeDao(): FinanceDao
    abstract fun adminDao(): AdminDao

    companion object {
        @Volatile
        private var INSTANCE: DalalDatabase? = null

        fun getInstance(context: Context): DalalDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DalalDatabase::class.java,
                    "souq_dalal.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
