package su.plo.voice.discs.event

import kotlinx.coroutines.*
import kotlinx.coroutines.future.await
import net.kyori.adventure.text.TextComponent
import org.bukkit.GameEvent
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.Jukebox
import org.bukkit.entity.minecart.HopperMinecart
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.inventory.InventoryMoveItemEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.world.ChunkLoadEvent
import org.bukkit.event.world.ChunkUnloadEvent
import org.bukkit.event.world.GenericGameEvent
import org.bukkit.inventory.meta.ItemMeta
import org.koin.core.component.inject
import su.plo.slib.api.chat.component.McTextComponent
import su.plo.slib.api.chat.style.McTextStyle
import su.plo.slib.api.server.position.ServerPos3d
import su.plo.voice.api.logging.DebugLogger
import su.plo.voice.api.server.PlasmoVoiceServer
import su.plo.voice.api.server.audio.line.ServerSourceLine
import su.plo.voice.api.server.player.VoicePlayer
import su.plo.voice.discs.AddonConfig
import su.plo.voice.discs.PlasmoAudioPlayerManager
import su.plo.voice.discs.api.PlayTrackFromDiscEvent
import su.plo.voice.discs.block.JukeboxHelper
import su.plo.voice.discs.item.DiscHelper
import su.plo.voice.discs.utils.DiscChunkUnloadCause
import su.plo.voice.discs.utils.DiscEjectCause
import su.plo.voice.discs.utils.DiscPullCause
import su.plo.voice.discs.utils.DiscReplaceCause
import su.plo.voice.discs.utils.DiscPlaylistStopCause
import su.plo.voice.discs.utils.PluginKoinComponent
import su.plo.voice.discs.utils.extend.*
import java.util.concurrent.ConcurrentHashMap

class JukeboxEventListener : Listener, PluginKoinComponent {

    private val config: AddonConfig by getter()
    private val voiceServer: PlasmoVoiceServer by inject()
    private val scope: CoroutineScope by inject()
    private val audioPlayerManager: PlasmoAudioPlayerManager by getter()
    private val debugLogger: DebugLogger by getter()
    private val sourceLine: ServerSourceLine by getter()
    private val discHelper: DiscHelper by inject()
    private val jukeboxHelper: JukeboxHelper by inject()

    private val jobByBlock: MutableMap<Block, Job> = ConcurrentHashMap()
    // JUKEBOX_PLAY repeats while the same record is in the playlist.
    private val skippedPlaylistTracks = ConcurrentHashMap<Block, String>()

    @EventHandler
    fun onChunkLoad(event: ChunkLoadEvent): Unit {
        event.chunk.getTileEntities({ it.isJukebox() }, true)
            .forEach {
                val jukebox = it as? Jukebox ?: return@forEach
                if (!it.record.isCustomDisc(discHelper)) return@forEach
                if (jukeboxHelper.isPlaylistMode(it.block)) return@forEach

                jukebox.stopPlaying()
            }
    }

