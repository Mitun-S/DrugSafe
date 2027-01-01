package `in`.codersnextdoor.drugsafe

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import drugsafe.brain.Shelf
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Once a month the phone asks for the new list, because the app itself never goes online. Off until the person turns it on. It names no medicine, so a locked screen tells nothing. */
object Reminder {
    const val ASK = "in.codersnextdoor.drugsafe.REMIND"
    private fun kept(c: Context) = c.getSharedPreferences("app", Context.MODE_PRIVATE)
    fun on(c: Context) = kept(c).getBoolean("remind", false)
    /** The receiver is part of the phone's start only while the reminder is on. */
    fun set(c: Context, on: Boolean) { kept(c).edit().putBoolean("remind", on).apply()
        c.packageManager.setComponentEnabledSetting(ComponentName(c, Reminding::class.java), if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP); plan(c) }
    fun plan(c: Context) { val alarms = c.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getBroadcast(c, 0, Intent(c, Reminding::class.java).setAction(ASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (on(c)) alarms.set(AlarmManager.RTC, LocalDate.parse(Shelf.remind(LocalDate.now().toString())).atTime(LocalTime.of(10, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), ring) else alarms.cancel(ring) }
    fun show(c: Context, month: String) { val words = c.createConfigurationContext(Tongue.config(Tongue.of(c))); val all = c.getSystemService(NotificationManager::class.java)
        all.createNotificationChannel(NotificationChannel("list", words.getString(R.string.recalls), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE); val text = words.getString(R.string.remind_text, month)
        all.notify(1, Notification.Builder(c, "list").setSmallIcon(R.drawable.ic_notifications).setContentTitle(words.getString(R.string.remind_title)).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build()) }
}

/** Woken by the phone once a month, and after the phone was switched on again. Silent when the list is as new as it can be. */
class Reminding : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!Reminder.on(c)) return
        Reminder.plan(c); if (i.action != Reminder.ASK) return
        val wait = goAsync(); Thread { try { val m = (c.applicationContext as App).official.get().month; if (Shelf.months(m, LocalDate.now().toString()) >= 2) Reminder.show(c, month(m, java.util.Locale.forLanguageTag(Tongue.of(c) + "-IN"))) } catch (e: Exception) { android.util.Log.w("DrugSafe", "no reminder", e) } finally { wait.finish() } }.start()
    }
}
