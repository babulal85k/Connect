package com.connect.chat.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusItem
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.data.local.models.User
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * ConnectDatabase - Strict On-Device Local SQLite Database.
 * Ensures zero cloud persistence of chats and call records.
 */
class ConnectDatabase(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    private val _dbChangeTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    val dbChangeTrigger = _dbChangeTrigger.asSharedFlow()

    companion object {
        const val DATABASE_NAME = "connect_device_vault.db"
        const val DATABASE_VERSION = 5

        private const val TABLE_USERS = "users"
        private const val TABLE_CONTACTS = "contacts"
        private const val TABLE_CONVERSATIONS = "conversations"
        private const val TABLE_MESSAGES = "messages"
        private const val TABLE_CALL_RECORDS = "call_records"
        private const val TABLE_STATUSES = "statuses"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_USERS (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                phoneOrHandle TEXT NOT NULL,
                email TEXT NOT NULL DEFAULT '',
                phoneNumber TEXT NOT NULL DEFAULT '',
                statusMessage TEXT NOT NULL,
                avatarSeed TEXT NOT NULL,
                isOnline INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_CONTACTS (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                phoneOrHandle TEXT NOT NULL,
                email TEXT NOT NULL DEFAULT '',
                phoneNumber TEXT NOT NULL DEFAULT '',
                statusMessage TEXT NOT NULL,
                avatarSeed TEXT NOT NULL,
                lastSeen INTEGER NOT NULL,
                isOnline INTEGER NOT NULL DEFAULT 0,
                isSaved INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_CONVERSATIONS (
                id TEXT PRIMARY KEY,
                contactId TEXT NOT NULL,
                lastMessage TEXT NOT NULL,
                lastMessageTimestamp INTEGER NOT NULL,
                unreadCount INTEGER NOT NULL DEFAULT 0,
                isPinned INTEGER NOT NULL DEFAULT 0,
                isArchived INTEGER NOT NULL DEFAULT 0,
                isLocked INTEGER NOT NULL DEFAULT 0,
                lastMessageStatus TEXT NOT NULL DEFAULT 'READ',
                FOREIGN KEY (contactId) REFERENCES $TABLE_CONTACTS(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_MESSAGES (
                id TEXT PRIMARY KEY,
                conversationId TEXT NOT NULL,
                senderId TEXT NOT NULL,
                receiverId TEXT NOT NULL,
                content TEXT NOT NULL,
                type TEXT NOT NULL DEFAULT 'TEXT',
                status TEXT NOT NULL DEFAULT 'SENT',
                timestamp INTEGER NOT NULL,
                mediaDurationSeconds INTEGER,
                mediaLocalPath TEXT,
                mediaFileName TEXT,
                mediaMimeType TEXT,
                mediaSizeBytes INTEGER,
                isDeviceOnly INTEGER NOT NULL DEFAULT 1,
                FOREIGN KEY (conversationId) REFERENCES $TABLE_CONVERSATIONS(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_CALL_RECORDS (
                id TEXT PRIMARY KEY,
                contactId TEXT NOT NULL,
                contactName TEXT NOT NULL,
                contactAvatarSeed TEXT NOT NULL,
                callType TEXT NOT NULL,
                direction TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                durationSeconds INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_STATUSES (
                id TEXT PRIMARY KEY,
                ownerId TEXT NOT NULL,
                ownerName TEXT NOT NULL,
                ownerHandle TEXT NOT NULL DEFAULT '',
                ownerAvatarSeed TEXT NOT NULL,
                mediaType TEXT NOT NULL DEFAULT 'TEXT',
                textContent TEXT NOT NULL DEFAULT '',
                caption TEXT NOT NULL DEFAULT '',
                backgroundColorHex TEXT NOT NULL DEFAULT '#00897B',
                mediaLocalPath TEXT,
                mediaMimeType TEXT,
                mediaSizeBytes INTEGER,
                mediaDurationSeconds INTEGER,
                timestamp INTEGER NOT NULL,
                expiresAt INTEGER NOT NULL,
                isViewed INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        // Create indexes for fast lookup
        db.execSQL("CREATE INDEX idx_messages_conversation ON $TABLE_MESSAGES (conversationId, timestamp)")
        db.execSQL("CREATE INDEX idx_conversations_timestamp ON $TABLE_CONVERSATIONS (lastMessageTimestamp DESC)")
        db.execSQL("CREATE INDEX idx_statuses_expires ON $TABLE_STATUSES (expiresAt, timestamp DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN email TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN phoneNumber TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN email TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN phoneNumber TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN isSaved INTEGER NOT NULL DEFAULT 1")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE $TABLE_CONVERSATIONS ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE_CONVERSATIONS ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE $TABLE_MESSAGES ADD COLUMN mediaFileName TEXT")
            db.execSQL("ALTER TABLE $TABLE_MESSAGES ADD COLUMN mediaMimeType TEXT")
            db.execSQL("ALTER TABLE $TABLE_MESSAGES ADD COLUMN mediaSizeBytes INTEGER")
        }
        if (oldVersion < 5) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_STATUSES (
                    id TEXT PRIMARY KEY,
                    ownerId TEXT NOT NULL,
                    ownerName TEXT NOT NULL,
                    ownerHandle TEXT NOT NULL DEFAULT '',
                    ownerAvatarSeed TEXT NOT NULL,
                    mediaType TEXT NOT NULL DEFAULT 'TEXT',
                    textContent TEXT NOT NULL DEFAULT '',
                    caption TEXT NOT NULL DEFAULT '',
                    backgroundColorHex TEXT NOT NULL DEFAULT '#00897B',
                    mediaLocalPath TEXT,
                    mediaMimeType TEXT,
                    mediaSizeBytes INTEGER,
                    mediaDurationSeconds INTEGER,
                    timestamp INTEGER NOT NULL,
                    expiresAt INTEGER NOT NULL,
                    isViewed INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_statuses_expires ON $TABLE_STATUSES (expiresAt, timestamp DESC)")
        }
    }

    private fun notifyChanged() {
        _dbChangeTrigger.tryEmit(Unit)
    }

    // --- User Profile ---

    suspend fun getCurrentUser(): User = withContext(ioDispatcher) {
        val db = readableDatabase
        val cursor = db.query(TABLE_USERS, null, null, null, null, null, null, "1")
        cursor.use {
            if (it.moveToFirst()) {
                User(
                    id = it.getString(it.getColumnIndexOrThrow("id")),
                    name = it.getString(it.getColumnIndexOrThrow("name")),
                    phoneOrHandle = it.getString(it.getColumnIndexOrThrow("phoneOrHandle")),
                    email = it.getString(it.getColumnIndexOrThrow("email")).takeIf { s -> s.isNotBlank() },
                    phoneNumber = it.getString(it.getColumnIndexOrThrow("phoneNumber")).takeIf { s -> s.isNotBlank() },
                    statusMessage = it.getString(it.getColumnIndexOrThrow("statusMessage")),
                    avatarSeed = it.getString(it.getColumnIndexOrThrow("avatarSeed")),
                    isOnline = it.getInt(it.getColumnIndexOrThrow("isOnline")) == 1
                )
            } else {
                // Initialize default user
                val defaultUser = User(
                    id = "usr_" + UUID.randomUUID().toString().substring(0, 8),
                    name = "You",
                    phoneOrHandle = "+1 555-0199",
                    statusMessage = "🔒 Storing chats strictly on this device",
                    avatarSeed = "my_avatar",
                    isOnline = true
                )
                saveUser(defaultUser)
                defaultUser
            }
        }
    }

    suspend fun saveUser(user: User): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", user.id)
            put("name", user.name)
            put("phoneOrHandle", user.phoneOrHandle)
            put("email", user.email ?: "")
            put("phoneNumber", user.phoneNumber ?: "")
            put("statusMessage", user.statusMessage)
            put("avatarSeed", user.avatarSeed)
            put("isOnline", if (user.isOnline) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_USERS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun replaceCurrentUser(user: User): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.delete(TABLE_USERS, null, null)
        val values = ContentValues().apply {
            put("id", user.id)
            put("name", user.name)
            put("phoneOrHandle", user.phoneOrHandle)
            put("email", user.email ?: "")
            put("phoneNumber", user.phoneNumber ?: "")
            put("statusMessage", user.statusMessage)
            put("avatarSeed", user.avatarSeed)
            put("isOnline", if (user.isOnline) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_USERS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    // --- Contacts ---

    suspend fun getAllContacts(): List<Contact> = withContext(ioDispatcher) {
        val list = mutableListOf<Contact>()
        val db = readableDatabase
        val cursor = db.query(TABLE_CONTACTS, null, null, null, null, null, "name ASC")
        cursor.use {
            while (it.moveToNext()) {
                list.add(cursorToContact(it))
            }
        }
        list
    }

    suspend fun saveContact(contact: Contact): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", contact.id)
            put("name", contact.name)
            put("phoneOrHandle", contact.phoneOrHandle)
            put("email", contact.email)
            put("phoneNumber", contact.phoneNumber)
            put("statusMessage", contact.statusMessage)
            put("avatarSeed", contact.avatarSeed)
            put("lastSeen", contact.lastSeen)
            put("isOnline", if (contact.isOnline) 1 else 0)
            put("isSaved", if (contact.isSaved) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_CONTACTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun markContactSaved(contactId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isSaved", 1)
        }
        db.update(TABLE_CONTACTS, values, "id = ?", arrayOf(contactId))
        notifyChanged()
    }

    suspend fun getContact(contactId: String): Contact? = withContext(ioDispatcher) {
        val db = readableDatabase
        val cursor = db.query(TABLE_CONTACTS, null, "id = ?", arrayOf(contactId), null, null, null, "1")
        cursor.use {
            if (it.moveToFirst()) cursorToContact(it) else null
        }
    }

    private fun cursorToContact(it: Cursor): Contact = Contact(
        id = it.getString(it.getColumnIndexOrThrow("id")),
        name = it.getString(it.getColumnIndexOrThrow("name")),
        phoneOrHandle = it.getString(it.getColumnIndexOrThrow("phoneOrHandle")),
        email = it.getString(it.getColumnIndexOrThrow("email")),
        phoneNumber = it.getString(it.getColumnIndexOrThrow("phoneNumber")),
        statusMessage = it.getString(it.getColumnIndexOrThrow("statusMessage")),
        avatarSeed = it.getString(it.getColumnIndexOrThrow("avatarSeed")),
        lastSeen = it.getLong(it.getColumnIndexOrThrow("lastSeen")),
        isOnline = it.getInt(it.getColumnIndexOrThrow("isOnline")) == 1,
        isSaved = it.getInt(it.getColumnIndexOrThrow("isSaved")) == 1
    )

    suspend fun deleteContact(contactId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val convIds = mutableListOf<String>()
        db.query(TABLE_CONVERSATIONS, arrayOf("id"), "contactId = ?", arrayOf(contactId), null, null, null).use { c ->
            while (c.moveToNext()) convIds.add(c.getString(0))
        }
        convIds.forEach { convId ->
            db.delete(TABLE_MESSAGES, "conversationId = ?", arrayOf(convId))
        }
        db.delete(TABLE_CONVERSATIONS, "contactId = ?", arrayOf(contactId))
        db.delete(TABLE_CALL_RECORDS, "contactId = ?", arrayOf(contactId))
        db.delete(TABLE_STATUSES, "ownerId = ?", arrayOf(contactId))
        db.delete(TABLE_CONTACTS, "id = ?", arrayOf(contactId))
        notifyChanged()
    }

    // --- Conversations ---

    suspend fun getAllConversations(): List<Conversation> = withContext(ioDispatcher) {
        val list = mutableListOf<Conversation>()
        val db = readableDatabase
        val query = """
            SELECT c.id, c.contactId, c.lastMessage, c.lastMessageTimestamp, c.unreadCount, 
                   c.isPinned, c.isArchived, c.isLocked, c.lastMessageStatus,
                   ct.name as contactName, ct.phoneOrHandle as contactPhone, ct.avatarSeed as contactAvatar, 
                   ct.isOnline as contactIsOnline
            FROM $TABLE_CONVERSATIONS c
            INNER JOIN $TABLE_CONTACTS ct ON c.contactId = ct.id
            ORDER BY c.isPinned DESC, c.lastMessageTimestamp DESC
        """.trimIndent()

        val cursor = db.rawQuery(query, null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    Conversation(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        contactId = it.getString(it.getColumnIndexOrThrow("contactId")),
                        contactName = it.getString(it.getColumnIndexOrThrow("contactName")),
                        contactPhoneOrHandle = it.getString(it.getColumnIndexOrThrow("contactPhone")),
                        contactAvatarSeed = it.getString(it.getColumnIndexOrThrow("contactAvatar")),
                        lastMessage = it.getString(it.getColumnIndexOrThrow("lastMessage")),
                        lastMessageTimestamp = it.getLong(it.getColumnIndexOrThrow("lastMessageTimestamp")),
                        unreadCount = it.getInt(it.getColumnIndexOrThrow("unreadCount")),
                        isPinned = it.getInt(it.getColumnIndexOrThrow("isPinned")) == 1,
                        isArchived = it.getInt(it.getColumnIndexOrThrow("isArchived")) == 1,
                        isLocked = it.getInt(it.getColumnIndexOrThrow("isLocked")) == 1,
                        isOnline = it.getInt(it.getColumnIndexOrThrow("contactIsOnline")) == 1,
                        lastMessageStatus = try {
                            MessageStatus.valueOf(it.getString(it.getColumnIndexOrThrow("lastMessageStatus")))
                        } catch (e: Exception) {
                            MessageStatus.READ
                        }
                    )
                )
            }
        }
        list
    }

    suspend fun saveConversation(
        conversationId: String,
        contactId: String,
        lastMessage: String,
        timestamp: Long,
        unreadCount: Int = 0,
        isPinned: Boolean = false,
        isArchived: Boolean = false,
        isLocked: Boolean = false,
        lastMessageStatus: MessageStatus = MessageStatus.SENT
    ): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", conversationId)
            put("contactId", contactId)
            put("lastMessage", lastMessage)
            put("lastMessageTimestamp", timestamp)
            put("unreadCount", unreadCount)
            put("isPinned", if (isPinned) 1 else 0)
            put("isArchived", if (isArchived) 1 else 0)
            put("isLocked", if (isLocked) 1 else 0)
            put("lastMessageStatus", lastMessageStatus.name)
        }
        db.insertWithOnConflict(TABLE_CONVERSATIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun setConversationArchived(conversationId: String, archived: Boolean): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isArchived", if (archived) 1 else 0)
        }
        db.update(TABLE_CONVERSATIONS, values, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    suspend fun setConversationLocked(conversationId: String, locked: Boolean): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isLocked", if (locked) 1 else 0)
        }
        db.update(TABLE_CONVERSATIONS, values, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    suspend fun setConversationPinned(conversationId: String, pinned: Boolean): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isPinned", if (pinned) 1 else 0)
        }
        db.update(TABLE_CONVERSATIONS, values, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    suspend fun markConversationRead(conversationId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("unreadCount", 0)
        }
        db.update(TABLE_CONVERSATIONS, values, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    suspend fun getConversationIdByContact(contactId: String): String? = withContext(ioDispatcher) {
        val db = readableDatabase
        db.query(
            TABLE_CONVERSATIONS,
            arrayOf("id"),
            "contactId = ?",
            arrayOf(contactId),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    suspend fun incrementUnreadCount(conversationId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.execSQL(
            "UPDATE $TABLE_CONVERSATIONS SET unreadCount = unreadCount + 1 WHERE id = ?",
            arrayOf(conversationId)
        )
        notifyChanged()
    }

    suspend fun deleteConversation(conversationId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.delete(TABLE_MESSAGES, "conversationId = ?", arrayOf(conversationId))
        db.delete(TABLE_CONVERSATIONS, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    // --- Messages (Device Only) ---

    suspend fun getMessagesForConversation(conversationId: String): List<Message> = withContext(ioDispatcher) {
        val list = mutableListOf<Message>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_MESSAGES,
            null,
            "conversationId = ?",
            arrayOf(conversationId),
            null,
            null,
            "timestamp ASC"
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    Message(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        conversationId = it.getString(it.getColumnIndexOrThrow("conversationId")),
                        senderId = it.getString(it.getColumnIndexOrThrow("senderId")),
                        receiverId = it.getString(it.getColumnIndexOrThrow("receiverId")),
                        content = it.getString(it.getColumnIndexOrThrow("content")),
                        type = try {
                            MessageType.valueOf(it.getString(it.getColumnIndexOrThrow("type")))
                        } catch (e: Exception) {
                            MessageType.TEXT
                        },
                        status = try {
                            MessageStatus.valueOf(it.getString(it.getColumnIndexOrThrow("status")))
                        } catch (e: Exception) {
                            MessageStatus.SENT
                        },
                        timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp")),
                        mediaDurationSeconds = if (it.isNull(it.getColumnIndexOrThrow("mediaDurationSeconds"))) null else it.getInt(it.getColumnIndexOrThrow("mediaDurationSeconds")),
                        mediaLocalPath = it.getString(it.getColumnIndexOrThrow("mediaLocalPath")),
                        mediaFileName = it.getString(it.getColumnIndexOrThrow("mediaFileName")),
                        mediaMimeType = it.getString(it.getColumnIndexOrThrow("mediaMimeType")),
                        mediaSizeBytes = if (it.isNull(it.getColumnIndexOrThrow("mediaSizeBytes"))) null else it.getLong(it.getColumnIndexOrThrow("mediaSizeBytes")),
                        isDeviceOnly = it.getInt(it.getColumnIndexOrThrow("isDeviceOnly")) == 1
                    )
                )
            }
        }
        list
    }

    suspend fun saveMessage(message: Message): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", message.id)
            put("conversationId", message.conversationId)
            put("senderId", message.senderId)
            put("receiverId", message.receiverId)
            put("content", message.content)
            put("type", message.type.name)
            put("status", message.status.name)
            put("timestamp", message.timestamp)
            put("mediaDurationSeconds", message.mediaDurationSeconds)
            put("mediaLocalPath", message.mediaLocalPath)
            put("mediaFileName", message.mediaFileName)
            put("mediaMimeType", message.mediaMimeType)
            put("mediaSizeBytes", message.mediaSizeBytes)
            put("isDeviceOnly", if (message.isDeviceOnly) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_MESSAGES, null, values, SQLiteDatabase.CONFLICT_REPLACE)

        // Also update conversation snippet
        val convValues = ContentValues().apply {
            put("lastMessage", message.content)
            put("lastMessageTimestamp", message.timestamp)
            put("lastMessageStatus", message.status.name)
        }
        db.update(TABLE_CONVERSATIONS, convValues, "id = ?", arrayOf(message.conversationId))
        notifyChanged()
    }

    suspend fun updateMessageStatus(messageId: String, status: MessageStatus): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("status", status.name)
        }
        db.update(TABLE_MESSAGES, values, "id = ?", arrayOf(messageId))
        notifyChanged()
    }

    suspend fun deleteMessage(messageId: String, conversationId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.query(
            TABLE_MESSAGES,
            arrayOf("mediaLocalPath"),
            "id = ?",
            arrayOf(messageId),
            null,
            null,
            null,
            "1"
        ).use { c ->
            if (c.moveToFirst()) {
                LocalMediaManager.deleteLocalVaultFile(context, c.getString(0))
            }
        }
        db.delete(TABLE_MESSAGES, "id = ?", arrayOf(messageId))
        refreshConversationSnippet(db, conversationId)
        notifyChanged()
    }

    suspend fun deleteMessageByRemoteRevoke(targetMessageId: String, senderId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        var conversationId: String? = null
        var mediaPath: String? = null
        var matchesSender = false

        db.query(
            TABLE_MESSAGES,
            arrayOf("conversationId", "senderId", "mediaLocalPath"),
            "id = ?",
            arrayOf(targetMessageId),
            null,
            null,
            null,
            "1"
        ).use { c ->
            if (c.moveToFirst()) {
                conversationId = c.getString(0)
                matchesSender = c.getString(1) == senderId
                mediaPath = c.getString(2)
            }
        }

        val convId = conversationId
        if (matchesSender && convId != null) {
            LocalMediaManager.deleteLocalVaultFile(context, mediaPath)
            db.delete(TABLE_MESSAGES, "id = ?", arrayOf(targetMessageId))
            refreshConversationSnippet(db, convId)
            notifyChanged()
        }
    }

    private fun refreshConversationSnippet(db: SQLiteDatabase, conversationId: String) {
        db.query(
            TABLE_MESSAGES,
            arrayOf("content", "timestamp", "status"),
            "conversationId = ?",
            arrayOf(conversationId),
            null,
            null,
            "timestamp DESC",
            "1"
        ).use { latest ->
            val convValues = if (latest.moveToFirst()) {
                ContentValues().apply {
                    put("lastMessage", latest.getString(0))
                    put("lastMessageTimestamp", latest.getLong(1))
                    put("lastMessageStatus", latest.getString(2))
                }
            } else {
                ContentValues().apply {
                    put("lastMessage", "No messages")
                    put("unreadCount", 0)
                }
            }
            db.update(TABLE_CONVERSATIONS, convValues, "id = ?", arrayOf(conversationId))
        }
    }

    // --- Call Records ---

    suspend fun getAllCallRecords(): List<CallRecord> = withContext(ioDispatcher) {
        val list = mutableListOf<CallRecord>()
        val db = readableDatabase
        val cursor = db.query(TABLE_CALL_RECORDS, null, null, null, null, null, "timestamp DESC")
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    CallRecord(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        contactId = it.getString(it.getColumnIndexOrThrow("contactId")),
                        contactName = it.getString(it.getColumnIndexOrThrow("contactName")),
                        contactAvatarSeed = it.getString(it.getColumnIndexOrThrow("contactAvatarSeed")),
                        callType = try {
                            CallType.valueOf(it.getString(it.getColumnIndexOrThrow("callType")))
                        } catch (e: Exception) {
                            CallType.AUDIO
                        },
                        direction = try {
                            CallDirection.valueOf(it.getString(it.getColumnIndexOrThrow("direction")))
                        } catch (e: Exception) {
                            CallDirection.INCOMING
                        },
                        timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp")),
                        durationSeconds = it.getInt(it.getColumnIndexOrThrow("durationSeconds"))
                    )
                )
            }
        }
        list
    }

    suspend fun saveCallRecord(record: CallRecord): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", record.id)
            put("contactId", record.contactId)
            put("contactName", record.contactName)
            put("contactAvatarSeed", record.contactAvatarSeed)
            put("callType", record.callType.name)
            put("direction", record.direction.name)
            put("timestamp", record.timestamp)
            put("durationSeconds", record.durationSeconds)
        }
        db.insertWithOnConflict(TABLE_CALL_RECORDS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    // --- Status Updates (24h, Saved Contacts Only) ---

    suspend fun saveStatus(status: StatusItem): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", status.id)
            put("ownerId", status.ownerId)
            put("ownerName", status.ownerName)
            put("ownerHandle", status.ownerHandle)
            put("ownerAvatarSeed", status.ownerAvatarSeed)
            put("mediaType", status.mediaType.name)
            put("textContent", status.textContent)
            put("caption", status.caption)
            put("backgroundColorHex", status.backgroundColorHex)
            put("mediaLocalPath", status.mediaLocalPath)
            put("mediaMimeType", status.mediaMimeType)
            if (status.mediaSizeBytes != null) put("mediaSizeBytes", status.mediaSizeBytes) else putNull("mediaSizeBytes")
            if (status.mediaDurationSeconds != null) put("mediaDurationSeconds", status.mediaDurationSeconds) else putNull("mediaDurationSeconds")
            put("timestamp", status.timestamp)
            put("expiresAt", status.expiresAt)
            put("isViewed", if (status.isViewed) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_STATUSES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun getActiveStatuses(now: Long = System.currentTimeMillis()): List<StatusItem> = withContext(ioDispatcher) {
        val wdb = writableDatabase
        wdb.delete(TABLE_STATUSES, "expiresAt <= ?", arrayOf(now.toString()))

        val list = mutableListOf<StatusItem>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_STATUSES,
            null,
            "expiresAt > ?",
            arrayOf(now.toString()),
            null,
            null,
            "timestamp ASC"
        )
        cursor.use {
            while (it.moveToNext()) {
                val sizeIdx = it.getColumnIndexOrThrow("mediaSizeBytes")
                val durIdx = it.getColumnIndexOrThrow("mediaDurationSeconds")
                list.add(
                    StatusItem(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        ownerId = it.getString(it.getColumnIndexOrThrow("ownerId")),
                        ownerName = it.getString(it.getColumnIndexOrThrow("ownerName")),
                        ownerHandle = it.getString(it.getColumnIndexOrThrow("ownerHandle")),
                        ownerAvatarSeed = it.getString(it.getColumnIndexOrThrow("ownerAvatarSeed")),
                        mediaType = try {
                            StatusMediaType.valueOf(it.getString(it.getColumnIndexOrThrow("mediaType")))
                        } catch (_: Exception) {
                            StatusMediaType.TEXT
                        },
                        textContent = it.getString(it.getColumnIndexOrThrow("textContent")),
                        caption = it.getString(it.getColumnIndexOrThrow("caption")),
                        backgroundColorHex = it.getString(it.getColumnIndexOrThrow("backgroundColorHex")),
                        mediaLocalPath = it.getString(it.getColumnIndexOrThrow("mediaLocalPath")),
                        mediaMimeType = it.getString(it.getColumnIndexOrThrow("mediaMimeType")),
                        mediaSizeBytes = if (!it.isNull(sizeIdx)) it.getLong(sizeIdx) else null,
                        mediaDurationSeconds = if (!it.isNull(durIdx)) it.getInt(durIdx) else null,
                        timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp")),
                        expiresAt = it.getLong(it.getColumnIndexOrThrow("expiresAt")),
                        isViewed = it.getInt(it.getColumnIndexOrThrow("isViewed")) == 1
                    )
                )
            }
        }
        list
    }

    suspend fun markStatusViewed(statusId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isViewed", 1)
        }
        db.update(TABLE_STATUSES, values, "id = ?", arrayOf(statusId))
        notifyChanged()
    }

    suspend fun deleteStatus(statusId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.delete(TABLE_STATUSES, "id = ?", arrayOf(statusId))
        notifyChanged()
    }

    suspend fun deleteStatusByOwner(statusId: String, ownerId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val rows = db.delete(TABLE_STATUSES, "id = ? AND ownerId = ?", arrayOf(statusId, ownerId))
        if (rows > 0) {
            notifyChanged()
        }
    }

    // --- Vault & Storage Statistics ---

    suspend fun getStorageStats(): StorageStats = withContext(ioDispatcher) {
        val db = readableDatabase
        var msgCount = 0
        var convCount = 0
        var callCount = 0

        db.rawQuery("SELECT COUNT(*) FROM $TABLE_MESSAGES", null).use {
            if (it.moveToFirst()) msgCount = it.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_CONVERSATIONS", null).use {
            if (it.moveToFirst()) convCount = it.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_CALL_RECORDS", null).use {
            if (it.moveToFirst()) callCount = it.getInt(0)
        }

        val dbFile = context.getDatabasePath(DATABASE_NAME)
        val sizeBytes = if (dbFile.exists()) dbFile.length() else 0L

        StorageStats(
            totalMessagesOnDevice = msgCount,
            totalConversations = convCount,
            totalCallRecords = callCount,
            databaseSizeBytes = sizeBytes,
            cloudRetentionBytes = 0L // Guaranteed 0 bytes in cloud
        )
    }

    suspend fun clearAllDeviceData(): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.execSQL("DELETE FROM $TABLE_MESSAGES")
        db.execSQL("DELETE FROM $TABLE_CONVERSATIONS")
        db.execSQL("DELETE FROM $TABLE_CALL_RECORDS")
        db.execSQL("DELETE FROM $TABLE_STATUSES")
        db.execSQL("VACUUM")
        LocalMediaManager.clearAllLocalMedia(context)
        notifyChanged()
    }

    // --- Seeding default contacts & chats on first install ---

    suspend fun seedSampleDataIfEmpty() = withContext(ioDispatcher) {
        val contacts = getAllContacts()
        if (contacts.isNotEmpty()) return@withContext

        val now = System.currentTimeMillis()
        val c1 = Contact(
            id = "c_sarah",
            name = "Sarah Jenkins",
            phoneOrHandle = "+1 555-0142",
            statusMessage = "Working remotely • Connect User",
            avatarSeed = "sarah",
            lastSeen = now - 1000 * 60 * 5,
            isOnline = true
        )
        val c2 = Contact(
            id = "c_alex",
            name = "Alex Rivera",
            phoneOrHandle = "+1 555-0178",
            statusMessage = "Coffee & Code ☕",
            avatarSeed = "alex",
            lastSeen = now - 1000 * 60 * 45,
            isOnline = false
        )
        val c3 = Contact(
            id = "c_connect_team",
            name = "Connect Security Bot",
            phoneOrHandle = "connect.system",
            statusMessage = "All chats stored only on your device 🛡️",
            avatarSeed = "bot",
            lastSeen = now,
            isOnline = true
        )

        saveContact(c1)
        saveContact(c2)
        saveContact(c3)

        // Seed conversations
        val conv1Id = "conv_sarah"
        val conv2Id = "conv_alex"
        val conv3Id = "conv_bot"

        saveConversation(
            conversationId = conv3Id,
            contactId = c3.id,
            lastMessage = "Welcome! Your chats are stored on your device only. Firebase is used for real-time relay.",
            timestamp = now - 1000 * 60 * 60 * 2,
            unreadCount = 0,
            isPinned = true,
            lastMessageStatus = MessageStatus.READ
        )

        saveConversation(
            conversationId = conv1Id,
            contactId = c1.id,
            lastMessage = "Can we test the video call feature now?",
            timestamp = now - 1000 * 60 * 12,
            unreadCount = 1,
            isPinned = false,
            lastMessageStatus = MessageStatus.DELIVERED
        )

        saveConversation(
            conversationId = conv2Id,
            contactId = c2.id,
            lastMessage = "Sounds good! Catch you later.",
            timestamp = now - 1000 * 60 * 120,
            unreadCount = 0,
            isPinned = false,
            lastMessageStatus = MessageStatus.READ
        )

        // Seed messages for Bot conversation
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv3Id,
                senderId = c3.id,
                receiverId = "me",
                content = "Welcome to Connect! 🚀\n\nThis app is built with a zero-cloud-storage architecture. All your messages, contacts, and logs reside solely in your phone's local storage.",
                type = MessageType.TEXT,
                status = MessageStatus.READ,
                timestamp = now - 1000 * 60 * 60 * 3,
                isDeviceOnly = true
            )
        )
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv3Id,
                senderId = c3.id,
                receiverId = "me",
                content = "Firebase is utilized exclusively as a real-time transit pipe for message delivery and WebRTC call signaling. Once delivered, messages are pruned from the transit queue.",
                type = MessageType.TEXT,
                status = MessageStatus.READ,
                timestamp = now - 1000 * 60 * 60 * 2,
                isDeviceOnly = true
            )
        )

        // Seed messages for Sarah
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv1Id,
                senderId = "me",
                receiverId = c1.id,
                content = "Hey Sarah! Have you checked out the new Connect app?",
                type = MessageType.TEXT,
                status = MessageStatus.READ,
                timestamp = now - 1000 * 60 * 25,
                isDeviceOnly = true
            )
        )
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv1Id,
                senderId = c1.id,
                receiverId = "me",
                content = "Yes! I love that my data is saved only on my phone without being retained in the cloud.",
                type = MessageType.TEXT,
                status = MessageStatus.READ,
                timestamp = now - 1000 * 60 * 20,
                isDeviceOnly = true
            )
        )
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv1Id,
                senderId = c1.id,
                receiverId = "me",
                content = "Can we test the video call feature now?",
                type = MessageType.TEXT,
                status = MessageStatus.DELIVERED,
                timestamp = now - 1000 * 60 * 12,
                isDeviceOnly = true
            )
        )

        // Seed call history
        saveCallRecord(
            CallRecord(
                id = UUID.randomUUID().toString(),
                contactId = c1.id,
                contactName = c1.name,
                contactAvatarSeed = c1.avatarSeed,
                callType = CallType.VIDEO,
                direction = CallDirection.INCOMING,
                timestamp = now - 1000 * 60 * 60 * 24,
                durationSeconds = 245
            )
        )
        saveCallRecord(
            CallRecord(
                id = UUID.randomUUID().toString(),
                contactId = c2.id,
                contactName = c2.name,
                contactAvatarSeed = c2.avatarSeed,
                callType = CallType.AUDIO,
                direction = CallDirection.OUTGOING,
                timestamp = now - 1000 * 60 * 60 * 48,
                durationSeconds = 112
            )
        )
        saveCallRecord(
            CallRecord(
                id = UUID.randomUUID().toString(),
                contactId = c1.id,
                contactName = c1.name,
                contactAvatarSeed = c1.avatarSeed,
                callType = CallType.AUDIO,
                direction = CallDirection.MISSED,
                timestamp = now - 1000 * 60 * 60 * 72,
                durationSeconds = 0
            )
        )
    }
}
