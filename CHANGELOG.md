# Changelog

## 0.1.0

- The repository, holding the download job model, resume, the aria2 bridge, mirrors, debrid.
- `downloads`: `JobState`, `WaitReason`, `JobWait`, `JobNumbers` and `jobPercent`, migrated from droidtop `plugin-host` JobModel.kt (unchanged).
- The build and test CI: `./gradlew test apiCheck`, the public API dump, and CI that tags `v<lib.version>` on a green main.
