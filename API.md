# Public Kotlin API

Use the [downloads dump](downloads/api/downloads.api) and [HTTP dump](http/api/http.api)
for JVM descriptors. The declarations below show Kotlin names, argument order,
defaults and nullability. Function bodies are omitted or abbreviated.

Unless stated otherwise calls run synchronously on the calling thread, return
directly and have no defined failure for valid inputs. Objects hold no per-call
session. Keep collections, byte arrays and files stable while in use. Constructors
store references, getters expose them and data-class copy is shallow, repeating
constructor checks. Data-class componentN reads field N in constructor order.
Generated equals, hashCode and toString use constructor fields (array equality
is by reference). Avoid logging requests containing credentials. Enum entries
and values() give declaration order, valueOf requires an exact name or throws
IllegalArgumentException. JVM default-argument bridges use the defaults shown.

## Downloads · dev.droidtop.shared.downloads

### Requests, events and snapshots

```kotlin
enum class DownloadKind { URI, TORRENT, METALINK }
data class DownloadRequest(
    val kind: DownloadKind,
    val uris: List<String> = emptyList(),
    val metadata: ByteArray? = null,
    val options: Map<String, String> = emptyMap(),
) {
    val isMagnet: Boolean get() = kind == DownloadKind.URI && uris.any { it.startsWith("magnet:") }
    val effectiveKind: DownloadKind get() = if (isMagnet) DownloadKind.TORRENT else kind
}
enum class EngineEvent(val code: Int) {
    START(1), PAUSE(2), STOP(3), COMPLETE(4), ERROR(5), BT_COMPLETE(6);
    companion object {
        fun of(code: Int): EngineEvent?
    }
}
data class DownloadFile(val path: String, val length: Long, val completedLength: Long, val selected: Boolean, val uris: List<String> = emptyList())
data class DownloadStatus(
    val gid: String,
    val state: String,
    val totalLength: Long,
    val completedLength: Long,
    val uploadLength: Long,
    val downloadSpeed: Int,
    val uploadSpeed: Int,
    val errorCode: Int,
    val followedBy: List<String>,
    val files: List<DownloadFile>,
    val torrentName: String,
    val announceList: List<String> = emptyList(),
)
```

DownloadKind chooses URI sources, torrent bytes or Metalink bytes. DownloadRequest
requires at least one URI for URI, otherwise non-null metadata, or throws
IllegalArgumentException. Empty metadata and extra fields are accepted. Options
are engine strings. Any lowercase magnet: prefix in a URI job sets isMagnet
and changes effectiveKind to TORRENT. Otherwise effectiveKind equals kind.

EngineEvent maps native start, pause, stop, completion, failure and BitTorrent
completion notifications to codes. of returns null for an unknown code.
DownloadStatus describes one engine ID (gid) at one instant. Lengths are bytes,
speeds bytes/s, errorCode is the engine result, followedBy lists successor IDs.
Files give paths, byte counts, selection and source URLs. torrentName and
announceList describe the torrent and its trackers. See Transfer for state names.

### Controlling a session

```kotlin
interface DownloadEngineControl {
    fun add(request: DownloadRequest): String
    fun pause(gid: String, force: Boolean = false): Int
    fun resume(gid: String): Int
    fun remove(gid: String, force: Boolean = false): Int
    fun changeOption(gid: String, options: Map<String, String>): Int
    fun changeGlobalOption(options: Map<String, String>): Int
    fun status(gid: String): DownloadStatus?
    fun active(): List<String>
}
fun DownloadEngineControl.setGlobalLimits(downloadBytesPerSecond: Long = 0, uploadBytesPerSecond: Long = 0, concurrent: Int? = null): Int
fun DownloadEngineControl.setLimits(gid: String, downloadBytesPerSecond: Long = 0, uploadBytesPerSecond: Long = 0): Int
```

The host implements these potentially blocking calls and owns session lifetime,
thread safety and ID validity. Refusal or failed communication can throw.
add queues a request and returns its gid. status returns a snapshot or null for
an unknown gid. active lists active, waiting and paused IDs. pause suspends,
resume continues and remove drops the job. force requests immediate action.
changeOption applies a map to one gid and changeGlobalOption to the session.
All Int results pass through engine codes (0 means success).

