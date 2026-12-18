package io.github.andreygladkov.inkphone

interface TabScreen {
    fun onResume() {}
    fun onShown() {}
    fun onHidden() {}
    fun onBackPressed(): Boolean = false
    fun onPermissionsResult() {}
}
