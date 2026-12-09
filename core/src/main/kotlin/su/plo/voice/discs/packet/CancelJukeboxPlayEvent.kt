package su.plo.voice.discs.packet

import com.github.retrooper.packetevents.event.PacketListener
import com.github.retrooper.packetevents.event.PacketSendEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.util.Vector3i
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEffect
import org.bukkit.Bukkit
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.Jukebox
import org.koin.core.component.inject
import su.plo.voice.api.server.PlasmoVoiceServer
import su.plo.voice.discs.block.JukeboxHelper
import su.plo.voice.discs.event.JukeboxEventListener
import su.plo.voice.discs.item.DiscHelper
import su.plo.voice.discs.utils.PluginKoinComponent
import su.plo.voice.discs.utils.extend.isCustomDisc
import su.plo.voice.discs.utils.extend.runSync

class CancelJukeboxPlayEvent(
    private val jukeboxes: JukeboxEventListener,
) : PacketListener, PluginKoinComponent {

    private val voiceServer: PlasmoVoiceServer by inject()
    private val discHelper: DiscHelper by inject()
    private val jukeboxHelper: JukeboxHelper by inject()

    override fun onPacketSend(event: PacketSendEvent) {
        if (event.packetType != PacketType.Play.Server.EFFECT) return

        val packet = WrapperPlayServerEffect(event)

        // https://minecraft.wiki/w/Java_Edition_protocol#World_Event
        // 1010: Play record
        if (packet.type != 1010) return

        val player = Bukkit.getPlayer(event.user.uuid) ?: return
        val block = packet.position.toBlock(player.world)

        if (jukeboxes.isPlaying(block)) {
            event.isCancelled = true
            return
        }

        if (!jukeboxHelper.supportsPlaylists) return

        // this delays every record packet by 1 tick
        // I didn't find any way to avoid that, there's no API for jukebox events,
        // and playlists swaps doesn't trigger any inventory events
        // GenericGameEvent fires too late
        event.isCancelled = true

        val user = event.user
        val newPacket = WrapperPlayServerEffect(packet.type, packet.position, packet.data, packet.isGlobalEvent)
        voiceServer.minecraftServer.runSync(block.location) {
            if (isCustomDiscInPlaylist(block)) return@runSync
            user.sendPacketSilently(newPacket)
        }
    }

    private fun isCustomDiscInPlaylist(block: Block): Boolean {
        if (!block.world.isChunkLoaded(block.x shr 4, block.z shr 4)) return false
        if (!jukeboxHelper.isPlaylistMode(block)) return false

        val jukebox = block.getState(false) as? Jukebox ?: return false
        return jukebox.record.isCustomDisc(discHelper)
    }

    private fun Vector3i.toBlock(world: World) =
        world.getBlockAt(x, y, z)
}
