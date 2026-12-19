package nox.kiwami.changelog

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import kotlinx.coroutines.launch
import nox.kiwami.BuildConfig
import nox.kiwami.databinding.ActivityChangelogBinding
import nox.kiwami.initActivity
import nox.kiwami.themes.ThemeManager

class ChangelogActivity : AppCompatActivity() {
    private lateinit var binding: ActivityChangelogBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        ThemeManager(this).applyTheme()
        binding = ActivityChangelogBinding.inflate(layoutInflater)
        setContentView(binding.root)

        initActivity(this)

        binding.changelogTitle.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
        binding.changelogRecycler.layoutManager = LinearLayoutManager(this)

        val expand = intent.getStringExtra(EXTRA_EXPAND)
        val installed = ChangelogParser.baseVersion(BuildConfig.VERSION_NAME)

        lifecycleScope.launch {
            val releases = ChangelogRepository.load(this@ChangelogActivity)
            binding.changelogProgress.visibility = View.GONE
            if (releases.isNullOrEmpty()) {
                binding.changelogMessage.visibility = View.VISIBLE
                return@launch
            }
            val start = releases.indexOfFirst { it.version == expand }
            binding.changelogRecycler.adapter = ChangelogAdapter(
                this@ChangelogActivity,
                releases,
                installed,
                releases.getOrNull(start)?.tag
            )
            if (start > 0) binding.changelogRecycler.scrollToPosition(start)
        }
    }

    companion object {
        const val EXTRA_EXPAND = "expand"
    }
}
