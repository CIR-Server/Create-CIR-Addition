# Compatibility regression checks

`tools/compatibility-regression/src/CompatibilityRegression.java` is a standalone Java 21 static regression harness. It reads class files with ASM and does not launch Minecraft or execute third-party mod classes. Both standalone harnesses live outside Gradle's JUnit source set because they require explicitly supplied mod JARs and are invoked manually; a successful Gradle build does not mean these harnesses were run.

Compile it with the project's runtime dependencies (ASM core/tree/analysis/util included) and compiled main classes on the classpath. Run:

```text
java -cp "<dependencies;main classes;test classes>" CompatibilityRegression <throughput-quest.jar> <ae2.jar> <neoforge-universal.jar> <patched-class-output>
```

Tested inputs for 3.4.8: ThroughputQuest 1.21.1-1.0.0, AE2 19.2.20, NeoForge 21.1.267. Checks cover both server/client accessor sites, unchanged surrounding instructions, idempotence, ASM stack/structure verification, the equivalent public AE2 APIs, missing optional mods, exact Create version gating, and the CIR protocol allowlist. All 2,301 assertions passed.

Historical 3.4.8 runtime checks from CONTRIBUTING.md included the following cases.

- Start a client and dedicated server; inspect mixin and payload registration logs.
- Enter a test world, configure a ThroughputQuest monitor, watch its item count, and confirm its client renderer works.
- With Create 6.0.10, remove a basin while its press is running and confirm there is no empty-stack disconnect.
- Confirm a 3.4.8 server accepts protocol 3.4.7 and 3.4.8 clients and rejects earlier protocols. A 3.4.8 client is not expected to connect to an unmodified 3.4.7 server.
- Check a setup without ThroughputQuest/AE2 and a Create version other than 6.0.10: optional patches must be skipped in the log.

Static checks cannot establish that runtime mixin application or a live connection succeeds. The 3.4.8 local build has not yet completed these runtime checks.

## 3.6.0 release checks

- Ran the packaged 3.6.0 and NeoForge Carpet 1.2.0 JARs with Create 6.0.10, Stock Bridge 0.2.0, AE2 19.2.20, Applied Flux, Applied Generators and Create Diesel Generators on NeoForge 21.1.267. All 144 required GameTests passed, including the shared Carpet suite, depot transfer after a redstone lock, funnel invalidation and bridge routing.
- NeoForge rejected Carpet 1.2.0-rc2 at dependency resolution. The dedicated server requires Carpet 1.2.0 stable or later. CIR protocol 3.5.5 is unchanged.
- Both load banners and versions appeared once. The login test checked a single delayed Create message with a clickable link. These checks do not exercise the graphical mod menu.

## RollingGate startup regression

Four live thread snapshots on 2026-11-20 showed RollingGate 1.1.0+build.66's configuration-loading worker stuck in `GLFW.glfwSetWindowAttrib`, while the render thread waited for that worker through `ModLoader.waitForFuture`. GLFW permits this window call only on the main thread.

`tools/rollinggate-regression/src` is an isolated test harness using fake Minecraft/GLFW endpoints. Compile it separately, then put its output directory first on the classpath, followed by compiled CIR classes and ASM dependencies. Run `RollingGateRegression <rolling-gate.jar>`. Never package these test doubles in the mod JAR.

All 14 assertions passed: the loading worker returns without waiting, no off-thread native call occurs, queued updates preserve handles/values/order, main-thread updates work, other/missing versions skip the patch, and both real target calls match the redirect descriptor. The original 2,301 regression assertions also passed again.

Runtime acceptance: start the previously hanging client, confirm the version-gated patch enables and the loading screen reaches the main menu, then enter a test world and verify ThroughputQuest. Recheck logs for mixin errors. A dedicated server must not load `MixinRollingGateWindow` or its client helper.

## Observed client runtime result (2026-11-20)

The repaired client loaded MixinRollingGateWindow at 20:54:56, registered CIR payload handlers at 20:55:24, started an integrated server at 20:55:52, and applied MixinNetworkComponentNegotiator at 20:55:59. The player entered the world successfully. The user then confirmed that placing/configuring the ThroughputQuest monitor produced correct counts and rendering. Startup, world entry, protocol 3.4.8 local connection and the reported ThroughputQuest reproduction now pass.

