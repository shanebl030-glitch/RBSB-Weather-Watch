// Started by the system when the phone's RBSB-Weather changes an /rbsb/v1/ data item, even when the
// app is closed (the manifest only asks for those paths). Each change goes through the Inbox; an
// open app redraws at once. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.datalayer

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService

class RbsbListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val inbox = PhoneLink.inbox(applicationContext)
        try {
            for (e in events) {
                if (e.type != DataEvent.TYPE_CHANGED) continue
                val item = e.dataItem
                inbox.receive(item.uri.path, item.data)
            }
        } catch (ex: Exception) {
            android.util.Log.i(PhoneLink.TAG, "delivery not handled: ${ex.javaClass.simpleName}")
        } finally { events.release() }
    }
}
