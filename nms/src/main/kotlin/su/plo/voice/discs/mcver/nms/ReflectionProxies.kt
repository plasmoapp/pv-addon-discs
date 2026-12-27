package su.plo.voice.discs.mcver.nms

import xyz.jpenilla.reflectionremapper.ReflectionRemapper
import xyz.jpenilla.reflectionremapper.proxy.ReflectionProxyFactory

object ReflectionProxies {

    val itemStack: ItemStackProxy
    val holder: HolderProxy
    val instrument: InstrumentProxy
    //? if >=26.4 {
    /*val identifier: IdentifierProxy
    val soundEvent: SoundEventProxy
    *///?} else {
    val soundEvents: SoundEventsProxy
    //?}
    val dataComponents: DataComponentsProxy

    //? if >=1.21.3
    /*val component: ComponentProxy*/

    //? if >=1.21.5
    /*val instrumentComponent: InstrumentComponentProxy*/

    init {
        val remapper = ReflectionRemapper.forReobfMappingsInPaperJar()
        val proxyFactory = ReflectionProxyFactory.create(remapper, javaClass.classLoader)

        itemStack = proxyFactory.reflectionProxy(ItemStackProxy::class.java)
        holder = proxyFactory.reflectionProxy(HolderProxy::class.java)
        instrument = proxyFactory.reflectionProxy(InstrumentProxy::class.java)
        //? if >=26.4 {
        /*identifier = proxyFactory.reflectionProxy(IdentifierProxy::class.java)
        soundEvent = proxyFactory.reflectionProxy(SoundEventProxy::class.java)
        *///?} else {
        soundEvents = proxyFactory.reflectionProxy(SoundEventsProxy::class.java)
        //?}
        dataComponents = proxyFactory.reflectionProxy(DataComponentsProxy::class.java)

        //? if >=1.21.3
        /*component = proxyFactory.reflectionProxy(ComponentProxy::class.java)*/

        //? if >=1.21.5
        /*instrumentComponent = proxyFactory.reflectionProxy(InstrumentComponentProxy::class.java)*/
    }
}
