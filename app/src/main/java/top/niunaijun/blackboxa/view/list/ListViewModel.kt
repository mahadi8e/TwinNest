package top.niunaijun.blackboxa.view.list

import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.niunaijun.blackboxa.bean.InstalledAppBean
import top.niunaijun.blackboxa.data.AppsRepository
import top.niunaijun.blackboxa.view.base.BaseViewModel


class ListViewModel(private val repo: AppsRepository) : BaseViewModel() {

    val appsLiveData = MutableLiveData<List<InstalledAppBean>>()

    val loadingLiveData = MutableLiveData<Boolean>()

    private var requestedSpace: Int? = null

    fun getInstallAppList(userID: Int) {
        // Reuse an in-flight load when the activity is recreated.
        if (requestedSpace == userID) return
        requestedSpace = userID
        loadingLiveData.value = true
        viewModelScope.launch {
            try {
                val rows: List<InstalledAppBean> = withContext(Dispatchers.IO) {
                    repo.getInstalledAppList(userID)
                }
                appsLiveData.value = rows
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                requestedSpace = null
                Log.e("ListViewModel", "Picker load failed", e)
                appsLiveData.value = emptyList()
            } finally {
                loadingLiveData.value = false
            }
        }
    }

    suspend fun iconFor(app: ApplicationInfo): Drawable? =
        withContext(Dispatchers.IO) { repo.safeLoadAppIcon(app) }
}
