package com.bontecou.whereday.platform.milestones

/**
 * The once-per-install set and the pending queue. Pure; [AppMilestones] persists it.
 * A pair arriving while the queue is full is dropped without being marked recorded, so it can still count later.
 */
class MilestoneLedger(recorded:Set<String> = emptySet(),queue:List<MilestoneEvent> = emptyList()) {
    private val recordedKeys=recorded.toMutableSet()
    private val pending=queue.distinctBy {it.key}.take(MAX_QUEUE).toMutableList()

    val recorded:Set<String> get()=recordedKeys.toSet()
    val queue:List<MilestoneEvent> get()=pending.toList()

    /** Returns true when [event] was queued. */
    fun record(event:MilestoneEvent,sharing:Boolean):Boolean {
        if(!sharing || event.key in recordedKeys || pending.size>=MAX_QUEUE) return false
        recordedKeys+=event.key
        pending+=event
        return true
    }

    fun seen(event:MilestoneEvent)=event.key in recordedKeys

    /** Up to [MAX_BATCH] pairs, oldest first. */
    fun nextBatch():List<MilestoneEvent> = pending.take(MAX_BATCH)

    /** `204` (delivered) and `400` (can never succeed) remove [batch]; anything else keeps it. True when the queue changed. */
    fun applyResult(batch:List<MilestoneEvent>,status:Int):Boolean {
        if(status!=204 && status!=400) return false
        val keys=batch.mapTo(HashSet()) {it.key}
        return pending.removeAll {it.key in keys}
    }

    /** Sharing turned off: the queue is deleted at once. The recorded set stays. */
    fun clearQueue()=pending.clear()

    companion object {
        const val MAX_QUEUE=50
        const val MAX_BATCH=20
    }
}

/** The `POST /_i/v1/app-events` body: exactly consent, platform, version and events. */
object MilestonePayload {
    const val PLATFORM="android"

    fun json(consent:String,version:String,events:List<MilestoneEvent>):String {
        require(events.size in 1..MilestoneLedger.MAX_BATCH) {"a batch has 1-${MilestoneLedger.MAX_BATCH} events"}
        val root=com.google.gson.JsonObject()
        root.addProperty("consent",consent)
        root.addProperty("platform",PLATFORM)
        root.addProperty("version",version)
        root.add("events",com.google.gson.JsonArray().apply {
            events.forEach {event->add(com.google.gson.JsonObject().apply {addProperty("name",event.name);addProperty("label",event.label)})}
        })
        return root.toString()
    }
}
