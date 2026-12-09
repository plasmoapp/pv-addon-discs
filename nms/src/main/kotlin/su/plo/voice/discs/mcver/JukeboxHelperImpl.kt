package su.plo.voice.discs.mcver

import org.bukkit.block.Block
import su.plo.voice.discs.block.JukeboxHelper

//? if >=26.4
/*import org.bukkit.block.data.type.Jukebox*/

class JukeboxHelperImpl : JukeboxHelper {
    override val supportsPlaylists: Boolean =
        //? if >=26.4 {
        /*true
        *///?} else {
        false
        //?}

    override fun isPlaylistMode(block: Block): Boolean =
        //? if >=26.4 {
        /*(block.blockData as? Jukebox)?.isPlaylistMode ?: false
        *///?} else {
        false
        //?}
}