setLimits sends max-download-limit and max-upload-limit to changeOption.
setGlobalLimits sends the corresponding max-overall limits to changeGlobalOption
and sets max-concurrent-downloads only for non-null concurrent. Both always
send both rates as decimal bytes/s, zero unlimited. No range checks or local
filtering occur in these extensions.

### Session paths and option policy

```kotlin
object EngineConfig {
    const val VIRTUAL_ROOT = "/aria2/downloads"
    const val CLAIM = "/aria2"
    const val STATE = "$VIRTUAL_ROOT/.state"
    const val CA_BUNDLE = "$STATE/ca-bundle.pem"
    const val LOG = "$STATE/engine.log"
    fun sessionOptions(host: Map<String, String>): Map<String, String>
    fun globalChange(host: Map<String, String>): Map<String, String>
    fun perDownload(host: Map<String, String>): Map<String, String>
    fun insideRoot(path: String): Boolean
}
```

CLAIM names the virtual mount claim. VIRTUAL_ROOT holds transfers and STATE
holds engine data, including the CA bundle and log. insideRoot accepts the
root or a slash-delimited descendant with no .. segment. This is a string
test with no filesystem resolution.

perDownload returns a filtered map. It resets outside dir to VIRTUAL_ROOT,
drops outside upload-file, and drops `on-*` and these exact keys:

```
conf-path input-file save-session save-session-interval log load-cookies
save-cookies netrc-path private-key certificate ca-certificate rpc-certificate
rpc-private-key rpc-secure dht-file-path dht-file-path6 server-stat-of
server-stat-if daemon stop-with-process rpc-listen-all rpc-allow-origin-all
check-certificate deferred-input event-poll
```

Other keys pass through. sessionOptions overlays these filtered inputs on
defaults (root directory, resume, no overwrite or auto-renaming, three jobs,
four splits and connections per server, RPC off). Literal enable-rpc=true
with a blank or missing secret becomes false. Finally it forces certificate
checks and CA_BUNDLE, disables RPC listen-all and allow-origin-all, sets
dht.dat and dht6.dat under STATE, quiet=true and log=LOG. globalChange
returns filtered input without those forced keys or enable-rpc, rpc-secret
and rpc-listen-port. These functions build maps only.

### Engine adapter and transfers

