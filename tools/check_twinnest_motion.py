"""Static UI regression checks; intentionally does not build an APK."""
from pathlib import Path
from xml.etree import ElementTree as ET

root = Path(__file__).resolve().parents[1] / "app/src/main"
java = root / "java/top/niunaijun/blackboxa/view"
res = root / "res"
android = "{http://schemas.android.com/apk/res/android}"
main = (java / "main/MainActivity.kt").read_text()
adapter = (java / "main/SpacesAdapter.kt").read_text()
nav = (java / "main/MotionNavigationBar.kt").read_text()
picker = (java / "list/ListActivity.kt").read_text()
settings = (java / "setting/SettingFragment.kt").read_text()
def ids(path):
    return {node.attrib.get(android + "id", "").removeprefix("@+id/") for node in ET.parse(path).iter()}
assert "spaceAdd" not in ids(res / "layout/item_space_card.xml")
assert "binding.spaceAdd" not in adapter
assert "space_add_app" in (res / "menu/space_menu.xml").read_text()
assert "R.id.space_add_app ->" in adapter
assert "navBar" in ids(res / "layout/activity_main.xml")
assert "MotionNavigationBar" in (res / "layout/activity_main.xml").read_text()
assert "ValueAnimator.ofFloat" in nav and "drawRoundRect" in nav and "animator?.cancel()" in nav
assert "TwinNestMotion.enter(panels[index]" in main
assert "showLoading()" not in adapter and "hideLoading()" not in adapter
assert "spacesInitialLoading" in ids(res / "layout/activity_main.xml")
assert {"spaceLoading", "spaceOperationLoading"} <= ids(res / "layout/item_space_card.xml")
assert "state.busy || state.refreshing || !state.loaded" in adapter
assert "pickerLoading" in ids(res / "layout/activity_list.xml") and "stateView" not in picker
assert "withContext(Dispatchers.IO)" in main and "withContext(Dispatchers.IO)" in settings
assert "pref.updateBusy(false)" in settings
assert "android:windowAnimationStyle" in (res / "values/themes.xml").read_text()
for f in [res / "anim/tn_page_enter.xml", res / "anim/tn_page_exit.xml", res / "anim/tn_page_hold.xml"]:
    ET.parse(f)
print("PASS: menu-only Add App, navigation/page motion, and scoped loading source checks")
