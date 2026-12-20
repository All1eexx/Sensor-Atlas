package com.all1eexxx.sensoratlas.data.collector

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Telephony
import androidx.core.content.ContextCompat
import com.all1eexxx.sensoratlas.R
import com.all1eexxx.sensoratlas.domain.model.SensorCategory
import com.all1eexxx.sensoratlas.domain.model.SensorEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

class UserContentAndAlarmsCollector(
    private val context: Context,
) {
    fun observe(): Flow<List<SensorEntry>> =
        flow {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val timeFmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())

            while (true) {
                emit(buildEntries(alarmManager, timeFmt))
                delay(1500.milliseconds)
            }
        }

    private fun buildEntries(
        alarmManager: AlarmManager,
        timeFmt: SimpleDateFormat,
    ): List<SensorEntry> {
        val nextAlarm = alarmManager.nextAlarmClock
        val alarmText =
            if (nextAlarm != null) {
                timeFmt.format(Date(nextAlarm.triggerTime))
            } else {
                context.getString(R.string.val_none)
            }

        val contactsCount = countRows(ContactsContract.Contacts.CONTENT_URI, Manifest.permission.READ_CONTACTS)
        val calendarCount = countRows(CalendarContract.Events.CONTENT_URI, Manifest.permission.READ_CALENDAR)
        val callsCount = countRows(CallLog.Calls.CONTENT_URI, Manifest.permission.READ_CALL_LOG)
        val smsCount = countRows(Telephony.Sms.CONTENT_URI, Manifest.permission.READ_SMS)

        val imgPerm =
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        val vidPerm =
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
        val audPerm =
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

        val photos = countRows(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imgPerm)
        val videos = countRows(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vidPerm)
        val audios = countRows(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, audPerm)

        val bgLocGranted =
            Build.VERSION.SDK_INT < 29 ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION
                ) == PackageManager.PERMISSION_GRANTED

        val bgLocText = context.getString(if (bgLocGranted) R.string.val_granted else R.string.val_fg_only)

        return listOf(
            SensorEntry(
                "usr_alarm",
                110,
                SensorCategory.USER_DATA,
                R.string.s_usr_alarm,
                value = alarmText,
                isSupported = true
            ),
            SensorEntry(
                "usr_media",
                111,
                SensorCategory.USER_DATA,
                R.string.s_usr_media,
                value = context.getString(R.string.val_media_fmt, photos, videos, audios),
                isSupported = true
            ),
            SensorEntry(
                "usr_comm",
                112,
                SensorCategory.USER_DATA,
                R.string.s_usr_comm,
                value = context.getString(R.string.val_comm_fmt, contactsCount, calendarCount, callsCount, smsCount),
                isSupported = true
            ),
            SensorEntry(
                "usr_bgloc",
                113,
                SensorCategory.USER_DATA,
                R.string.s_usr_bgloc,
                value = bgLocText,
                isSupported = bgLocGranted
            ),
        )
    }

    private fun countRows(
        uri: Uri,
        permission: String,
    ): String {
        val granted = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        if (!granted) return "-"
        return runCatching {
            context.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { cursor ->
                cursor.count.toString()
            } ?: "0"
        }.getOrDefault("0")
    }
}
