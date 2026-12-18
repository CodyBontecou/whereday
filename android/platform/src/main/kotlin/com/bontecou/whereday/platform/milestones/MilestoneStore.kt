package com.bontecou.whereday.platform.milestones

import android.content.Context
import android.content.SharedPreferences

/** Persisted milestone state. */
interface MilestoneStore {
    var regionRule:RegionRule?
    var choice:SharingChoice
    var recorded:Set<String>
    var queue:List<MilestoneEvent>
}

/**
 * `shared_prefs/app_milestones.xml`. The app disables cloud backup and device transfer (`allowBackup=false`,
 * data_extraction_rules), so a reinstall or a new phone starts a new once-per-install set.
 */
class SharedPreferencesMilestoneStore(private val preferences:SharedPreferences):MilestoneStore {
    constructor(context:Context):this(context.getSharedPreferences(FILE_NAME,Context.MODE_PRIVATE))

    override var regionRule:RegionRule?
        get()=RegionRule.fromWire(preferences.getString(KEY_REGION,null))
        set(value) {preferences.edit().apply {if(value==null) remove(KEY_REGION) else putString(KEY_REGION,value.wire)}.apply()}
    override var choice:SharingChoice
        get()=SharingChoice.entries.firstOrNull {it.name==preferences.getString(KEY_CHOICE,null)} ?: SharingChoice.undecided
        set(value) {preferences.edit().putString(KEY_CHOICE,value.name).apply()}
    override var recorded:Set<String>
        get()=preferences.getStringSet(KEY_RECORDED,null)?.toSet().orEmpty()
        set(value) {preferences.edit().putStringSet(KEY_RECORDED,value.toSet()).apply()}
    override var queue:List<MilestoneEvent>
        get()=preferences.getString(KEY_QUEUE,null).orEmpty().lineSequence().filter {it.isNotEmpty()}.mapNotNull(MilestoneEvent::fromKey).toList()
        set(value) {preferences.edit().putString(KEY_QUEUE,value.joinToString("\n") {it.key}).apply()}

    companion object {
        const val FILE_NAME="app_milestones"
        private const val KEY_REGION="region_rule"
        private const val KEY_CHOICE="choice"
        private const val KEY_RECORDED="recorded"
        private const val KEY_QUEUE="queue"
    }
}

class InMemoryMilestoneStore:MilestoneStore {
    override var regionRule:RegionRule?=null
    override var choice:SharingChoice=SharingChoice.undecided
    override var recorded:Set<String> = emptySet()
    override var queue:List<MilestoneEvent> = emptyList()
}
