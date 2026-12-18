package com.valora.music.feature.performance

import android.content.Context
import com.valora.music.AppGraph
import com.valora.music.R
import com.valora.music.core.feature.Feature
import com.valora.music.core.feature.SettingsGroup
import com.valora.music.core.feature.SettingsPage
import com.valora.music.ui.icons.AuIcons

/**
 * "Mode performa" (FEATURES 25.8): one central switch for every weak-phone decision (glass, lyric blur, animated
 * covers, motion, refresh rate, pictures, screens built ahead, share video size), with Otomatis, Hemat, Seimbang,
 * Maksimal and Kustom, and Tes HP. Listed first in [com.valora.music.core.feature.Features.all], so the level is known
 * before any other feature starts and before the first frame.
 */
object PerfFeature : Feature {
    override val id = "performance"

    override fun onAppStart(context: Context, graph: AppGraph) {
        PerfMode.start(context, graph)
    }

    override fun settingsPages(): List<SettingsPage> =
        listOf(
            SettingsPage(
                id = "performance",
                group = SettingsGroup.LOOK,
                title = R.string.perf_title,
                icon = AuIcons.Speed,
                order = 12,
                entries = PerfPage.entries,
            ) { PerfPage.Content(it) },
        )
}
