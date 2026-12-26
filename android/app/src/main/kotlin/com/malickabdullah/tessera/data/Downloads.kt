package com.malickabdullah.tessera.data

import android.content.Context
import android.util.Log
import com.malickabdullah.tessera.security.Vault
import org.json.JSONException
import org.json.JSONObject
import javax.crypto.AEADBadTagException

/**
 * Documents that are only a copy of something on the internet. They are read
 * at launch and on every tick, so one that cannot be read is deleted: to its
 * readers it was never fetched, and the next fetch brings it back. What the
 * user made has no other copy and must never be read through here.
 */
internal object Downloads {
    private const val TAG = "TesseraDownloads"

    fun read(context: Context, doc: String): JSONObject? = try {
        Vault.readText(context, doc)?.let(::JSONObject)
    } catch (e: AEADBadTagException) {
        discard(context, doc, e)
    } catch (e: JSONException) {
        discard(context, doc, e)
    }

    private fun discard(context: Context, doc: String, cause: Exception): JSONObject? {
        Log.w(TAG, "$doc is damaged and will be fetched again", cause)
        Vault.delete(context, doc)
        return null
    }
}
