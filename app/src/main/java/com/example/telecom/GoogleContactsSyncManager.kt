package com.example.telecom

import android.app.Activity
import android.content.IntentSender
import android.util.Log
import com.example.callerid.PhoneNumberNormalizer
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GmailContactRecord(
    val resourceName: String,
    val displayName: String,
    val phoneNumber: String,
    val normalizedNumber: String,
    val email: String?,
    val organization: String?,
    val photoUrl: String?
)

sealed interface GmailAuthOutcome {
    data class Authorized(val accessToken: String) : GmailAuthOutcome
    data class NeedsConsent(val intentSender: IntentSender) : GmailAuthOutcome
    data class Error(val message: String) : GmailAuthOutcome
}

object GoogleContactsSyncManager {
    private const val TAG = "GoogleContactsSync"
    private const val SCOPE_CONTACTS_READONLY = "https://www.googleapis.com/auth/contacts.readonly"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun requestContactsAuthorization(activity: Activity): GmailAuthOutcome {
        return try {
            val authRequest = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(SCOPE_CONTACTS_READONLY)))
                .build()
            val result: AuthorizationResult = Identity.getAuthorizationClient(activity)
                .authorize(authRequest)
                .await()

            val token = result.accessToken
            if (result.hasResolution() && result.pendingIntent != null) {
                GmailAuthOutcome.NeedsConsent(result.pendingIntent!!.intentSender)
            } else if (!token.isNullOrBlank()) {
                GmailAuthOutcome.Authorized(token)
            } else {
                GmailAuthOutcome.Error("No OAuth access token returned for Gmail Contacts.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gmail Contacts authorization failed", e)
            GmailAuthOutcome.Error(e.localizedMessage ?: "Authorization unavailable on this device")
        }
    }

    fun extractTokenFromActivityResult(activity: Activity, data: android.content.Intent?): String? {
        return try {
            val result = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
            result.accessToken
        } catch (e: Exception) {
            Log.e(TAG, "Failed extracting Gmail auth result", e)
            null
        }
    }

    suspend fun fetchPeopleConnections(accessToken: String): Result<List<GmailContactRecord>> =
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder()
                    .url(
                        "https://people.googleapis.com/v1/people/me/connections" +
                            "?personFields=names,phoneNumbers,emailAddresses,photos,organizations" +
                            "&pageSize=250"
                    )
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Google People API ${resp.code}: ${body.take(180)}")
                        )
                    }
                    val root = JSONObject(body)
                    val connections = root.optJSONArray("connections") ?: return@withContext Result.success(emptyList())
                    val list = mutableListOf<GmailContactRecord>()
                    for (i in 0 until connections.length()) {
                        val person = connections.optJSONObject(i) ?: continue
                        val phones = person.optJSONArray("phoneNumbers") ?: continue
                        if (phones.length() == 0) continue

                        val primaryPhone = phones.optJSONObject(0)?.optString("value").orEmpty().trim()
                        val normalized = PhoneNumberNormalizer.normalize(primaryPhone)
                        if (normalized.isEmpty()) continue

                        val names = person.optJSONArray("names")
                        val displayName = names?.optJSONObject(0)?.optString("displayName").orEmpty()
                            .ifBlank { primaryPhone }

                        val emails = person.optJSONArray("emailAddresses")
                        val email = emails?.optJSONObject(0)?.optString("value")?.takeIf { it.isNotBlank() }

                        val orgs = person.optJSONArray("organizations")
                        val org = orgs?.optJSONObject(0)?.optString("name")?.takeIf { it.isNotBlank() }

                        val photos = person.optJSONArray("photos")
                        val photoObj = photos?.optJSONObject(0)
                        val isDefaultPhoto = photoObj?.optBoolean("default", false) == true
                        val photoUrl = if (!isDefaultPhoto) {
                            photoObj?.optString("url")?.takeIf { it.isNotBlank() }
                        } else null

                        list += GmailContactRecord(
                            resourceName = person.optString("resourceName"),
                            displayName = displayName,
                            phoneNumber = primaryPhone,
                            normalizedNumber = normalized,
                            email = email,
                            organization = org,
                            photoUrl = photoUrl
                        )
                    }
                    Result.success(list)
                }
            } catch (e: Exception) {
                Log.e(TAG, "People API fetch error", e)
                Result.failure(e)
            }
        }
}