```kotlin
interface TransferEngine {
    fun add(url: String, options: Map<String, String>): String
    fun status(gid: String): Transfer?
    fun remove(gid: String)
    fun allowLocal(address: java.net.InetAddress, port: Int) {}
    fun revokeLocal(address: java.net.InetAddress, port: Int) {}
    fun reported(gid: String): List<String>
    fun resume(gid: String) {}
    fun addSwarm(source: SwarmSource, folder: File, options: Map<String, String>): String
    val ended: Flow<String> get() = flow { awaitCancellation() }
}
sealed interface SwarmSource {
    class Magnet(val uri: String) : SwarmSource
    class Torrent(val bytes: ByteArray) : SwarmSource
    class Metalink(val bytes: ByteArray) : SwarmSource
    companion object {
        fun isMagnet(uri: String): Boolean
    }
}
typealias SizeFormat = (bytes: Long) -> String
data class Transfer(
    val state: String,
    val totalLength: Long,
    val completedLength: Long,
    val downloadSpeed: Long,
    val errorCode: Int,
    val followedBy: List<String> = emptyList(),
)
data class EngineProgress(val percent: Int, val line: String, val transfer: Transfer? = null, val waiting: Boolean = false)
class EngineGoneException(message: String, cause: Throwable? = null) : IOException(message, cause)
class TransferException(message: String, val code: Int? = null) : Exception(message)
class TransferRequest(
    val url: String,
    val headers: Map<String, String>,
    val destination: File,
    val maxBytes: Long = 0L,
    val range: LongRange? = null,
) {
    fun files(): List<File>
    companion object {
        fun controlFile(file: File) = File(file.parentFile, file.name + ".aria2")
    }
}
class UploadRequest(val url: String, val headers: Map<String, String>, val method: String, val source: File, val answer: File)
class SwarmRequest(val source: SwarmSource, val folder: File, val maxBytes: Long = 0L)
object EngineOptions {
    fun forRequest(fileName: String, headers: Map<String, String>, range: LongRange? = null): Map<String, String>
    fun forUpload(answerName: String, headers: Map<String, String>, method: String, sourceName: String): Map<String, String>
}
object EngineErrors {
    sealed interface Verdict {
        object Retry : Verdict
        object Restart : Verdict
        class Fail(val message: String) : Verdict
    }
    fun classify(code: Int): Verdict
}
object EngineFetch {
    const val POLL_MS = 1_000L
    const val MAX_FAILURES = 6
    const val STALL_POLLS = 3
    suspend fun fetch(
        engine: TransferEngine,
        request: TransferRequest,
        report: (EngineProgress) -> Unit,
        size: SizeFormat,
        resolve: (String, Map<String, String>) -> RedirectGuard.Resolved = { url, headers -> RedirectGuard.resolve(url, headers) },
        io: CoroutineDispatcher = Dispatchers.IO,
        lookup: (String) -> List<java.net.InetAddress> = { java.net.InetAddress.getAllByName(it).toList() },
        follow: (String) -> String = { RedirectGuard.resolve(it, emptyMap(), allow = {}).url },
    )
    suspend fun upload(
        engine: TransferEngine,
        request: UploadRequest,
        report: (EngineProgress) -> Unit,
        size: SizeFormat,
        io: CoroutineDispatcher = Dispatchers.IO,
        lookup: (String) -> List<java.net.InetAddress> = { java.net.InetAddress.getAllByName(it).toList() },
        follow: (String) -> String = { RedirectGuard.resolve(it, emptyMap(), allow = {}).url },
    )
    suspend fun fetchSwarm(
        engine: TransferEngine,
        request: SwarmRequest,
        report: (EngineProgress) -> Unit,
        size: SizeFormat,
        io: CoroutineDispatcher = Dispatchers.IO,
        lookup: (String) -> List<java.net.InetAddress> = { java.net.InetAddress.getAllByName(it).toList() },
    )
}
```

TransferEngine is a blocking host adapter. Keep it available through cleanup.
Calls can throw adapter errors. add queues a URL with engine options and returns
a gid. status returns a Transfer or null if lost. remove stops and dequeues
while retaining partial data and its control file for resume. ended is a flow
of completed, failed or stopped gids. Its default suspends until cancelled.
Support repeated short collections. An empty completed flow can make first
throw NoSuchElementException.

allowLocal and revokeLocal acquire and release counted address/port permissions.
reported lists tracker and web seed or mirror URLs read for a gid. resume starts
a paused gid. Defaults do nothing or return an empty list. addSwarm queues a
source into a folder under the engine root with the supplied options and returns
its gid. By default it throws TransferException.

Transfer carries engine state (active, waiting, paused, complete, error or
removed), total and completed bytes, bytes/s, engine error and successor IDs.
EngineProgress carries percent (−1 unknown), display line, optional snapshot
and connection wait flag. SizeFormat renders a byte count as text.

#### Preparing the operation

* TransferRequest targets a file in the engine folder. range selects inclusive
  remote byte offsets, null for the whole file. files() returns destination then
  controlFile(destination), the sibling with .aria2 appended. Neither checks
  existence. Only the basename goes to the engine.
* UploadRequest sends source as a raw body and stores the response in answer.
  Construction throws IllegalArgumentException unless method is exactly PUT or
  POST, URL begins with https:// ignoring case and parentFile values compare
  equal. Supply distinct files in the engine directory and keep source readable
  through all retries. Neither actual containment nor distinctness is checked.
  Supply content type and credentials as needed. No multipart encoding.
* SwarmRequest supplies an output folder and a SwarmSource. Magnet holds a URI,
  Torrent and Metalink hold raw bytes. isMagnet recognizes a case-insensitive
  magnet:? query with an xt=urn:btih: or xt=urn:btmh: value with at least one
  non-& character after the last colon of the prefix. No hash validation.
