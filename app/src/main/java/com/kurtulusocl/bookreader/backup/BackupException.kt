package com.kurtulusocl.bookreader.backup

/** Thrown when a backup cannot be written or read. */
class BackupException(
    val reason: Reason,
    cause: Throwable? = null,
) : Exception(reason.name, cause) {

    enum class Reason {
        /** The backup file could not be written. */
        WRITE_FAILED,

        /** The file could not be read. */
        READ_FAILED,

        /** The file is not a backup of this app, or it is damaged or too large. */
        NOT_A_BACKUP,

        /** The backup was made by a newer version of the app than this one. */
        TOO_NEW,
    }
}
