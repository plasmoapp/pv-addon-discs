package su.plo.voice.discs.command.subcommand

import org.bukkit.command.CommandSender
import su.plo.slib.api.permission.PermissionDefault
import su.plo.voice.discs.command.SubCommand
import su.plo.voice.discs.utils.extend.sendTranslatable

class ReloadCommand(
    private val reloadConfig: () -> Unit,
) : SubCommand() {

    override val name = "reload"

    override val permissions = listOf(
        "reload" to PermissionDefault.OP
    )

    override fun execute(sender: CommandSender, arguments: Array<out String>) {
        val source = voiceServer.minecraftServer.commandManager.getCommandSource(sender)

        if (!checkCanExecute(sender)) {
            source.sendTranslatable("pv.addon.discs.error.no_permission")
            return
        }

        reloadConfig()
        source.sendTranslatable("pv.addon.discs.success.reload")
    }

    override fun checkCanExecute(sender: CommandSender): Boolean =
        sender.hasPermission("pv.addon.discs.reload")
}
