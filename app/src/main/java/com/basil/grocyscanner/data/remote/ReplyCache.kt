package com.basil.grocyscanner.data.remote

import android.util.Log
import java.io.File
import java.security.MessageDigest

/**
 * The server's last answer to each read, kept on disk, so every page (Chores, Recipes, custom
 * lists, Activity, Dashboards as much as Stock, Shop and Plan) shows what it showed last when
 * the server can't be reached. A read is answered from here when Basil is offline, or when it
 * tries the server and gets no answer; never for another server or user, since each answer is
 * kept under the server's address and the account asking ([ActAs.account]). Nothing here throws:
 * a missing or unreadable answer is just none. With no [dir] (tests), nothing is kept.
 */
object ReplyCache {

    /** Where answers are kept; set once by the app, under its cache folder. */
    @Volatile
    var dir: File? = null

    // Room for every page's answers several times over; the oldest go first past it
    private const val MAX_BYTES = 40L * 1024 * 1024
    private const val TAG = "ReplyCache"
    private var writesSinceTrim = 0

    /**
     * Whether an answer to [path] may be kept. Not API keys, which are secrets, nor the server's
     * own info, which is how Basil asks whether the server is back.
     */
    fun keeps(path: String): Boolean = !path.startsWith("admin/api-keys") && path != SYSTEM_INFO

    const val SYSTEM_INFO = "system/info"

    /** The name an answer is kept under: the account, the address and the query, hashed. */
    fun key(account: String, url: String, query: List<Pair<String, String>>): String {
        val text = account + "\n" + url + "?" + query.joinToString("&") { (k, v) -> "$k=$v" }
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun read(key: String): GrocyReply? {
        val file = dir?.let { File(it, "$key.json") }?.takeIf { it.isFile } ?: return null
        return try {
            GrocyReply(code = 200, text = file.readText(), contentType = "application/json")
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Couldn't read a kept answer: ${e.message}") }
            null
        }
    }

    fun write(key: String, text: String) {
        val folder = dir ?: return
        try {
            folder.mkdirs()
            // Written beside it, then swapped in, so a half-written answer is never read
            val temp = File(folder, "$key.tmp")
            temp.writeText(text)
            val target = File(folder, "$key.json")
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
            if (++writesSinceTrim >= TRIM_EVERY) {
                writesSinceTrim = 0
                trim(folder)
            }
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Couldn't keep an answer: ${e.message}") }
        }
    }

    /** Forgets every kept answer: signing out, or switching who Basil acts as. */
    fun clear() {
        dir?.listFiles()?.forEach { it.delete() }
    }

    private const val TRIM_EVERY = 40

    private fun trim(folder: File) {
        val files = folder.listFiles { f -> f.name.endsWith(".json") }?.sortedByDescending { it.lastModified() } ?: return
        var total = 0L
        for (file in files) {
            total += file.length()
            if (total > MAX_BYTES) file.delete()
        }
    }
}
