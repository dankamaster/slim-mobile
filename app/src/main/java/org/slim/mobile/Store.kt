package org.slim.mobile

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

class Store(context: Context): SQLiteOpenHelper(context.applicationContext, "events.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE contacts(channel TEXT NOT NULL, selector TEXT NOT NULL, case_id TEXT NOT NULL, PRIMARY KEY(channel,selector))")
        db.execSQL("CREATE TABLE events(id TEXT PRIMARY KEY, case_id TEXT NOT NULL, channel TEXT NOT NULL, stage TEXT NOT NULL, at_ms INTEGER NOT NULL, evidence TEXT NOT NULL, duration_s INTEGER)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = error("No migration defined")
    fun register(channel: String, selector: String, caseId: String): Boolean {
        val normalized = Rules.normalize(channel, selector)
        if (channel !in Rules.channels || normalized.isBlank() || normalized.length > 200 || !Rules.caseId(caseId)) return false
        val cv = ContentValues().apply { put("channel", channel); put("selector", normalized); put("case_id", caseId) }
        return writableDatabase.insertWithOnConflict("contacts", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }
    fun lookup(channel: String, selector: String): String? {
        val normalized = Rules.normalize(channel, selector)
        if (normalized.isEmpty()) return null
        return readableDatabase.query("contacts", arrayOf("case_id"), "channel=? AND selector=?", arrayOf(channel, normalized), null, null, null).use { if (it.moveToFirst()) it.getString(0) else null }
    }
    private fun digest(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
    fun add(caseId: String, channel: String, stage: String, at: Long, evidence: String, dedup: String = UUID.randomUUID().toString(), duration: Long? = null) {
        if (!Rules.caseId(caseId) || !Rules.validEvent(channel,stage,at,evidence,duration) || !hasCase(caseId,channel)) return
        val cv = ContentValues().apply {
            put("id", digest("$caseId|$channel|$stage|$dedup"))
            put("case_id",caseId); put("channel",channel); put("stage",stage); put("at_ms",at); put("evidence",evidence)
            if (duration != null) put("duration_s", duration)
        }
        writableDatabase.insertWithOnConflict("events", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }
    fun count() = readableDatabase.rawQuery("SELECT count(*) FROM events", null).use { it.moveToFirst(); it.getInt(0) }
    fun contactsCount() = readableDatabase.rawQuery("SELECT count(*) FROM contacts", null).use { it.moveToFirst(); it.getInt(0) }
    fun hasCase(caseId: String) = readableDatabase.rawQuery("SELECT 1 FROM contacts WHERE case_id=? LIMIT 1", arrayOf(caseId)).use { it.moveToFirst() }
    fun hasCase(caseId: String, channel: String) = readableDatabase.rawQuery("SELECT 1 FROM contacts WHERE case_id=? AND channel=? LIMIT 1", arrayOf(caseId,channel)).use { it.moveToFirst() }
    fun registered(): List<Triple<String,String,String>> {
        val result=mutableListOf<Triple<String,String,String>>()
        readableDatabase.rawQuery("SELECT channel,selector,case_id FROM contacts ORDER BY case_id,channel,selector",null).use { c ->
            while(c.moveToNext()) result.add(Triple(c.getString(0),c.getString(1),c.getString(2)))
        }
        return result
    }
    fun remove(channel:String, selector:String): Boolean = writableDatabase.delete("contacts","channel=? AND selector=?",arrayOf(channel,Rules.normalize(channel,selector))) > 0
    fun clear() { writableDatabase.beginTransaction(); try { writableDatabase.delete("events",null,null); writableDatabase.delete("contacts",null,null); writableDatabase.setTransactionSuccessful() } finally { writableDatabase.endTransaction() } }
    fun export(): String {
        val rows=JSONArray()
        readableDatabase.rawQuery("SELECT id,case_id,channel,stage,at_ms,evidence,duration_s FROM events ORDER BY at_ms,id",null).use { c ->
            while(c.moveToNext()) {
                val row=JSONObject().put("id",c.getString(0)).put("case_id",c.getString(1)).put("channel",c.getString(2)).put("stage",c.getString(3)).put("at_ms",c.getLong(4)).put("evidence",c.getString(5))
                if (!c.isNull(6)) row.put("duration_s",c.getLong(6))
                rows.put(row)
            }
        }
        return JSONObject().put("schema","slim-mobile.events.v1").put("events",rows).toString(2)
    }
}
