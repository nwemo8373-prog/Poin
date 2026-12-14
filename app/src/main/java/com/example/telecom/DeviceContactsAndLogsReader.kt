package com.example.telecom

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.callerid.PhoneNumberNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED,
    BLOCKED
}

data class DeviceCallLogItem(
    val id: Long,
    val number: String,
    val normalizedNumber: String,
    val cachedName: String?,
    val direction: CallDirection,
    val timestampMillis: Long,
    val durationSeconds: Long,
    val simAccountId: String?
)

data class DeviceContactItem(
    val id: Long,
    val rawContactId: Long = 0L,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val photoUri: String?,
    val starred: Boolean,
    val email: String? = null,
    val organization: String? = null,
    val note: String? = null,
    val accountName: String? = null,
    val accountType: String? = null,
    val availabilityStatus: String? = null
) {
    val isGoogleSynced: Boolean get() = accountType == "com.google"
}

data class SyncedAccountInfo(
    val accountName: String,
    val accountType: String
)

class DtmfTonePlayer {
    private var toneGenerator: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_DTMF, 75)
    } catch (_: Exception) {
        null
    }

    fun playDigit(digit: Char) {
        val tone = when (digit) {
            '0' -> ToneGenerator.TONE_DTMF_0
            '1' -> ToneGenerator.TONE_DTMF_1
            '2' -> ToneGenerator.TONE_DTMF_2
            '3' -> ToneGenerator.TONE_DTMF_3
            '4' -> ToneGenerator.TONE_DTMF_4
            '5' -> ToneGenerator.TONE_DTMF_5
            '6' -> ToneGenerator.TONE_DTMF_6
            '7' -> ToneGenerator.TONE_DTMF_7
            '8' -> ToneGenerator.TONE_DTMF_8
            '9' -> ToneGenerator.TONE_DTMF_9
            '*' -> ToneGenerator.TONE_DTMF_S
            '#' -> ToneGenerator.TONE_DTMF_P
            else -> return
        }
        try {
            toneGenerator?.startTone(tone, 110)
        } catch (_: Exception) {
        }
    }

    fun release() {
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }
}

object DeviceContactsAndLogsReader {
    private const val TAG = "DeviceDataReader"

