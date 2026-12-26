package top.niunaijun.blackboxa.data

import android.content.pm.ApplicationInfo

class AppsSortComparator(sortedList: List<String>) : Comparator<ApplicationInfo> {
    // Preserve the first saved rank, including legacy duplicate entries.
    private val rank = HashMap<String, Int>(sortedList.size).apply {
        sortedList.forEachIndexed { i, name -> putIfAbsent(name, i) }
    }

    override fun compare(o1: ApplicationInfo?, o2: ApplicationInfo?): Int {
        if (o1 == null || o2 == null) return 0
        return (rank[o1.packageName] ?: -1).compareTo(rank[o2.packageName] ?: -1)
    }
}
