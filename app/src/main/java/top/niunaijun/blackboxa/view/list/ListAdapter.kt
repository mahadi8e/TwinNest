package top.niunaijun.blackboxa.view.list

import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.view.View
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import android.view.ViewGroup
import cbfg.rvadapter.RVHolder
import cbfg.rvadapter.RVHolderFactory
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.bean.InstalledAppBean
import top.niunaijun.blackboxa.databinding.ItemPackageBinding



class ListAdapter(
    private val scope: CoroutineScope,
    private val loadIcon: suspend (ApplicationInfo) -> Drawable?
) : RVHolderFactory() {

    override fun createViewHolder(parent: ViewGroup?, viewType: Int, item: Any): RVHolder<out Any> {
        return ListVH(inflate(R.layout.item_package,parent))
    }

    inner class ListVH(itemView:View) :RVHolder<InstalledAppBean>(itemView){
        private var iconLoad: Job? = null

        val binding = ItemPackageBinding.bind(itemView)
        override fun setContent(item: InstalledAppBean, isSelected: Boolean, payload: Any?) {
            // Rebinding cancels the old row before a slow decode can paint it.
            iconLoad?.cancel()
            binding.icon.setImageDrawable(null)
            iconLoad = scope.launch {
                binding.icon.setImageDrawable(loadIcon(item.application))
            }
            binding.name.text = item.name
            binding.packageName.text = item.packageName
            binding.cornerLabel.visibility = if (item.isInstall) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }
    }
}