    fun createCameraPhotoUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    suspend fun copyPhotoToDurableStorage(context: Context, sourceUri: Uri, keyPrefix: String): String? =
        withContext(Dispatchers.IO) {
            try {
                val dir = File(context.filesDir, "contact_photos").apply { mkdirs() }
                val dest = File(dir, "${keyPrefix}_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    val bitmap = BitmapFactory.decodeStream(input) ?: return@withContext null
                    val scaled = scaleBitmap(bitmap, 720)
                    FileOutputStream(dest).use { out ->
                        scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    if (scaled !== bitmap) scaled.recycle()
                    bitmap.recycle()
                    Uri.fromFile(dest).toString()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist selected photo", e)
                null
            }
        }

    private fun decodePhotoBytes(context: Context, photoUriString: String?): ByteArray? {
        if (photoUriString.isNullOrBlank()) return null
        return try {
            val uri = Uri.parse(photoUriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return null
                val scaled = scaleBitmap(bmp, 512)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()
                out.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        return Bitmap.createScaledBitmap(src, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
    }

    suspend fun listGoogleAccounts(context: Context): List<SyncedAccountInfo> = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@withContext emptyList()
        val accounts = LinkedHashSet<SyncedAccountInfo>()
        try {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.ACCOUNT_TYPE),
                "${ContactsContract.RawContacts.DELETED} = 0 AND ${ContactsContract.RawContacts.ACCOUNT_TYPE} = ?",
                arrayOf("com.google"),
                null
            )?.use { c ->
                val nameCol = c.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val typeCol = c.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                while (c.moveToNext()) {
                    val name = if (nameCol >= 0) c.getString(nameCol) else null
                    val type = if (typeCol >= 0) c.getString(typeCol) else null
                    if (!name.isNullOrBlank() && !type.isNullOrBlank()) {
                        accounts += SyncedAccountInfo(name, type)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error listing Google accounts", e)
        }
        accounts.toList()
    }

    suspend fun readContacts(context: Context): List<DeviceContactItem> = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@withContext emptyList()

        // Map contactId -> email, org, note, account metadata
        val emailMap = HashMap<Long, String>()
        val orgMap = HashMap<Long, String>()
        val noteMap = HashMap<Long, String>()
        val rawInfoMap = HashMap<Long, Triple<Long, String?, String?>>() // contactId -> (rawId, accountName, accountType)

        try {
            context.contentResolver.query(
                ContactsContract.RawContacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.RawContacts._ID,
                    ContactsContract.RawContacts.CONTACT_ID,
                    ContactsContract.RawContacts.ACCOUNT_NAME,
                    ContactsContract.RawContacts.ACCOUNT_TYPE
                ),
                "${ContactsContract.RawContacts.DELETED} = 0",
                null,
                null
            )?.use { rc ->
                val rawIdIdx = rc.getColumnIndex(ContactsContract.RawContacts._ID)
                val cidIdx = rc.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
                val accNameIdx = rc.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_NAME)
                val accTypeIdx = rc.getColumnIndex(ContactsContract.RawContacts.ACCOUNT_TYPE)
                while (rc.moveToNext()) {
                    val cid = if (cidIdx >= 0) rc.getLong(cidIdx) else 0L
                    if (cid <= 0L) continue
                    val rawId = if (rawIdIdx >= 0) rc.getLong(rawIdIdx) else 0L
                    val accName = if (accNameIdx >= 0) rc.getString(accNameIdx) else null
                    val accType = if (accTypeIdx >= 0) rc.getString(accTypeIdx) else null
                    val existing = rawInfoMap[cid]
                    if (existing == null || accType == "com.google") {
                        rawInfoMap[cid] = Triple(rawId, accName, accType)
                    }
                }
            }

            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.Data.MIMETYPE,
                    ContactsContract.Data.DATA1,
                    ContactsContract.Data.DATA4
                ),
                "${ContactsContract.Data.MIMETYPE} IN (?, ?, ?)",
                arrayOf(
                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
                    ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
                ),
                null
            )?.use { dc ->
                val cidIdx = dc.getColumnIndex(ContactsContract.Data.CONTACT_ID)
                val mimeIdx = dc.getColumnIndex(ContactsContract.Data.MIMETYPE)
                val data1Idx = dc.getColumnIndex(ContactsContract.Data.DATA1)
                val data4Idx = dc.getColumnIndex(ContactsContract.Data.DATA4)
                while (dc.moveToNext()) {
                    val cid = if (cidIdx >= 0) dc.getLong(cidIdx) else 0L
                    val mime = if (mimeIdx >= 0) dc.getString(mimeIdx) else continue
                    val d1 = if (data1Idx >= 0) dc.getString(data1Idx) else null
                    val d4 = if (data4Idx >= 0) dc.getString(data4Idx) else null
                    when (mime) {
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE ->
                            if (!d1.isNullOrBlank() && !emailMap.containsKey(cid)) emailMap[cid] = d1
                        ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> {
                            val combined = listOfNotNull(d1?.takeIf { it.isNotBlank() }, d4?.takeIf { it.isNotBlank() }).joinToString(" • ")
                            if (combined.isNotBlank() && !orgMap.containsKey(cid)) orgMap[cid] = combined
                        }
                        ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE ->
                            if (!d1.isNullOrBlank() && !noteMap.containsKey(cid)) noteMap[cid] = d1
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Supplementary contact metadata read partial: ${e.message}")
        }

        val result = mutableListOf<DeviceContactItem>()
        val seen = HashSet<String>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
            ContactsContract.CommonDataKinds.Phone.STARRED
        )
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val photoCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                val starCol = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.STARRED)

                while (cursor.moveToNext() && result.size < 600) {
                    val number = cursor.getString(numCol).orEmpty().trim()
                    val normalized = PhoneNumberNormalizer.normalize(number)
                    if (normalized.isEmpty() || !seen.add(normalized)) continue
                    val contactId = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol).orEmpty().ifBlank { number }
                    val rawMeta = rawInfoMap[contactId]
                    result += DeviceContactItem(
                        id = contactId,
                        rawContactId = rawMeta?.first ?: 0L,
                        displayName = name,
                        phoneNumber = number,
                        normalizedNumber = normalized,
                        photoUri = cursor.getString(photoCol),
                        starred = cursor.getInt(starCol) == 1,
                        email = emailMap[contactId],
                        organization = orgMap[contactId],
                        note = noteMap[contactId],
                        accountName = rawMeta?.second,
                        accountType = rawMeta?.third
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading contacts", e)
        }
        result
    }

    suspend fun createContact(
        context: Context,
        displayName: String,
        phoneNumber: String,
        email: String? = null,
        organization: String? = null,
        note: String? = null,
        photoUri: String? = null,
        accountName: String? = null,
        accountType: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return@withContext Result.failure(SecurityException("WRITE_CONTACTS permission required"))
        }
        return@withContext try {
            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, accountType)
                    .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, accountName)
                    .build()
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, displayName.trim())
                    .build()
            )
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phoneNumber.trim())
                    .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
                    .build()
            )
            if (!email.isNullOrBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email.trim())
                        .withValue(ContactsContract.CommonDataKinds.Email.TYPE, ContactsContract.CommonDataKinds.Email.TYPE_WORK)
                        .build()
                )
            }
            if (!organization.isNullOrBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Organization.COMPANY, organization.trim())
                        .withValue(ContactsContract.CommonDataKinds.Organization.TYPE, ContactsContract.CommonDataKinds.Organization.TYPE_WORK)
                        .build()
                )
            }
            if (!note.isNullOrBlank()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Note.NOTE, note.trim())
                        .build()
                )
            }
            val photoBytes = decodePhotoBytes(context, photoUri)
            if (photoBytes != null) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                        .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                        .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                        .build()
                )
            }
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            Result.success(true)
        } catch (e: Exception) {
            Log.e(TAG, "createContact failed", e)
            Result.failure(e)
        }
    }

    suspend fun updateContact(
        context: Context,
        contactId: Long,
        rawContactId: Long,
        displayName: String,
        phoneNumber: String,
        email: String?,
        organization: String?,
        note: String?,
        newPhotoUri: String?
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return@withContext Result.failure(SecurityException("WRITE_CONTACTS permission required"))
        }
        return@withContext try {
            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(contactId.toString(), ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
                    )
                    .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, displayName.trim())
                    .build()
            )
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(contactId.toString(), ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                    )
                    .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phoneNumber.trim())
                    .build()
            )

            val targetRawId = rawContactId.takeIf { it > 0L } ?: findFirstRawContactId(context, contactId)
            if (targetRawId > 0L) {
                if (email != null) {
                    upsertSingleDataField(
                        context, ops, contactId, targetRawId,
                        ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE,
                        ContactsContract.CommonDataKinds.Email.ADDRESS,
                        email.trim()
                    )
                }
                if (organization != null) {
                    upsertSingleDataField(
                        context, ops, contactId, targetRawId,
                        ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE,
                        ContactsContract.CommonDataKinds.Organization.COMPANY,
                        organization.trim()
                    )
                }
                if (note != null) {
                    upsertSingleDataField(
                        context, ops, contactId, targetRawId,
                        ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE,
                        ContactsContract.CommonDataKinds.Note.NOTE,
                        note.trim()
                    )
                }
                val photoBytes = decodePhotoBytes(context, newPhotoUri)
                if (photoBytes != null) {
                    val hasPhoto = hasDataRow(context, contactId, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                    if (hasPhoto) {
                        ops.add(
                            ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                                .withSelection(
                                    "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                                    arrayOf(contactId.toString(), ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                                )
                                .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                                .build()
                        )
                    } else {
                        ops.add(
                            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValue(ContactsContract.Data.RAW_CONTACT_ID, targetRawId)
                                .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
                                .withValue(ContactsContract.CommonDataKinds.Photo.PHOTO, photoBytes)
                                .build()
                        )
                    }
                }
            }
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            Result.success(true)
        } catch (e: Exception) {
            Log.e(TAG, "updateContact failed", e)
            Result.failure(e)
        }
    }

    private fun findFirstRawContactId(context: Context, contactId: Long): Long {
        context.contentResolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID),
            "${ContactsContract.RawContacts.CONTACT_ID}=?",
            arrayOf(contactId.toString()),
            null
        )?.use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return 0L
    }

    private fun hasDataRow(context: Context, contactId: Long, mimeType: String): Boolean {
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID),
            "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
            arrayOf(contactId.toString(), mimeType),
            null
        )?.use { return it.count > 0 }
        return false
    }

    private fun upsertSingleDataField(
        context: Context,
        ops: ArrayList<ContentProviderOperation>,
        contactId: Long,
        rawContactId: Long,
        mimeType: String,
        column: String,
        value: String
    ) {
        if (hasDataRow(context, contactId, mimeType)) {
            ops.add(
                ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI)
                    .withSelection(
                        "${ContactsContract.Data.CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?",
                        arrayOf(contactId.toString(), mimeType)
                    )
                    .withValue(column, value)
                    .build()
            )
        } else if (value.isNotEmpty()) {
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.RAW_CONTACT_ID, rawContactId)
                    .withValue(ContactsContract.Data.MIMETYPE, mimeType)
                    .withValue(column, value)
                    .build()
            )
        }
    }

    suspend fun setContactStarred(context: Context, contactId: Long, starred: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                return@withContext false
            }
            try {
                val values = ContentValues().apply {
                    put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
                }
                val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
                context.contentResolver.update(uri, values, null, null) > 0
            } catch (e: Exception) {
                Log.e(TAG, "setContactStarred failed", e)
                false
            }
        }

    suspend fun deleteContact(context: Context, contactId: Long): Boolean = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return@withContext false
        }
        try {
            context.contentResolver.delete(
                ContactsContract.RawContacts.CONTENT_URI,
                "${ContactsContract.RawContacts.CONTACT_ID}=?",
                arrayOf(contactId.toString())
            ) > 0
        } catch (e: Exception) {
            Log.e(TAG, "deleteContact failed", e)
            false
        }
    }

    suspend fun readCallLog(context: Context): List<DeviceCallLogItem> = withContext(Dispatchers.IO) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@withContext emptyList()

        val result = mutableListOf<DeviceCallLogItem>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID
        )
        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numCol = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val nameCol = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val typeCol = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                val simCol = cursor.getColumnIndexOrThrow(CallLog.Calls.PHONE_ACCOUNT_ID)

                while (cursor.moveToNext() && result.size < 300) {
                    val number = cursor.getString(numCol).orEmpty()
                    val type = cursor.getInt(typeCol)
                    val direction = when (type) {
                        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                        CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
                        CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE -> CallDirection.BLOCKED
                        else -> CallDirection.INCOMING
                    }
                    result += DeviceCallLogItem(
                        id = cursor.getLong(idCol),
                        number = number,
                        normalizedNumber = PhoneNumberNormalizer.normalize(number),
                        cachedName = cursor.getString(nameCol),
                        direction = direction,
                        timestampMillis = cursor.getLong(dateCol),
                        durationSeconds = cursor.getLong(durCol),
                        simAccountId = cursor.getString(simCol)
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading call log", e)
        }
        result
    }
}
