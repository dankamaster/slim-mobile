package org.slim.mobile

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import android.provider.CallLog
import android.widget.*
import android.view.ViewGroup
import android.service.notification.NotificationListenerService
import android.content.ComponentName

class MainActivity: Activity() {
    private lateinit var store: Store
    private lateinit var status: TextView
    private lateinit var caseInput: EditText
    private lateinit var selector: EditText
    private lateinit var channel: Spinner
    private lateinit var stage: Spinner
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private val channels = listOf("telegram","max","phone")
    private val stages = listOf("interview_scheduled","interview_completed","second_stage","offer","hired","rejected")
    private fun note(s:String) = Toast.makeText(this,s,Toast.LENGTH_LONG).show()
    private fun selected() = channel.selectedItem.toString()
    private fun caseId() = caseInput.text.toString().trim()
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        store=Store(this)
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(24,24,24,24) }
        val scroll=ScrollView(this).apply { addView(root) }; setContentView(scroll)
        fun text(s:String)=TextView(this).apply { text=s; textSize=16f; root.addView(this) }
        fun button(s:String,run:()->Unit) { root.addView(Button(this).apply { text=s; setOnClickListener { run() } }) }
        fun spinner(items:List<String>)=Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,items); root.addView(this) }
        fun input(h:String)=EditText(this).apply { hint=h; isSingleLine=true; root.addView(this,ViewGroup.LayoutParams(-1,-2)) }
        text("SLIM-MOBILE | Диагностика 0.2")
        text("Только свои рабочие контакты. Содержимое сообщений и разговоров не собирается. Автоматической передачи нет.")
        status=text("")
        button("Обновить диагностику") { refresh() }
        button("Доступ к уведомлениям") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        button("Начать сбор") { if(store.contactsCount()==0) note("Сначала добавь рабочий контакт") else { prefs.edit().putBoolean("enabled",true).apply(); refresh() } }
        button("Остановить сбор") { prefs.edit().putBoolean("enabled",false).apply(); refresh() }
        text("Рабочий контакт / вакансия")
        caseInput=input("Case ID, например JOB-001")
        channel=spinner(channels)
        selector=input("Точное имя чата или номер +7...")
        button("Добавить рабочий контакт") { note(if(store.register(selected(),selector.text.toString(),caseId())) "Добавлено" else "Ошибка или контакт уже существует"); refresh() }
        button("Рабочие контакты / удалить") {
            val rows=store.registered()
            if(rows.isEmpty()) note("Контактов пока нет") else AlertDialog.Builder(this).setTitle("Выбери контакт для удаления")
                .setItems(rows.map { "${it.third} | ${it.first} | ${it.second}" }.toTypedArray()) { _,i ->
                    val r=rows[i]
                    AlertDialog.Builder(this).setMessage("Прекратить сбор по этому контакту? Ранее сохранённые события останутся.").setNegativeButton("Отмена",null).setPositiveButton("Удалить") { _,_ -> store.remove(r.first,r.second); refresh() }.show()
                }.show()
        }
        button("Разрешение журнала звонков") { requestPermissions(arrayOf(Manifest.permission.READ_CALL_LOG),41) }
        button("Импорт звонков за 24 часа") { importCalls() }
        text("Ручное подтверждение этапа")
        stage=spinner(stages)
        button("Сохранить этап") {
            if(!store.hasCase(caseId(),selected())) note("Сначала добавь рабочий контакт для этого канала") else { store.add(caseId(),selected(),stage.selectedItem.toString(),System.currentTimeMillis(),"manual"); refresh() }
        }
        button("Экспорт JSON") { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply { type="application/json"; addCategory(Intent.CATEGORY_OPENABLE); putExtra(Intent.EXTRA_TITLE,"slim-mobile-events.json") },42) }
        button("Удалить все локальные данные") { AlertDialog.Builder(this).setMessage("Удалить контакты и события? Экспортированные копии не удаляются.").setNegativeButton("Отмена",null).setPositiveButton("Удалить") { _,_ -> prefs.edit().clear().commit(); store.clear(); refresh() }.show() }
    }
    override fun onResume() { super.onResume(); if(::status.isInitialized) refresh() }
    private fun refresh() {
        val nm=getSystemService(android.app.NotificationManager::class.java)
        val granted=nm?.isNotificationListenerAccessGranted(ComponentName(this,WorkListener::class.java)) == true
        val calls=checkSelfPermission(Manifest.permission.READ_CALL_LOG)==PackageManager.PERMISSION_GRANTED
        status.text="SDK: ${Build.VERSION.SDK_INT} / ${Build.MANUFACTURER}\nУведомления: $granted | Звонки: $calls\nСбор: ${prefs.getBoolean("enabled",false)} | Контакты: ${store.contactsCount()} | События: ${store.count()}\nTelegram: ${prefs.getString("last_telegram","—")} | MAX: ${prefs.getString("last_max","—")}"
    }
    private fun importCalls() {
        if(checkSelfPermission(Manifest.permission.READ_CALL_LOG)!=PackageManager.PERMISSION_GRANTED) { note("Нет разрешения. Используй ручной этап."); return }
        try {
            val cols=arrayOf(CallLog.Calls._ID,CallLog.Calls.NUMBER,CallLog.Calls.DATE,CallLog.Calls.TYPE,CallLog.Calls.DURATION)
            contentResolver.query(CallLog.Calls.CONTENT_URI,cols,"${CallLog.Calls.DATE}>=?",arrayOf((System.currentTimeMillis()-86400000L).toString()),null)?.use { c ->
                while(c.moveToNext()) {
                    val cid=store.lookup("phone",c.getString(1) ?: continue) ?: continue
                    val kind=when(c.getInt(3)) { CallLog.Calls.INCOMING_TYPE -> "call_in"; CallLog.Calls.OUTGOING_TYPE -> "call_out"; CallLog.Calls.MISSED_TYPE -> "call_missed"; else -> continue }
                    store.add(cid,"phone",kind,c.getLong(2),"call_log",c.getString(0)+"|"+c.getLong(2),c.getLong(4))
                }
            }; refresh()
        } catch(e:SecurityException) { note("Android заблокировал журнал звонков") }
    }
    @Deprecated("Activity result API")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==42 && resultCode==RESULT_OK) data?.data?.let { uri -> try {
            contentResolver.openOutputStream(uri,"wt")?.use { it.write(store.export().toByteArray(Charsets.UTF_8)) } ?: error("No stream")
            note("Экспорт готов")
        } catch(e:Exception) { note("Не удалось сохранить экспорт") } }
    }
    override fun onDestroy() { store.close(); super.onDestroy() }
}