* EngineOptions.forRequest sets out, split=1 and max-connection-per-server=1,
  plus byte-range=first-last when supplied. Blank names, colon, space or ISO
  controls in names and CR/LF in values throw TransferException. Case-insensitive
  User-Agent and Referer become dedicated options. Host, Range, If-Range,
  Connection and Content-Length are discarded. Remaining name/value lines
  form one newline-separated header option. forUpload uses the answer as out
  and adds upload-method and upload-file under VIRTUAL_ROOT using sourceName.
  It does no method or path validation itself.

#### Running the operation

All three EngineFetch functions suspend until success (Unit), failure or
cancellation. Engine methods, DNS, redirect work and filesystem operations
use io (default Dispatchers.IO). Blocking calls can delay cancellation.
Flow collection, size formatting and report run in the calling coroutine.
Keep callbacks short and nonthrowing. Independent calls can overlap. Reserve
separate paths for concurrent jobs. Directory creation and deletion ignore
false returns.

* fetch calls resolve with URL and headers each attempt (default RedirectGuard),
  builds request options and requests local passes for the resulting URL.
  It creates the parent if needed and adds the job. Code 8 with a range throws
  TransferException with that code. Otherwise it attempts to delete both files,
  marks subsequent progress as restarted and tries again.
* upload uses the original URL and headers without redirect preflight and
  shares the single-file loop. The aniki-dl contract expects no upload redirect,
  2xx success and a fresh body on retry. The wrapper trusts engine state and
  never inspects HTTP status. POST may run multiple times. Code 8 attempts to
  delete answer and its control file before retry. Progress uses download
  fields and wording. There is no response size limit here.
* Both use lookup (default all JVM addresses) for passes. On engine error 1,
  an existing pass or a diagnostic follow to a local target can produce a
  terminal TransferException without a code. Default follow walks redirects
  with empty headers, even for upload diagnostics. Failed follow is ignored.
* fetchSwarm rejects an unrecognized magnet with TransferException, creates
  the folder and requests integrity checking. It grants passes for explicit
  magnet addresses before adding. For bytes it adds paused, grants passes
  for reported URLs then resumes. Completed parents give way to followedBy
  IDs. Progress sums current leaves and success requires all live leaves
  complete. An error stops siblings. Code 8 throws TransferException without
  restart. A lone zero-length magnet reports metadata lookup.
* Positive maxBytes on fetch or fetchSwarm checks reported total bytes only
  on nonterminal progress polls. Excess triggers removal and TransferException.
  Only single-file fetch also tries to delete data and control files. Unknown
  lengths and immediate completion can escape this check.

A matching ended event or POLL_MS (1000 ms) prompts a status read. Missing or
removed jobs raise EngineGoneException (an IOException with optional cause).
Progress uses integer completed × 100 / total clamped to 0–100 for positive
totals. STALL_POLLS (3) consecutive readings without growth or positive speed
signal waiting except during magnet detail lookup. No final callback is required.
Non-cancellable cleanup attempts to remove known unsettled jobs and revoke
opened passes, suppressing individual cleanup failures. Accepted engine IDs
and completed swarm parents' successor IDs are recorded before returning
from blocking engine calls, so cancellation at the dispatcher boundary still
removes each currently owned transfer once while retaining partial files.

#### Failures

EngineErrors.classify returns a sealed Verdict for an engine error code.

| Code | Verdict and meaning |
| --- | --- |
| 2, 5, 6, 19, 29 | Retry after delay |
| 8 | Restart handling above |
| 3, 4 / 9 / 13 | Fail with missing file / insufficient space / name collision |
| 15–18 | Fail with write error |
| 22 / 23 / 24 | Fail with refusal / too many redirects / rejected credentials |
| Other | Fail with numeric error message |

Fail.message becomes TransferException.message with the engine code. This
Exception also represents local transfer failures with optional code.
Attempt IOExceptions and internal code −1 take the Retry path. A new high
completed count resets the failure count to one. Retry reports waiting with
percent −1 and no transfer, then delays 1, 2, 4, 8, 16 or 30 seconds. Exceeding
MAX_FAILURES (6) throws TransferException without code. Restart clears the
counter and high-water mark and has no retry bound. Cancellation and other
unhandled exceptions propagate.

### Job progress

