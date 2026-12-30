package top.niunaijun.blackboxa.view.base

import android.os.Bundle
import top.niunaijun.blackboxa.appearance.AppearanceSettings
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar


open class BaseActivity : AppCompatActivity() {
    private var appearanceStamp = ""
    override fun onCreate(savedInstanceState: Bundle?) {
        AppearanceSettings.applyTo(this)
        appearanceStamp = AppearanceSettings.stamp(this)
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        if (appearanceStamp != AppearanceSettings.stamp(this)) {
            appearanceStamp = AppearanceSettings.stamp(this)
            recreate()
        }
    }


    protected fun initToolbar(toolbar: Toolbar,title:Int, showBack: Boolean = false, onBack: (() -> Unit)? = null) {
        setSupportActionBar(toolbar)
        toolbar.setTitle(title)
        if (showBack) {
            supportActionBar?.let {
                it.setDisplayHomeAsUpEnabled(true)
                toolbar.setNavigationOnClickListener {
                    if (onBack != null) {
                        onBack()
                    }
                    finish()
                }
            }
        }
    }

    protected fun currentUserID():Int{
        return intent.getIntExtra("userID", 0)
    }
}