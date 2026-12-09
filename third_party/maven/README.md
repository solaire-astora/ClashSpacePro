# Vendored Maven artifacts

Artifacts the build needs that are not on Maven Central or Google Maven. The PICO Vibe Lab
cloud packager only fetches dependencies from public Maven repositories it can reach, so these
are kept in the repository and served to Gradle as a file repository (see the root
`build.gradle.kts`, `exclusiveContent` for `com.github.kr328.kaidl`).

| Artifact | Version | License | Source |
|---|---|---|---|
| `com.github.kr328.kaidl:kaidl` (KSP processor) | 1.15 | MIT (per its POM) | https://github.com/Kr328/kaidl, as published in MetaCubeX/maven-backup |
| `com.github.kr328.kaidl:kaidl-runtime` | 1.15 | MIT (per its POM) | same |

The files are byte-identical to the published ones: the SHA-256 values in each `.module` file
match the `.jar` / `.aar` next to it.
