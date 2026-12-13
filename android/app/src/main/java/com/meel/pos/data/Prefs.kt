package com.meel.pos.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

object Keys {
    const val OWNER = "owner"
    const val REPO = "repo"
    const val BRANCH = "branch"
    const val TOKEN = "token"
    const val SITE = "site"
    const val SHOP = "shop"
    const val PRINTER = "printer"
    const val PAPER = "paper"
    const val INVOICE = "invoice"
    const val STAFF = "staff"
    const val STAFF_CURRENT = "staff_current"
    const val PIN = "pin"
    const val SHIFT_START = "shift_start"
    const val RECEIPT = "receipt"
    const val EXTRAS = "extras"
}

private const val MIGRATED_PAPER_80 = "migrated_paper_80"

/** Settings. The GitHub token is stored encrypted on the device. */
class Prefs(context: Context) {
    private val sp: SharedPreferences

    private val defaults = mapOf(
        Keys.OWNER to "tahahusseinph-wq",
        Keys.REPO to "stay-mail-menu",
        Keys.BRANCH to "main",
        Keys.SITE to "https://stay-mail.com/",
        Keys.SHOP to "ابقى ميل",
        Keys.PRINTER to "",
        Keys.PAPER to "80",
        Keys.INVOICE to "1",
        Keys.STAFF to "",
        Keys.STAFF_CURRENT to "",
        Keys.PIN to "",
        Keys.SHIFT_START to "0",
    )

    init {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
        sp = EncryptedSharedPreferences.create(
            "meel_prefs",
            masterKeyAlias,
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        // One-time fix: the printer is an 80 mm XP-Q80A. Installs that still hold the
        // old "58" choice print a 384-dot image on the left of an 80 mm roll.
        if (!sp.getBoolean(MIGRATED_PAPER_80, false)) {
            sp.edit().putString(Keys.PAPER, "80").putBoolean(MIGRATED_PAPER_80, true).apply()
        }
    }

    fun get(key: String): String = sp.getString(key, defaults[key].orEmpty()).orEmpty()

    fun set(key: String, value: String) {
        sp.edit().putString(key, value).apply()
    }

    fun nextInvoiceNumber(): Int {
        val n = get(Keys.INVOICE).toIntOrNull() ?: 1
        set(Keys.INVOICE, (n + 1).toString())
        return n
    }
}
