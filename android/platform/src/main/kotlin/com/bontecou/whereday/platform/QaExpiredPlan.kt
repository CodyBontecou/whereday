package com.bontecou.whereday.platform

import android.content.Context
import java.io.File

/** QA only: makes the disposable mapQa package (applicationId ending ".mapqa", never a store build) behave like a store build whose
 *  plan ended: billing configured, no verified grant. Inert in every other package. Read once, when a PurchaseController is created. */
object QaExpiredPlan {
    private fun marker(context:Context)=File(context.filesDir,"qa-expired-plan")
    private fun allowed(context:Context)=context.packageName.endsWith(".mapqa")
    fun request(context:Context) {if(allowed(context)) marker(context).writeText("expired")}
    fun clear(context:Context) {if(allowed(context)) marker(context).delete()}
    fun requested(context:Context)=allowed(context) && marker(context).exists()
}
