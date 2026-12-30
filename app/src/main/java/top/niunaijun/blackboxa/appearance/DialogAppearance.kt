package top.niunaijun.blackboxa.appearance

import android.content.Context
import android.content.res.ColorStateList
import androidx.core.content.ContextCompat
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.input.getInputField
import com.google.android.material.textfield.TextInputLayout
import top.niunaijun.blackboxa.R

/** Apply the selected host palette after the dialog library inflates its input field. */
fun MaterialDialog.applyTwinNestInputColors(context: Context) {
    val field = getInputField() ?: return
    val ink = ContextCompat.getColor(context, R.color.ts_text_primary)
    val dim = ContextCompat.getColor(context, R.color.ts_text_secondary)
    val accent = ContextCompat.getColor(context, R.color.accent)
    val surface = ContextCompat.getColor(context, R.color.ts_surface_variant)
    field.setTextColor(ink)
    field.setHintTextColor(dim)
    val stroke = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf()),
        intArrayOf(accent, dim)
    )
    var parent = field.parent
    while (parent != null) {
        if (parent is TextInputLayout) {
            val corner = 12f * context.resources.displayMetrics.density
            parent.boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            parent.setBoxCornerRadii(corner, corner, corner, corner)
            parent.boxBackgroundColor = surface
            parent.setBoxStrokeColorStateList(stroke)
            parent.defaultHintTextColor = ColorStateList.valueOf(dim)
            parent.hintTextColor = ColorStateList.valueOf(accent)
            return
        }
        parent = parent.parent
    }
    // Fallback for input layouts that don't use TextInputLayout.
    field.backgroundTintList = stroke
}
