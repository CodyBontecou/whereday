package com.bontecou.whereday.platform

import android.content.Context

/** QA only: makes the disposable mapQa package (applicationId ending ".mapqa", never a store build) behave like a store build whose
 *  plan ended: billing configured, no verified grant. The flag lives in memory only, so nothing persists: it ends with the process
 *  and a fresh launch is a normal build. Inert in every other package. Read when a PurchaseController is created. */
object QaExpiredPlan {
    @Volatile private var on=false
    private fun allowed(context:Context)=context.packageName.endsWith(".mapqa")
    fun request(context:Context) {if(allowed(context)) on=true}
    fun clear() {on=false}
    fun requested(context:Context)=on && allowed(context)
}