Dedicated-server startup, live protocol 3.4.7 client compatibility, and the full optional-mod/version runtime matrix have not been performed. No remote deployment has occurred. GitHub release v3.4.8 was subsequently published at the user's request with these validation limits documented in its release notes.

## 3.5.5 session verification

After running the local packaging harness, run the offline checks with JDK 21.

```powershell
.\tools\session-regression\check.ps1 -JdkHome 'C:\Program Files\Java\jdk-21'
```

The script reads the compile harness classpath from `build/compile-cache/classpath.txt` and the packaged JAR for `mod_version`. Use `-GameJar`, `-ModJar` or `-ClasspathFile` to override paths. Tests live outside the shipped source set and make no network requests.

- SessionRegression injects temporary failures, invalid sessions, delayed results, cancellation and worker saturation. Only a profile returned by the original verifier may succeed.
- LoginMixinCheck applies the packaged server entry with Sponge Mixin and MixinExtras to the actual 1.21.1 login worker. It checks the call counts and verifies the resulting methods with ASM. A separate client run must leave the worker untouched.
- On an isolated dedicated server with Create 6.0.x, NeoForge Carpet 1.2.0-rc1 or later and a matching CIR 3.5.5 client, verify online login, a rejected invalid session, and the original behavior with `authRetryEnabled=false`. These are separate live tests. The isolated transformer does not run the full mod list.

## 3.6.1 spatial anchors and protocol

The local Java 21 build passed 2,314 compatibility assertions, 1,088 Stock Bridge checks and 91 session verification checks. Offline Mixin transformation of AE2 19.2.20 confirmed the hooks on `forceChunk` and `validateTickets`. A simulated world tested the transformed service with mixed tickets and the guard disabled. NeoForge 21.1.267 config correction preserved an explicit opt-out and added the new default to an existing config. The save stall and client login still need in-game verification.

- Test the packaged 3.6.1 JAR with both protocol arguments set to `3.6.1`. Reject `3.5.5` (used by both 3.6.0 and 3.5.5), `3.5.0`, malformed versions and missing versions in either direction. Other namespaces retain their normal equality checks.

- Check the optional mixin gate with neither mod, either mod alone, then both. Only the last combination should apply `MixinSableSpatialAnchor`. An existing config without `sableAnchorGuard` should gain a top-level Boolean set to true. An explicit false should survive config correction.
- On a disposable copy with AE2 19.2.20, Sable 2.0.6 and NeoForge 21.1.267, connect one spatial anchor to nodes in ordinary chunks and in a Sable plot. Compare against the container's chunk bounds in that world. Check that an ordinary request succeeds, a plot request returns false, and releasing a previous ticket still works.
- Restart with a mixture of saved tickets. Only the plot ticking tickets from AE2 should disappear from both the persisted ticket set and the anchor's restored chunks. Check a second restart for repeated removals. Verify that Sable and other controllers retain their tickets.
- On the test copy, run `save-all flush` with the structure loaded and review save completion and server tick times. Repeat from the original snapshot with `sableAnchorGuard = false` and check that both new requests and ticket restoration follow AE2's original behavior. Use an isolated world for this comparison because the original stall can recur.

## 3.5.5 Carpet compatibility and Create diagnostics

- Tested the release JAR on NeoForge 21.1.267 with Create 6.0.10. Carpet 1.2.0-rc1 and 1.2.0-rc2 each passed four diagnostics GameTests. The RC2 run included Sable, Create Aeronautics and Power Loader.
- The dedicated server rejected Carpet 1.2.0beta and a missing Carpet installation. The Maven range also accepts 1.2.0-rc3, 1.2.0-rc10, 1.2.0-rc100 and 1.2.0 stable.
- Run `/profile create 200` while a machine is active, then check the report for timings and coordinates. Use `/profile create chunkloads minecraft:overworld` to inspect overlapping tickets separately.
