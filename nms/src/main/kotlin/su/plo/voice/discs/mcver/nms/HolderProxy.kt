package su.plo.voice.discs.mcver.nms

import xyz.jpenilla.reflectionremapper.proxy.annotation.Proxies
import xyz.jpenilla.reflectionremapper.proxy.annotation.Static

@Proxies(
    className = "net.minecraft.core.Holder"
)
interface HolderProxy {

    @Static
    fun direct(value: Any): Any
}
