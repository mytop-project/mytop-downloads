# Changelog

## 0.2.1

- Cancel or pause a transfer even when the engine accepts it just as the job is cancelled. Swarm metadata handoffs stop their discovered file transfers once and retain partial files for resuming.
- Release qualified unstable, testing and stable source from their matching branches; preserve existing version tags.

## 0.2.0

- `downloads`: `UploadRequest` and `EngineFetch.upload`, the other direction of a transfer: a file of the engine's folder sent as the raw body (no multipart) of a PUT or POST to an https address, any 2xx answer saved beside it; `EngineOptions.forUpload`. `EngineConfig` drops an `upload-file` outside the engine's folder. Needs aniki-dl with `upload-method` and `upload-file`.
- `downloads`: `DownloadFiles`, the file steps of a finished download, moved in from OniiDroid's `DownloadJobs`: `freeName` (never replaces a file), `newVersionFolder`, `moveFile` (across volumes), `archiveStem`, `looksLikeTorrent`, `looksLikeMetalink`, `strongestDigest`, `digestHex`, `verifyDigest`.
- New module `http`: `Http`, Enginehost's one HTTP helper (https only, redirects followed by hand and only to https, plain http only when the caller allows it and never with a key, answers bounded), moved here unchanged apart from the package. Plain JVM, no dependencies.
- `downloads`: the guarded fetch, moved in from OniiDroid's `net-core`: `EngineFetch` (one transfer or swarm through an engine, with its polling, local-network passes and refusals), `TransferEngine`, `SwarmSource`, `Transfer`, `TransferRequest`, `SwarmRequest`, `EngineOptions`, `EngineErrors`, `RedirectGuard` (every redirect hop checked) and `LocalAddresses`. Adds kotlinx-coroutines as an `api` dependency. Tests moved with it.
- `downloads`: the engine's platform-neutral parts, moved in from the aria2-engine repo: `DownloadRequest`, `DownloadKind`, `DownloadStatus`, `DownloadFile`, `EngineEvent`, `EngineConfig` (the options an engine refuses, forces or defaults), `UserAgent`, and `DownloadEngineControl`, the interface a program uses whatever runs the engine. The Android implementation goes to mytop-android.

## 0.1.0

- The repository, holding the download job model, resume, the aria2 bridge, mirrors, debrid.
- `downloads`: `JobState`, `WaitReason`, `JobWait`, `JobNumbers` and `jobPercent`, migrated from droidtop `plugin-host` JobModel.kt (unchanged).
- The build and test CI: `./gradlew test apiCheck`, the public API dump, and CI that tags `v<lib.version>` on a green main.
