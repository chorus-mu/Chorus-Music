package pushkar.chorus.music.ui.screens.equalizer

import pushkar.chorus.music.constants.EqSource
import pushkar.chorus.music.eq.data.SavedEQProfile

data class EQState(
    val profiles: List<SavedEQProfile> = emptyList(),
    val activeProfileId: String? = null,
    val eqEnabled: Boolean = false,
    val eqSource: EqSource = EqSource.APP,
    val importStatus: String? = null,
    val error: String? = null
)