    @EventHandler
    fun onChunkUnload(event: ChunkUnloadEvent) {
        val chunk = event.chunk

        skippedPlaylistTracks.keys.removeIf { it.inChunk(chunk) }
        jobByBlock.keys
            .filter { it.inChunk(chunk) }
            .forEach {
                jobByBlock.remove(it)?.cancel(DiscChunkUnloadCause())
            }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onDiscInsert(event: PlayerInteractEvent) {

        if (event.action != Action.RIGHT_CLICK_BLOCK) return

        val block = event.clickedBlock ?: return

        val jukebox = block.asJukebox() ?: return

        if (jukebox.record.type != Material.AIR) return

        val item = event.item?.takeIf { it.isCustomDisc(discHelper) } ?: return

        val player = event.player
            .takeIf { !it.isSneaking } ?: return

        val voicePlayer = player.asVoicePlayer(voiceServer) ?: return

        if (!voicePlayer.instance.hasPermission("pv.addon.discs.play")) return

        val identifier = item.customDiscIdentifier(discHelper) ?: return

        voicePlayer.instance.sendActionBar(
            McTextComponent.translatable("pv.addon.discs.actionbar.loading")
                .withStyle(McTextStyle.YELLOW)
        )

        playTrack(identifier, block, item.itemMeta, voicePlayer)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onDiskEject(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK) return

        if (
            (event.player.inventory.itemInMainHand.type != Material.AIR ||
                    event.player.inventory.itemInOffHand.type != Material.AIR) &&
            event.player.isSneaking
        ) return

        val block = event.clickedBlock ?: return

        block.asJukebox()?.takeIf { it.isPlaying } ?: return

        jobByBlock.remove(block)?.cancel(DiscEjectCause())
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onJukeboxBreak(event: BlockBreakEvent) {
        event.block
            .takeIf { it.isJukebox() }
            ?.also {
                if (!jukeboxHelper.isPlaylistMode(it)) it.asJukebox()?.stopPlaying()
            }
            ?.let { jobByBlock.remove(it) }
            ?.cancel(DiscEjectCause())
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onJukeboxExplode(event: EntityExplodeEvent) {
        event.blockList()
            .filter { it.isJukebox() }
            .forEach { jobByBlock.remove(it)?.cancel(DiscEjectCause()) }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onMinecartHopperPull(event: InventoryMoveItemEvent) {
        if (event.source.type != InventoryType.JUKEBOX) return
        if (event.destination.holder !is HopperMinecart) return

        val block = event.source.location?.block ?: return

        val item = event.item
        if (!item.isCustomDisc(discHelper)) return

        jobByBlock.remove(block)?.cancel(DiscPullCause())
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onHopperInsertToJukebox(event: InventoryMoveItemEvent) {
        if (event.destination.type != InventoryType.JUKEBOX) return

        val block = event.destination.location?.block ?: return

        val item = event.item
        val identifier = item.customDiscIdentifier(discHelper) ?: return

        playTrack(identifier, block, item.itemMeta)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onPlaylistGameEvent(event: GenericGameEvent) {
        val gameEvent = event.event
        if (gameEvent != GameEvent.JUKEBOX_PLAY && gameEvent != GameEvent.JUKEBOX_STOP_PLAY) return

        val block = event.location.block
        if (gameEvent == GameEvent.JUKEBOX_STOP_PLAY) skippedPlaylistTracks.remove(block)
        if (!jukeboxHelper.isPlaylistMode(block)) return

        if (gameEvent == GameEvent.JUKEBOX_PLAY) {
            onPlaylistSongPlaying(block)
        } else {
            jobByBlock.remove(block)?.cancel(DiscPlaylistStopCause())
        }
    }

    fun isPlaying(block: Block): Boolean =
        jobByBlock.containsKey(block)

    private fun playTrack(
        identifier: String,
        block: Block,
        itemMeta: ItemMeta?,
        voicePlayer: VoicePlayer? = null,
    ): Job = scope.launch(start = CoroutineStart.LAZY) {

        val track = try {
            audioPlayerManager.getTrack(identifier).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // todo: send error to who?
            voicePlayer?.instance?.sendActionBar(
                McTextComponent.translatable(
                    "pv.addon.discs.actionbar.track_not_found",
                    e.message ?: "Unexpected error"
                )
                    .withStyle(McTextStyle.RED)
            )

            debugLogger.log("Failed to load track", e)

            voiceServer.minecraftServer.suspendSync(block.location) {
                if (jobByBlock[block] !== this@launch) return@suspendSync
                if (jukeboxHelper.isPlaylistMode(block)) {
                    skippedPlaylistTracks[block] = identifier
                } else {
                    block.asJukebox()?.eject()
                }
            }
            return@launch
        }

        val allowed = voiceServer.minecraftServer.suspendSync(block.location) {
            if (jobByBlock[block] !== this@launch) return@suspendSync false
            val accepted = PlayTrackFromDiscEvent(voicePlayer, track, block).callEvent()
            if (!accepted && jobByBlock[block] === this@launch && jukeboxHelper.isPlaylistMode(block)) {
                skippedPlaylistTracks[block] = identifier
            }
            accepted
        }
        if (!allowed) return@launch

        val trackName = itemMeta
            ?.lore()
            ?.getOrNull(0)
            ?.let { it as? TextComponent }
            ?.content()
            ?: track.info.title

        val (distance, sourcePosition) = voiceServer.minecraftServer.suspendSync(block.location) {
            trackDistance(block) to sourcePosition(block)
        }

        val actionbarMessage = McTextComponent.translatable(
            "pv.addon.discs.actionbar.playing", trackName
        )

        // todo: visualize distance to who?
        if (config.distance.visualizeDistance) {
            voicePlayer?.visualizeDistance(
                sourcePosition.toPosition(),
                distance.toInt(),
                0xf1c40f
            )
        }
        debugLogger.log("Starting track job \"$trackName\" with distance $distance at ${block.location}")

        voiceServer.minecraftServer.suspendSync(block.location) { block.world.getNearbyPlayers(block.location, distance.toDouble()) }
            .map { it.asVoicePlayer(voiceServer) }
            .forEach { it?.sendAnimatedActionBar(actionbarMessage) }

        val source = sourceLine.createStaticSource(sourcePosition, !config.monoSources)
        source.setName(trackName)

        val job = audioPlayerManager.startTrackJob(track, source, distance)
        try {
            var lastExistenceCheck = System.currentTimeMillis()
            var lastRecordReset = System.currentTimeMillis()

            while (job.isActive) {
                val currentTime = System.currentTimeMillis()
                val timeSinceExistenceCheck = currentTime - lastExistenceCheck
                val timeSinceRecordReset = currentTime - lastRecordReset

                // Check if jukebox still exists every 3 seconds
                if (timeSinceExistenceCheck >= 3_000L) {
                    val position = voiceServer.minecraftServer.suspendSync(block.location) {
                        if (block.type == Material.JUKEBOX) sourcePosition(block) else null
                    }

                    if (position == null) {
                        debugLogger.log("Jukebox at ${block.location} no longer exists, stopping playback")
                        cancel(DiscEjectCause())
                        return@launch
                    }

                    if (position.y != source.position.y) source.position = position

                    lastExistenceCheck = System.currentTimeMillis()
                }

                // Reset record state every 30 seconds
                if (timeSinceRecordReset >= 30_000L) {
                    voiceServer.minecraftServer.suspendSync(block.location) {
                        val jukebox = block.asJukebox() ?: return@suspendSync

                        jukebox.setRecord(jukebox.record)
                        jukebox.startPlaying()
                        jukebox.update()
                    }
                    lastRecordReset = System.currentTimeMillis()
                }

                delay(100L)
            }
        } catch (e: CancellationException) {
            debugLogger.log("Track \"${source.sourceInfo.name}\" at ${block.location} cancelled: ${e.message}")
            throw e
        } finally {
            withContext(NonCancellable) {
                debugLogger.log("Track \"${source.sourceInfo.name}\" at ${block.location} ended")

                job.cancelAndJoin()
                source.remove()

                if (!scope.isActive) return@withContext

                voiceServer.minecraftServer.suspendSync(block.location) {
                    val jukebox = block.asJukebox() ?: return@suspendSync
                    val currentJob = jobByBlock[block] ?: return@suspendSync
                    if (currentJob != this@launch) return@suspendSync

                    // stopPlayingWithUpdate will duplicate record in jukebox when in playlist mode
                    if (jukeboxHelper.isPlaylistMode(block)) {
                        jobByBlock.remove(block)
                        jukebox.stopPlaying()
                    } else {
                        jukebox.stopPlayingWithUpdate()
                    }
                }
            }
        }
    }.also { playback ->
        // Publish the job before it can finish, even when the lookup fails immediately.
        skippedPlaylistTracks.remove(block)
        val previous = jobByBlock.put(block, playback)
        playback.invokeOnCompletion { jobByBlock.remove(block, playback) }
        previous?.cancel(DiscReplaceCause())
        playback.start()
    }

    private fun onPlaylistSongPlaying(block: Block) {
        if (jobByBlock.containsKey(block)) return

        val record = (block.getState(false) as? Jukebox)?.record ?: return
        val identifier = record.customDiscIdentifier(discHelper) ?: return
        if (skippedPlaylistTracks[block] == identifier) return

        val distance = trackDistance(block).toDouble()
        if (block.world.getNearbyPlayers(block.location, distance).isEmpty()) return

        playTrack(identifier, block, record.itemMeta)
    }

    private fun sourcePosition(block: Block): ServerPos3d {
        val topBlock = if (jukeboxHelper.isPlaylistMode(block)) block.getRelative(BlockFace.UP) else block

        return ServerPos3d(
            voiceServer.minecraftServer.getWorld(block.world),
            block.x.toDouble() + 0.5,
            topBlock.boundingBox.maxY + 0.5,
            block.z.toDouble() + 0.5
        )
    }

    private fun trackDistance(block: Block): Short =
        if (config.distance.enableBeaconLikeDistance) {
            config.distance.beaconLikeDistanceList[getBeaconLevel(block)]
        } else {
            config.distance.jukeboxDistance
        }

    private fun getBeaconLevel(block: Block) =
        (1 until config.distance.beaconLikeDistanceList.size).takeWhile { level ->
            (-level..level).all { xOffset ->
                (-level..level).all { zOffset ->
                    Location(
                        block.world,
                        (block.x + xOffset).toDouble(),
                        (block.y - level).toDouble(),
                        (block.z + zOffset).toDouble()
                    ).block.isBeaconBaseBlock()
                }
            }
        }.count()
}
