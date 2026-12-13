package com.callassistant.ai.data.repository

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.callassistant.ai.data.model.CallHistoryEntry
import com.callassistant.ai.data.model.CallHistoryType
import com.callassistant.ai.data.model.PhoneContactEntry
import java.io.ByteArrayOutputStream

object PhoneDataRepository {

    private const val TAG = "CallAssistantData"

    fun loadCallHistory(context: Context, limit: Int = 250): List<CallHistoryEntry> {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return emptyList()

        val result = mutableListOf<CallHistoryEntry>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION
        )

        return try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)

                while (cursor.moveToNext() && result.size < limit) {
                    val number = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    val cachedName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() } else null
                    val rawType = if (typeIdx >= 0) cursor.getInt(typeIdx) else 0
                    val dateMillis = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val duration = if (durIdx >= 0) cursor.getLong(durIdx) else 0L
                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else (result.size.toLong() + 1L)

                    result.add(
                        CallHistoryEntry(
                            id = id,
                            number = number.ifEmpty { "Unknown" },
                            cachedName = cachedName,
                            type = mapCallLogType(rawType),
                            dateMillis = dateMillis,
                            durationSeconds = duration
                        )
                    )
                }
            }
            result
        } catch (se: SecurityException) {
            Log.w(TAG, "Call log read denied: ${se.message}")
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "Call log read failed: ${e.message}")
            emptyList()
        }
    }

    fun loadContacts(context: Context): List<PhoneContactEntry> {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) return emptyList()

        val result = mutableListOf<PhoneContactEntry>()
        val seenKeys = HashSet<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone._ID,
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
            ContactsContract.CommonDataKinds.Phone.ACCOUNT_TYPE_AND_DATA_SET
        )

        return try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
                val contactIdIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val lookupIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI)
                val accIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.ACCOUNT_TYPE_AND_DATA_SET)

                while (cursor.moveToNext()) {
                    val number = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    if (number.isBlank()) continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val displayName = name.ifEmpty { number }
                    val digits = normalizeDigits(number)
                    val dedupKey = "${displayName.lowercase()}|$digits"
                    if (!seenKeys.add(dedupKey)) continue

                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else (result.size.toLong() + 1L)
                    val contactId = if (contactIdIdx >= 0) cursor.getLong(contactIdIdx) else id
                    val lookupKey = if (lookupIdx >= 0) cursor.getString(lookupIdx) else null
                    val photoUri = if (photoIdx >= 0) cursor.getString(photoIdx) else null
                    val accountType = if (accIdx >= 0) cursor.getString(accIdx) else null

                    result.add(
                        PhoneContactEntry(
                            id = id,
                            contactId = contactId,
                            lookupKey = lookupKey,
                            displayName = displayName,
                            phoneNumber = number,
                            normalizedDigits = digits,
                            photoUri = photoUri,
                            accountHint = formatAccountHint(accountType)
                        )
                    )
                }
            }
            result
        } catch (se: SecurityException) {
            Log.w(TAG, "Contacts read denied: ${se.message}")
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "Contacts read failed: ${e.message}")
            emptyList()
        }
    }

    fun createContact(
        context: Context,
        name: String,
        phoneNumber: String,
        photoBytes: ByteArray?
    ): Result<Unit> = runCatching {
        val trimmedName = name.trim()
        val trimmedPhone = phoneNumber.trim()
        require(trimmedName.isNotEmpty()) { "Contact name cannot be empty" }
        require(trimmedPhone.isNotEmpty()) { "Phone number cannot be empty" }

        val ops = ArrayList<ContentProviderOperation>()
        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .build()
        )
        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, trimmedName)
                .build()
        )
        ops.add(
            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                )
                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, trimmedPhone)
                .withValue(
                    ContactsContract.CommonDataKinds.Phone.TYPE,
                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                )
                .build()
        )
        if (photoBytes != null) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                    .build()
            )
        }
        context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
    }

    fun updateContact(
        context: Context,
        contactId: Long,
        dataRowId: Long,
        newName: String,
        newPhoneNumber: String,
        photoBytes: ByteArray?
    ): Result<Unit> = runCatching {
        val trimmedName = newName.trim()
        val trimmedPhone = newPhoneNumber.trim()
        require(trimmedName.isNotEmpty()) { "Contact name cannot be empty" }
        require(trimmedPhone.isNotEmpty()) { "Phone number cannot be empty" }

        val rawContactId = findWritableRawContactId(context, contactId, dataRowId)
        if (rawContactId == null) {
            // Contact only exists in a read-only external account (e.g., WhatsApp/Meet);
            // create an editable local contact entry that aggregates with it.
            createContact(context, trimmedName, trimmedPhone, photoBytes).getOrThrow()
            return@runCatching
        }

        val ops = ArrayList<ContentProviderOperation>()

        // Update or insert StructuredName (update GIVEN_NAME/FAMILY_NAME too so
        // ContactsProvider does not recompute the old DISPLAY_NAME from parts)
        val hasNameRow = hasDataRow(
            context,
            rawContactId,
            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
        )
        if (hasNameRow) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(
                            rawContactId.toString(),
                            ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                        )
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, trimmedName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, trimmedName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME, null)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, null)
                    .build()
            )
        } else {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                    .withValue(
                        ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, trimmedName)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, trimmedName)
                    .build()
            )
        }

        // Update phone number on the same writable raw contact
        val phoneRawId = findRawContactIdForDataRow(context, dataRowId)
        if (phoneRawId == rawContactId) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                    .withSelection("${ContactsContract.Data._ID}=?", arrayOf(dataRowId.toString()))
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, trimmedPhone)
                    .build()
            )
        } else {
            val existingPhoneRow = findPhoneDataRowId(context, rawContactId)
            if (existingPhoneRow != null) {
                ops.add(
                    ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                        .withSelection("${ContactsContract.Data._ID}=?", arrayOf(existingPhoneRow.toString()))
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, trimmedPhone)
                        .build()
                )
            } else {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, trimmedPhone)
                        .withValue(
                            ContactsContract.CommonDataKinds.Phone.TYPE,
                            ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                        )
                        .build()
                )
            }
        }

        // Update or insert photo if selected
        if (photoBytes != null) {
            val hasPhotoRow = hasDataRow(
                context,
                rawContactId,
                ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE
            )
            if (hasPhotoRow) {
                ops.add(
                    ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                        .withSelection(
                            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                            arrayOf(
                                rawContactId.toString(),
                                ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE
                            )
                        )
                        .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                        .build()
                )
            } else {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                        .build()
                )
            }
        }

        context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
    }

    fun deleteContact(context: Context, contactId: Long): Result<Unit> = runCatching {
        val deletedRaw = context.contentResolver.delete(
            ContactsContract.RawContacts.CONTENT_URI,
            "${ContactsContract.RawContacts.CONTACT_ID}=?",
            arrayOf(contactId.toString())
        )
        if (deletedRaw <= 0) {
            val contactUri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
            val fallback = context.contentResolver.delete(contactUri, null, null)
            require(fallback > 0) { "Contact could not be deleted (may be read-only)" }
        }
    }

    fun isContactStarred(context: Context, contactId: Long): Boolean {
        return runCatching {
            context.contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(ContactsContract.Contacts.STARRED),
                "${ContactsContract.Contacts._ID}=?",
                arrayOf(contactId.toString()),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) == 1 else false
            } ?: false
        }.getOrDefault(false)
    }

    fun setContactStarred(context: Context, contactId: Long, starred: Boolean): Result<Unit> = runCatching {
        val values = ContentValues().apply {
            put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
        }
        val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        context.contentResolver.update(uri, values, null, null)
    }

    fun decodeAndCompressPhoto(context: Context, uri: Uri): ByteArray? {
        return runCatching {
            val stream = context.contentResolver.openInputStream(uri) ?: return null
            val decoded = stream.use { BitmapFactory.decodeStream(it) } ?: return null
            val maxDim = 256
            val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
            val resized = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }
            ByteArrayOutputStream().use { baos ->
                resized.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                baos.toByteArray()
            }
        }.getOrNull()
    }

    fun loadContactBitmap(context: Context, photoUri: String?): Bitmap? {
        if (photoUri.isNullOrBlank()) return null
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(photoUri))?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    }

    fun getContactLookupUri(contactId: Long, lookupKey: String?): Uri {
        return if (!lookupKey.isNullOrBlank()) {
            ContactsContract.Contacts.getLookupUri(contactId, lookupKey)
        } else {
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
        }
    }

    private fun findRawContactIdForDataRow(context: Context, dataRowId: Long): Long? {
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.RAW_CONTACT_ID),
            "${ContactsContract.Data._ID}=?",
            arrayOf(dataRowId.toString()),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getLong(0)
        }
        return null
    }

    private fun findPhoneDataRowId(context: Context, rawContactId: Long): Long? {
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID),
            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
            arrayOf(rawContactId.toString(), ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getLong(0)
        }
        return null
    }

    private fun findWritableRawContactId(
        context: Context,
        contactId: Long,
        dataRowId: Long
    ): Long? {
        val preferredRawId = findRawContactIdForDataRow(context, dataRowId)
        val candidates = mutableListOf<Pair<Long, String?>>()
        context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(
                ContactsContract.RawContacts._ID,
                ContactsContract.RawContacts.ACCOUNT_TYPE
            ),
            "${ContactsContract.RawContacts.CONTACT_ID}=? AND ${ContactsContract.RawContacts.DELETED}=0",
            arrayOf(contactId.toString()),
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
            val accIdx = cursor.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val acc = if (accIdx >= 0) cursor.getString(accIdx) else null
                candidates.add(id to acc)
            }
        }

        val writable = candidates.filter { (_, acc) -> !isKnownReadOnlyAccount(acc) }
        return writable.firstOrNull { it.first == preferredRawId }?.first
            ?: writable.firstOrNull { it.second.equals("com.google", ignoreCase = true) }?.first
            ?: writable.firstOrNull { it.second == null }?.first
            ?: writable.firstOrNull()?.first
    }

    private fun isKnownReadOnlyAccount(accountType: String?): Boolean {
        if (accountType == null) return false
        return accountType.contains("whatsapp", ignoreCase = true) ||
            accountType.contains("telegram", ignoreCase = true) ||
            accountType.contains("tachyon", ignoreCase = true) ||
            accountType.contains("duo", ignoreCase = true) ||
            accountType.contains("signal", ignoreCase = true) ||
            accountType.contains("truecaller", ignoreCase = true) ||
            accountType.contains("snapchat", ignoreCase = true) ||
            accountType.contains("viber", ignoreCase = true) ||
            accountType.contains("imo", ignoreCase = true)
    }

    fun enrichHistoryWithContacts(
        history: List<CallHistoryEntry>,
        contacts: List<PhoneContactEntry>
    ): List<CallHistoryEntry> {
        if (history.isEmpty() || contacts.isEmpty()) return history
        val nameByDigits = HashMap<String, String>(contacts.size)
        for (contact in contacts) {
            if (contact.normalizedDigits.isNotEmpty() && !nameByDigits.containsKey(contact.normalizedDigits)) {
                nameByDigits[contact.normalizedDigits] = contact.displayName
            }
        }
        return history.map { entry ->
            val digits = normalizeDigits(entry.number)
            val liveName = nameByDigits[digits]
            if (liveName != null && liveName != entry.cachedName) {
                entry.copy(cachedName = liveName)
            } else {
                entry
            }
        }
    }

    private fun hasDataRow(context: Context, rawContactId: Long, mimeType: String): Boolean {
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID),
            "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
            arrayOf(rawContactId.toString(), mimeType),
            null
        )?.use { cursor ->
            return cursor.moveToFirst()
        }
        return false
    }

    fun normalizeDigits(phone: String): String {
        val digitsOnly = phone.filter { it.isDigit() }
        return if (digitsOnly.length > 10) digitsOnly.takeLast(10) else digitsOnly
    }

    fun nameToT9Digits(name: String): String = buildString(name.length) {
        for (ch in name.lowercase()) {
            val mapped = when (ch) {
                'a', 'b', 'c' -> '2'
                'd', 'e', 'f' -> '3'
                'g', 'h', 'i' -> '4'
                'j', 'k', 'l' -> '5'
                'm', 'n', 'o' -> '6'
                'p', 'q', 'r', 's' -> '7'
                't', 'u', 'v' -> '8'
                'w', 'x', 'y', 'z' -> '9'
                else -> null
            }
            if (mapped != null) append(mapped)
        }
    }

    /**
     * Predictive keypad matching combining partial phone number digits and T9 name digits.
     * Triggers as soon as 2+ digits are typed, returning prioritized matches.
     */
    fun searchKeypadMatches(
        contacts: List<PhoneContactEntry>,
        typedInput: String,
        maxResults: Int = 5
    ): List<PhoneContactEntry> {
        val digits = typedInput.filter { it.isDigit() }
        if (digits.length < 2) return emptyList()

        return contacts
            .mapNotNull { contact ->
                val rawPhoneDigits = contact.phoneNumber.filter { it.isDigit() }
                val t9Name = nameToT9Digits(contact.displayName)
                val rank = when {
                    contact.normalizedDigits.startsWith(digits) -> 0
                    rawPhoneDigits.contains(digits) || contact.normalizedDigits.contains(digits) -> 1
                    t9Name.startsWith(digits) -> 2
                    t9Name.contains(digits) -> 3
                    else -> return@mapNotNull null
                }
                rank to contact
            }
            .sortedWith(compareBy({ it.first }, { it.second.displayName.lowercase() }))
            .take(maxResults)
            .map { it.second }
    }

    fun findContactByNumber(
        contacts: List<PhoneContactEntry>,
        phoneNumber: String
    ): PhoneContactEntry? {
        val target = normalizeDigits(phoneNumber)
        if (target.isEmpty()) return null
        return contacts.firstOrNull { it.normalizedDigits == target }
    }

    fun filterContacts(contacts: List<PhoneContactEntry>, query: String): List<PhoneContactEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return contacts
        val lower = trimmed.lowercase()
        val queryDigits = trimmed.filter { it.isDigit() }
        return contacts.filter { contact ->
            contact.displayName.lowercase().contains(lower) ||
                contact.phoneNumber.contains(trimmed) ||
                (queryDigits.isNotEmpty() && contact.normalizedDigits.contains(queryDigits))
        }
    }

    fun filterCallHistory(
        entries: List<CallHistoryEntry>,
        query: String,
        missedOnly: Boolean
    ): List<CallHistoryEntry> {
        val trimmed = query.trim()
        val lower = trimmed.lowercase()
        val queryDigits = trimmed.filter { it.isDigit() }
        return entries.filter { entry ->
            val matchesMissed = !missedOnly || entry.type == CallHistoryType.MISSED
            if (!matchesMissed) return@filter false
            if (trimmed.isEmpty()) return@filter true
            (entry.cachedName?.lowercase()?.contains(lower) == true) ||
                entry.number.contains(trimmed) ||
                (queryDigits.isNotEmpty() && normalizeDigits(entry.number).contains(queryDigits))
        }
    }

    fun findMatchingContact(
        contacts: List<PhoneContactEntry>,
        typedInput: String
    ): PhoneContactEntry? = searchKeypadMatches(contacts, typedInput, maxResults = 1).firstOrNull()

    private fun mapCallLogType(rawType: Int): CallHistoryType = when (rawType) {
        CallLog.Calls.INCOMING_TYPE -> CallHistoryType.INCOMING
        CallLog.Calls.OUTGOING_TYPE -> CallHistoryType.OUTGOING
        CallLog.Calls.MISSED_TYPE -> CallHistoryType.MISSED
        CallLog.Calls.REJECTED_TYPE -> CallHistoryType.REJECTED
        CallLog.Calls.BLOCKED_TYPE -> CallHistoryType.BLOCKED
        else -> CallHistoryType.UNKNOWN
    }

    private fun formatAccountHint(accountType: String?): String? = when {
        accountType == null -> null
        accountType.contains("google", ignoreCase = true) -> "Google"
        accountType.contains("whatsapp", ignoreCase = true) -> "WhatsApp"
        accountType.contains("sim", ignoreCase = true) -> "SIM"
        else -> null
    }
}
