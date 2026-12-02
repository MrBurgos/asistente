package com.example.nova.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** role: "user" | "assistant" | "action". Nunca se guarda contenido de pantallas ni notificaciones. */
data class Msg(val id: Long, val role: String, val kind: String, val text: String, val ts: Long)

/** Base de datos local: conversaciones, mensajes y datos que la compañera recuerda. */
class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "nova.db", null, 1) {

    companion object {
        @Volatile private var inst: Db? = null
        fun get(ctx: Context): Db = inst ?: synchronized(this) { inst ?: Db(ctx).also { inst = it } }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE conversations(id INTEGER PRIMARY KEY AUTOINCREMENT, started INTEGER NOT NULL, ended INTEGER, title TEXT, summary TEXT)")
        db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, conv INTEGER NOT NULL, role TEXT NOT NULL, kind TEXT NOT NULL, text TEXT NOT NULL, ts INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_msg_conv ON messages(conv, id)")
        db.execSQL("CREATE TABLE facts(id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, ts INTEGER NOT NULL, conv INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    @Synchronized fun newConversation(): Long {
        val cv = ContentValues().apply { put("started", System.currentTimeMillis()) }
        return writableDatabase.insert("conversations", null, cv)
    }

    /** La conversación abierta (la que no se ha cerrado); si no hay, crea una. */
    @Synchronized fun currentConversation(): Long {
        readableDatabase.rawQuery("SELECT id FROM conversations WHERE ended IS NULL ORDER BY id DESC LIMIT 1", null).use { c ->
            if (c.moveToFirst()) return c.getLong(0)
        }
        return newConversation()
    }

    @Synchronized fun closeConversation(conv: Long) {
        val cv = ContentValues().apply { put("ended", System.currentTimeMillis()) }
        writableDatabase.update("conversations", cv, "id=?", arrayOf(conv.toString()))
    }

    @Synchronized fun addMessage(conv: Long, role: String, kind: String, text: String): Msg {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("conv", conv); put("role", role); put("kind", kind); put("text", text); put("ts", now)
        }
        val id = writableDatabase.insert("messages", null, cv)
        return Msg(id, role, kind, text, now)
    }

    @Synchronized fun messages(conv: Long, limit: Int): List<Msg> {
        val out = ArrayList<Msg>()
        readableDatabase.rawQuery(
            "SELECT id, role, kind, text, ts FROM messages WHERE conv=? ORDER BY id DESC LIMIT ?",
            arrayOf(conv.toString(), limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(Msg(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4)))
        }
        out.reverse()
        return out
    }

    @Synchronized fun facts(limit: Int): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT text FROM facts ORDER BY id DESC LIMIT ?", arrayOf(limit.toString())).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    @Synchronized fun addFact(text: String, conv: Long) {
        val cv = ContentValues().apply { put("text", text.take(200)); put("ts", System.currentTimeMillis()); put("conv", conv) }
        writableDatabase.insert("facts", null, cv)
    }

    @Synchronized fun clearAll() {
        val d = writableDatabase
        d.delete("messages", null, null); d.delete("conversations", null, null); d.delete("facts", null, null)
    }
}
