package com.kurtulusocl.bookreader.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.kurtulusocl.bookreader.R

/**
 * Version 2 added the language of each book and the character offset of the reading position.
 * Version 3 added the format of each book (existing books are PDFs) and the bookmarks.
 * Version 4 added whether a book is finished and how many characters it has.
 * Every step is migrated automatically; no data is lost.
 */
@Database(
    entities = [
        BookEntity::class,
        ReadingPositionEntity::class,
        PageTextEntity::class,
        BookmarkEntity::class,
    ],
    version = 4,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
    ],
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun bookDao(): BookDao

    abstract fun pageTextDao(): PageTextDao

    abstract fun bookmarkDao(): BookmarkDao

    companion object {
        fun create(context: Context): AppDatabase {
            val appContext = context.applicationContext
            return Room.databaseBuilder(
                appContext,
                AppDatabase::class.java,
                appContext.getString(R.string.database_name),
            ).build()
        }
    }
}
