package dev.fkr.properpcloud.desktop.platform

import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.DBusSigHandler
import org.freedesktop.dbus.messages.DBusSignal
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant
import java.awt.GraphicsEnvironment
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

@DBusInterfaceName("org.freedesktop.portal.FileChooser")
@Suppress("FunctionName")
internal interface PortalFileChooser : DBusInterface {
    fun OpenFile(parentWindow: String, title: String, options: Map<String, Variant<*>>): DBusPath
}

@DBusInterfaceName("org.freedesktop.portal.Request")
internal interface PortalRequest : DBusInterface {
    class Response(
        path: String,
        val response: UInt32,
        val results: Map<String, Variant<*>>,
    ) : DBusSignal(path, response, results)
}

/**
 * "Save into which directory?" picker for downloads. Inside Flatpak the desktop's file chooser
 * portal is the only way to reach a user directory: it grants access to just the picked one.
 * Unsandboxed builds use the Swing chooser.
 */
class DownloadFolderSelector(
    private val environment: Map<String, String> = System.getenv(),
    private val flatpakInfoExists: () -> Boolean = { Files.exists(Path.of("/.flatpak-info")) },
) : LocalFolderSelector {
    override fun selectDirectory(): LocalFolderSelection = when {
        environment["FLATPAK_ID"] != null || flatpakInfoExists() -> runCatching(::selectThroughPortal).getOrElse {
            LocalFolderSelection.Unavailable("The desktop file chooser is unavailable; nothing was downloaded.")
        }
        GraphicsEnvironment.isHeadless() ->
            LocalFolderSelection.Unavailable("Downloading requires a graphical desktop session.")
        else -> selectWithSwing()
    }

    private fun selectWithSwing(): LocalFolderSelection {
        var selection: LocalFolderSelection = LocalFolderSelection.Cancelled
        val choose = Runnable {
            val chooser = JFileChooser().apply {
                dialogTitle = TITLE
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                isAcceptAllFileFilterUsed = false
            }
            if (chooser.showDialog(null, "Save here") == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFile?.let { selection = LocalFolderSelection.Selected(it) }
            }
        }
        if (SwingUtilities.isEventDispatchThread()) choose.run() else SwingUtilities.invokeAndWait(choose)
        return selection
    }

    internal fun selectThroughPortal(): LocalFolderSelection =
        DBusConnectionBuilder.forSessionBus().withShared(false).build().use { connection ->
            val token = "properpcloud_" + UUID.randomUUID().toString().replace("-", "")
            // The portal derives the request path from our bus name, so the reply can be
            // subscribed to before the call that triggers it.
            val sender = connection.uniqueName.removePrefix(":").replace('.', '_')
            val requestPath = "/org/freedesktop/portal/desktop/request/$sender/$token"
            val reply = CompletableFuture<PortalRequest.Response>()
            connection.addSigHandler(
                PortalRequest.Response::class.java,
                DBusSigHandler<PortalRequest.Response> { if (it.path == requestPath) reply.complete(it) },
            ).use {
                connection.getRemoteObject(
                    "org.freedesktop.portal.Desktop",
                    "/org/freedesktop/portal/desktop",
                    PortalFileChooser::class.java,
                ).OpenFile(
                    "",
                    TITLE,
                    mapOf(
                        "handle_token" to Variant(token),
                        "directory" to Variant(true),
                        "accept_label" to Variant("Save here"),
                    ),
                )
                portalSelection(reply.get(PORTAL_TIMEOUT_MINUTES, TimeUnit.MINUTES))
            }
        }

    private fun portalSelection(response: PortalRequest.Response): LocalFolderSelection {
        if (response.response.toInt() != 0) return LocalFolderSelection.Cancelled
        val uri = (response.results["uris"]?.value as? List<*>)?.firstOrNull() as? String
            ?: return LocalFolderSelection.Cancelled
        return LocalFolderSelection.Selected(File(URI(uri)))
    }

    private companion object {
        const val TITLE = "Save download into"
        const val PORTAL_TIMEOUT_MINUTES = 30L
    }
}
