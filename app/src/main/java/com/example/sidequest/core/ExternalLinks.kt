package com.example.sidequest.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import com.example.sidequest.BuildConfig
import com.example.sidequest.R
import com.example.sidequest.data.billing.BillingRepository

object ExternalLinks {
    private const val DOCS = "https://github.com/TodosievNikolay/SideQuest/blob/main/docs"
    const val PRIVACY_POLICY = "$DOCS/PRIVACY.md"
    const val TERMS_OF_USE = "$DOCS/TERMS.md"
    const val SUPPORT = "https://github.com/TodosievNikolay/SideQuest/issues"

    val manageSubscription: String
        get() = "https://play.google.com/store/account/subscriptions" +
            "?sku=${BillingRepository.PREMIUM_PRODUCT_ID}&package=${BuildConfig.APPLICATION_ID}"

    fun open(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.link_open_error, Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, R.string.link_open_error, Toast.LENGTH_LONG).show()
        }
    }
}
