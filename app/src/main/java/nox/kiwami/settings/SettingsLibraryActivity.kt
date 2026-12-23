package nox.kiwami.settings

import android.os.Bundle
import nox.kiwami.settings.definition.SettingsPage

class SettingsLibraryActivity : SettingsDetailActivity() {
    override val page = SettingsPage.LIBRARY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding.settingsRecyclerView.adapter = detailAdapter(page)
    }
}
