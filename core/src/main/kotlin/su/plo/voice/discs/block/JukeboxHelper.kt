package su.plo.voice.discs.block

import org.bukkit.block.Block

interface JukeboxHelper {
    val supportsPlaylists: Boolean

    fun isPlaylistMode(block: Block): Boolean
}
