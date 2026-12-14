package com.example.telecom

import android.Manifest
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.BlockedNumberContract
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.content.ContextCompat

data class SimAccountInfo(
    val handle: PhoneAccountHandle,
    val label: String,
    val slotIndex: Int
)

object TelecomHelper {
    private const val TAG = "TelecomHelper"

    fun isDefaultDialer(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
            } else {
                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                telecom?.defaultDialerPackage == context.packageName
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to query default dialer role", e)
            false
        }
    }

    fun isCallScreeningHeld(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun createRequestDefaultDialerIntent(context: Context): Intent? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                    roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
                } else {
                    null
                }
            } else {
                Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                    putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create default dialer role intent", e)
            null
        }
    }

    fun createRequestCallScreeningIntent(context: Context): Intent? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                    roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
                } else {
                    null
                }
            } else {
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create call screening role intent", e)
            null
        }
    }

    fun getAvailableSimAccounts(context: Context): List<SimAccountInfo> {
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return emptyList()

        return try {
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return emptyList()
            val accounts = telecom.callCapablePhoneAccounts
            accounts.mapIndexed { idx, handle ->
                val account = telecom.getPhoneAccount(handle)
                val label = account?.label?.toString()?.takeIf { it.isNotBlank() }
                    ?: "SIM ${idx + 1}"
                SimAccountInfo(handle = handle, label = label, slotIndex = idx + 1)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission missing reading phone accounts", e)
            emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read Dual-SIM phone accounts", e)
            emptyList()
        }
    }

    fun placePhoneCall(
        context: Context,
        rawNumber: String,
        simHandle: PhoneAccountHandle? = null
    ): Boolean {
        val cleaned = rawNumber.trim()
        if (cleaned.isEmpty()) return false
        val uri = Uri.fromParts("tel", cleaned, null)

        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCallPhone) {
            try {
                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                if (telecom != null) {
                    val extras = Bundle().apply {
                        if (simHandle != null) {
                            putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, simHandle)
                        }
                    }
                    telecom.placeCall(uri, extras)
                    return true
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "TelecomManager.placeCall denied; falling back to ACTION_DIAL", e)
            } catch (e: Exception) {
                Log.e(TAG, "TelecomManager.placeCall error", e)
            }
        }

        return try {
            val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Unable to launch dialer intent", e)
            false
        }
    }

    fun syncSystemBlockedNumber(context: Context, phoneNumber: String, shouldBlock: Boolean) {
        if (!isDefaultDialer(context)) return
        try {
            if (shouldBlock) {
                if (!BlockedNumberContract.isBlocked(context, phoneNumber)) {
                    val values = ContentValues().apply {
                        put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, phoneNumber)
                    }
                    context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, values)
                }
            } else {
                BlockedNumberContract.unblock(context, phoneNumber)
            }
        } catch (e: Exception) {
            Log.w(TAG, "System BlockedNumberContract sync skipped", e)
        }
    }
}
