package com.optimus.app.core.control

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat

class DeviceControlManager(private val context: Context) {

    fun openAppByName(spokenName: String): String? {
        val query = spokenName.trim().lowercase()
        if (query.isEmpty()) return null

        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = context.packageManager.queryIntentActivities(mainIntent, 0)

        val match = activities.firstOrNull { info ->
            val label = info.loadLabel(context.packageManager).toString().lowercase()
            label == query || label.contains(query) || info.activityInfo.packageName.lowercase().contains(query)
        } ?: return null

        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return null

        context.startActivity(launchIntent)
        return match.loadLabel(context.packageManager).toString()
    }

    fun findContactPhone(nameQuery: String): Pair<String, String>? {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        val clean = nameQuery.trim()
        if (clean.isEmpty()) return null

        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%$clean%")

        context.contentResolver.query(uri, projection, selection, args, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            if (cursor.moveToFirst() && nameIdx >= 0 && numIdx >= 0) {
                val name = cursor.getString(nameIdx).orEmpty()
                val number = cursor.getString(numIdx).orEmpty()
                if (number.isNotBlank()) return name to number
            }
        }
        return null
    }

    fun dialTarget(target: String): String {
        val digitsOnly = target.filter { it.isDigit() || it == '+' }
        if (digitsOnly.length >= 6 && target.replace(Regex("[\\s\\-()+]"), "").all { it.isDigit() }) {
            prepareCall(digitsOnly)
            return "Dialing $digitsOnly."
        }

        val contact = findContactPhone(target)
        return if (contact != null) {
            prepareCall(contact.second)
            "Opening dialer for ${contact.first}."
        } else {
            "Could not find a contact matching $target. Grant Contacts permission or specify the number."
        }
    }

    fun prepareCall(phoneNumber: String) {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun prepareSms(phoneNumber: String, message: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phoneNumber")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun setAlarm(hour: Int, minute: Int, label: String = "Optimus Alarm") {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun setTimer(seconds: Int, label: String = "Optimus Timer") {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openSettings(action: String = Settings.ACTION_SETTINGS) {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
