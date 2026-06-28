# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

**Okoumé** — an open-source Spring Boot starter that diagnoses a Spring Boot app's JVM
right-sizing on Google Cloud Run: it computes the heap the container limit actually yields, flags
OOM risk, and estimates the monthly Cloud Run cost (FCFA). It is the showcase artifact for a Google
Developer Expert (Cloud) candidacy. See `Projet_Okoume_Proposition.md` for product spec and
`Whitepaper_Spring_Boot_Cloud_Run_Cloud_Code.md` for background.

**Stack:** Java 25, Spring Boot 4.1.0, multi-module Maven reactor. Base package `ga.banga.okoume`.

**Core principle:** strictly separate **measured** values (read live from JMX/cgroup → exact) from
**estimated** values (what-if heap + cost → carry explicit `assumptions`/`confidence`). Never present
the buildpack-default 250-thread what-if as the app's actual state.

## Modules

| Module | What it is |
|--------|-----------|
| `okoume-core` | Pure-Java engine (zero Spring): memory-calculator formula, Cloud Run cost model, right-sizing advisor. Reusable by any façade. |
| `okoume-spring-boot-autoconfigure` | Auto-configuration: reads measured JVM/cgroup state, exposes the `/actuator/rightsizing` endpoint, logs a startup diagnostic. |
| `okoume-spring-boot-starter` | Deps-only convenience artifact (add this one dependency). |
| `okoume-demo` | Minimal app consuming the starter; hosts the buildpack-validation integration test. |

The reactor root is a **packaging-`pom` parent** that imports the `spring-boot-dependencies` BOM
(it does NOT inherit `spring-boot-starter-parent`), so `okoume-core` stays Spring-free. Plugin
versions are pinned in the parent's `<pluginManagement>`. Only `okoume-demo` applies
`spring-boot-maven-plugin`.

## Commands

Use the Maven wrapper (`./mvnw` on Unix, `mvnw.cmd` on Windows / PowerShell).

```powershell
.\mvnw.cmd verify                              # Build + all unit/slice tests (buildpack IT excluded)
.\mvnw.cmd -pl okoume-core test                # Just the engine
.\mvnw.cmd -pl okoume-demo spring-boot:run     # Run the demo; GET /actuator/rightsizing
.\mvnw.cmd -pl okoume-demo -am spring-boot:build-image  # Build the demo OCI image (CDS on, needs Docker)
```

Run a single test:

```powershell
.\mvnw.cmd -pl okoume-core test "-Dtest=MemoryCalculatorTest"
```

### Buildpack-validation integration test (opt-in, needs Docker)

`OkoumeBuildpackValidationIT` (`@Tag("buildpack")`) proves `okoume-core` reproduces the JVM flags
the Paketo buildpack bakes into the image. It is **excluded by default** and enabled via the
`buildpack` profile (which clears `junit.excluded.groups`). It runs the image at 1&nbsp;GiB (512&nbsp;Mi
with default 250 threads yields a negative heap and the buildpack refuses to start — the very trap
Okoumé warns about).

```powershell
.\mvnw.cmd -pl okoume-demo -am spring-boot:build-image   # build okoume/demo:latest first
.\mvnw.cmd -pl okoume-demo verify -Pbuildpack            # then run the IT
```

## Notes

- Endpoint exposure is consumer-side: `management.endpoints.web.exposure.include=...,rightsizing`
  and `management.endpoint.rightsizing.access=read-only` (Boot 3.4+ uses `access`, not `enabled`).
- `HotSpotDiagnosticMXBean` is HotSpot-only (absent on GraalVM native) — the reader degrades those
  measured fields to "unavailable" rather than failing.
- Cgroup limit comes from `/sys/fs/cgroup/memory.max` (v2) → v1 → OS bean fallback; never from
  `Runtime.maxMemory()` (that is `-Xmx`, not the container limit).
- Cost: the exact figure is an order of magnitude; the robust output is the dominant driver.
