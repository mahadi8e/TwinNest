package top.niunaijun.blackboxa.view.setting

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import top.niunaijun.blackboxa.R

class BusyPreference(context: Context, attrs: AttributeSet?) : Preference(context, attrs) {
    var busy = false
        private set

    init { widgetLayoutResource = R.layout.preference_busy_indicator }

    fun updateBusy(value: Boolean) {
        if (busy == value) return
        busy = value
        isSelectable = !value
        notifyChanged()
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        holder.findViewById(R.id.preferenceBusySpinner)?.visibility =
            if (busy) View.VISIBLE else View.GONE
    }
}
