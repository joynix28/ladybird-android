package io.github.joynix28.browser.engine

import android.content.Context
import android.net.ConnectivityManager
import io.github.joynix28.browser.settings.BrowserSettings
import io.github.joynix28.browser.settings.Painting
import io.github.joynix28.browser.settings.ProxyMode
import io.github.joynix28.browser.settings.ProxySettings

/**
 * What the engine is told as it starts, and cannot change later.
 *
 * @param variables what its programs find in their environment. One without a value is not there.
 */
data class EngineSetup(val arguments: List<String>, val variables: Map<String, String?>) {
    companion object {
        private val ARGUMENTS = listOf(
            // A program that an application starts is not allowed what the zygote needs.
            "--disable-zygote",
            // NB: Android ends the programs of an application once there are more than 32, so the sites share the one that
            //     speaks to the network.
            "--max-site-request-servers=0",
        )

        fun of(context: Context, settings: BrowserSettings): EngineSetup = of(settings, proxyOfPhone(context))

        /** @param phone what the network asks for. */
        internal fun of(settings: BrowserSettings, phone: ProxySettings): EngineSetup {
            val proxy = if (settings.proxy.mode == ProxyMode.Phone) phone else settings.proxy
            val address = proxy.address.takeIf { proxy.mode == ProxyMode.Own }?.let(ProxySettings::parse)
            val script = proxy.scriptUrl.trim().takeIf { proxy.mode == ProxyMode.Script && ProxySettings.isScript(it) }
            return EngineSetup(
                arguments = buildList {
                    addAll(ARGUMENTS)
                    if (settings.painting == Painting.Processor) add("--force-cpu-painting")
                    if (script != null) add("--proxy-autoconfig-url=$script")
                },
                variables = mapOf("all_proxy" to address, "no_proxy" to proxy.exceptions.takeIf { address != null && it.isNotBlank() }),
            )
        }

        private fun proxyOfPhone(context: Context): ProxySettings {
            val proxy = context.getSystemService(ConnectivityManager::class.java).defaultProxy ?: return ProxySettings(ProxyMode.None)
            val script = proxy.pacFileUrl?.toString().orEmpty()
            if (script.isNotEmpty()) return ProxySettings(ProxyMode.Script, scriptUrl = script)
            return ProxySettings(ProxyMode.Own, "http://${proxy.host}:${proxy.port}", exceptions = proxy.exclusionList.joinToString(","))
        }
    }
}
