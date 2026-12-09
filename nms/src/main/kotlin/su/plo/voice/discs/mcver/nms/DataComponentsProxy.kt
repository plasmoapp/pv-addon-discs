package su.plo.voice.discs.mcver.nms

import xyz.jpenilla.reflectionremapper.proxy.annotation.FieldGetter
import xyz.jpenilla.reflectionremapper.proxy.annotation.Proxies
import xyz.jpenilla.reflectionremapper.proxy.annotation.Static

@Proxies(
    className = "net.minecraft.core.component.DataComponents"
)
interface DataComponentsProxy {

    @Static
    @FieldGetter("INSTRUMENT")
    fun instrument(): Any
}