```kotlin
enum class JobState { RUNNING, WAITING_FOR_NETWORK, WAITING_TO_RETRY, HELD, PAUSED, DONE, FAILED }
enum class WaitReason { NETWORK, RETRY }
data class JobWait(val reason: WaitReason, val untilMs: Long? = null)
data class JobNumbers(
    val bytesDone: Long = -1,
    val bytesTotal: Long = -1,
    val downloadBps: Long = -1,
    val uploadBps: Long = -1,
    val itemsDone: Int = -1,
    val itemsTotal: Int = -1,
)
fun jobPercent(percent: Int, numbers: JobNumbers?): Int
```

JobState order is contractual. It distinguishes running, automatic network
wait, retry delay, held, paused, finished and failed work. JobWait records
WaitReason (NETWORK or RETRY) and optional retry time in epoch milliseconds.
JobNumbers uses −1 for unknown byte counts, rates in bytes/s and item counts.
jobPercent prefers nonnegative explicit percent, then bytes, then items with
nonnegative done and positive total. It truncates integer percentages and
clamps to 0–100, returning −1 without usable data. Multiplication can overflow.

### File placement and verification

```kotlin
object DownloadFiles {
    const val TORRENT_MAX_BYTES = 4L * 1024 * 1024
    const val DIGEST_MISMATCH = "the downloaded file does not match its published digest"
    fun freeName(folder: File, name: String): File
    fun newVersionFolder(games: File, name: String): File
    fun moveFile(from: File, to: File, rename: (File, File) -> Boolean = { a, b -> a.renameTo(b) })
    fun archiveStem(name: String): String?
    fun looksLikeMetalink(bytes: ByteArray): Boolean
    fun looksLikeTorrent(bytes: ByteArray): Boolean
    fun strongestDigest(sha256: String?, sha1: String?, md5: String?): Pair<String, String>?
    fun digestHex(file: File, algorithm: String): String
    suspend fun verifyDigest(file: File, sha256: String?, sha1: String?, md5: String?)
}
```

Run filesystem calls off the UI thread. Supply trusted names and exclusive
access. Probes reserve nothing. Filesystem security errors can propagate.

* freeName returns the first absent path, trying name then suffixes (2) to
  (99) before the last non-leading extension or at the end for directories
  and extensionless names. Exhaustion throws IllegalArgumentException.
* newVersionFolder returns an uncreated child. Blank, slash-containing, dot,
  dot-dot and existing names throw IllegalArgumentException.
* moveFile first calls rename (default renameTo). On false it copies to
  `.<name>.placing` beside the target, syncs, checks length, calls rename again
  and attempts source deletion. Missing parent or staging failure throws
  IllegalStateException with best-effort staging cleanup on copy/rename
  failure. Initial callback exceptions propagate. Unit does not guarantee
  source deletion. Existing targets depend on rename semantics.
* archiveStem strips zip, 7z or rar with preceding dot ignoring case, or
  returns null without a nonempty stem and matching suffix.
* looksLikeMetalink and looksLikeTorrent reject empty input or more than
  TORRENT_MAX_BYTES (4 MiB). The former checks the first 4096 UTF-8 bytes
  for leading < after BOM and common whitespace and case-insensitive metalink.
  The latter requires initial d and the byte sequence 4:infod. Both are hints.
* strongestDigest returns the first non-null algorithm/value pair in SHA-256,
  SHA-1, MD5 order or null. digestHex streams and closes the file, returning
  lowercase hex. I/O and unavailable algorithm errors propagate. verifyDigest
  suspends, returning Unit for no digest or case-insensitive match. It hashes
  and attempts deletion on mismatch on Dispatchers.IO, throwing
  IllegalStateException with DIGEST_MISMATCH on mismatch. Cancellation and
  digest errors propagate.

### Local address selection

```kotlin
object LocalAddresses {
    fun isLocal(address: InetAddress): Boolean
    fun passesFor(url: String, lookup: (String) -> List<InetAddress>): List<Pair<InetAddress, Int>>
    fun magnetAddresses(magnet: String): List<String>
}
```

isLocal recognizes IPv4 0/8, 10/8, 127/8, 100.64/10, 169.254/16, 172.16/12,
192.168/16, 192.0.0/24, 198.18/15 and first octet ≥224. IPv6 covers ::,
::1, fc00::/7, fe80::/10, fec0::/10 and ff00::/8. The 64:ff9b::/96 prefix
uses the embedded IPv4 check.

