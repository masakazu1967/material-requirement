package app.materialrequest.item.support

import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * 試験用の TCP の中継。検索のサービスの「停止」（接続を切る）と「遅延」（応答を遅らせる）を再現する。
 * TLS の中身は見ない（バイトをそのまま通す）。
 */
class TcpProxy(private val targetHost: String, private val targetPort: Int) : Closeable {
    enum class Mode { PASS, DROP, DELAY }

    @Volatile var mode: Mode = Mode.PASS

    @Volatile var delay: Duration = Duration.ZERO

    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val sockets = CopyOnWriteArrayList<Socket>()

    val port: Int get() = server.localPort

    init {
        thread(name = "tcp-proxy-accept", isDaemon = true) {
            while (!server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                handle(client)
            }
        }
    }

    private fun handle(client: Socket) {
        if (mode == Mode.DROP) {
            runCatching { client.close() }
            return
        }
        val upstream = runCatching { Socket(targetHost, targetPort) }.getOrNull()
        if (upstream == null) {
            runCatching { client.close() }
            return
        }
        sockets += client
        sockets += upstream
        pump(client, upstream, delayed = false)
        pump(upstream, client, delayed = true)
    }

    private fun pump(
        from: Socket,
        to: Socket,
        delayed: Boolean,
    ) {
        thread(name = "tcp-proxy-pump", isDaemon = true) {
            val buffer = ByteArray(BUFFER)
            runCatching {
                while (true) {
                    val n = from.getInputStream().read(buffer)
                    if (n < 0) break
                    if (mode == Mode.DROP) break
                    if (delayed && mode == Mode.DELAY) Thread.sleep(delay.toMillis())
                    to.getOutputStream().write(buffer, 0, n)
                    to.getOutputStream().flush()
                }
            }
            runCatching { from.close() }
            runCatching { to.close() }
        }
    }

    /** 通っている接続を、すべて切る（停止の再現）。 */
    fun cutAll() {
        sockets.forEach { runCatching { it.close() } }
        sockets.clear()
    }

    override fun close() {
        runCatching { server.close() }
        cutAll()
    }

    private companion object {
        const val BUFFER = 16 * 1024
    }
}
