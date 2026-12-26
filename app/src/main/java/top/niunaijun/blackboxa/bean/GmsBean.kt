package top.niunaijun.blackboxa.bean


data class GmsBean(
    val userID: Int,
    val userName: String,
    val isInstalledGms: Boolean,
    val status: String,
    val canChange: Boolean
)


data class GmsInstallBean(val userID: Int,val success:Boolean,val msg:String)