passesFor calls potentially blocking lookup with the unbracketed host and
returns distinct local address/port pairs. HTTP, HTTPS and FTP default to
80, 443 and 21. UDP requires a positive explicit port. Invalid URI, missing
host, unsupported scheme or lookup failure gives an empty list.
magnetAddresses extracts nonblank UTF-8 form-decoded tr, ws, xs and as
values in order, ignoring key case and skipping decoding failures.

### Redirect probes and user agents

```kotlin
object RedirectGuard {
    class Resolved(val url: String, val headers: Map<String, String>)
    class Answer(val status: Int, val location: String?)
    fun needsWalk(headers: Map<String, String>): Boolean
    fun carry(headers: Map<String, String>, from: URL, to: URL): Map<String, String>
    fun resolve(
        url: String,
        headers: Map<String, String>,
        ask: (url: String, headers: Map<String, String>, method: String) -> Answer = { u, h, m -> network(u, h, m) },
        allow: ((String) -> Unit)? = null,
    ): Resolved
}
```

Answer holds HTTP status and optional Location. Resolved holds the URL and
headers to submit. needsWalk detects Authorization, Proxy-Authorization,
Cookie, Referer or Origin ignoring case. carry preserves the same map for
equal hosts ignoring case and port unless leaving HTTPS. Otherwise it filters
those five headers.

resolve returns inputs untouched without allow or a watched header. Otherwise
it calls allow if provided before each URL and asks with HEAD, falling back
to GET on a response other than success (2xx) or redirect (3xx except 304
with non-null Location). Default blocking probes disconnect after use, with
20 s connect and 30 s read timeouts and GET Range bytes=0-0. Relative hops
use carry. A nonredirect result returns even on HTTP error. A sixth redirect
throws IOException. URL, connection and callback errors propagate.

```kotlin
object UserAgent {
    fun sanitize(webView: String): String?
    fun forDownloads(webView: String?): String
    const val FALLBACK_MAJOR = 140
    fun optionsFor(kind: DownloadKind, options: Map<String, String>, agent: String): Map<String, String>
}
```

sanitize extracts the first case-sensitive Chrome/ numeric major and returns
a fixed Android 10 mobile Chrome agent with that major or null if absent.
forDownloads always returns an agent using FALLBACK_MAJOR (140) if needed.
optionsFor adds user-agent only for URI without that exact key, otherwise
returning the input map.

## HTTP · dev.droidtop.shared.http

```kotlin
object Http {
    open class Failure(message: String, val status: Int? = null) : IOException(message)
    class TooLarge(val limit: Long) : Failure("The answer is larger than $limit bytes")
    const val MAX_REDIRECTS = 5
    class Request(
        val url: String,
        val method: String = "GET",
        val headers: Map<String, String> = emptyMap(),
        val body: ByteArray? = null,
        val allowPlainHttp: Boolean = false,
        val userAgent: String = "enginehost",
        val connectTimeoutMs: Int = 15_000,
        val readTimeoutMs: Int = 60_000,
    )
    fun read(request: Request, maxBytes: Long): ByteArray
    fun <T> open(request: Request, use: (InputStream) -> T): T
}
```

Http.Request stores request settings. Both operations block on the caller
thread. open configures HttpURLConnection without caching or automatic
redirects, sets the user agent then supplied headers and writes any body.
For 2xx it returns the result of use and closes the stream before returning.
Consume it inside the callback. Connections disconnect even on errors.
read returns a new in-memory byte array, throwing TooLarge(limit) when a
read takes the total above maxBytes. Supply a nonnegative, memory-safe limit.

Scheme matching is case-sensitive. Initial http requires allowPlainHttp and
no Authorization header ignoring case. Otherwise https is required. All
3xx responses require Location and an https destination after URI resolution.
At most MAX_REDIRECTS (5) hops are followed. Each reuses the requested
method, headers and body even across hosts. Only use trusted redirect chains.

Failure extends IOException with optional status, null for initial policy
errors and set for redirect policy errors and other non-2xx responses.
TooLarge extends Failure with null status. URI parsing, connection setup,
I/O and callback exceptions can also propagate directly.
