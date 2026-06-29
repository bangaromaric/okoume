# Okoumé 🌳

> *Garde ta JVM légère comme l'okoumé.*

**Okoumé** is a Spring Boot starter that tells you how much heap your Spring Boot app **actually**
gets from a Google Cloud Run memory limit, whether it risks an **OOM at startup**, and roughly what
it **costs per month** — in USD or FCFA.

Named after Gabon's emblematic tree (light yet strong), the metaphor for a lean JVM on serverless.

## Why

On Cloud Run the JVM heap is a *remainder*: `heap = limit − headroom − direct − metaspace −
codeCache − threads×stack`. With the buildpack-default 250 threads, a 512&nbsp;Mi service computes a
**negative heap** and fails to start. Most teams over-provision out of fear. Okoumé makes the math
visible — and honest.

**Measured vs estimated.** Okoumé separates what it *reads* from the running JVM/cgroup (exact)
from what it *computes* (what-if heap, cost — with stated assumptions and confidence). It never
dresses an estimate up as a measurement.

## Use

Add the starter:

```xml
<dependency>
    <groupId>ga.banga</groupId>
    <artifactId>okoume-spring-boot-starter</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Expose the endpoint:

```properties
management.endpoints.web.exposure.include=health,rightsizing
management.endpoint.rightsizing.access=read-only

# Optional: traffic profile for the cost estimate
okoume.cost.currency=XAF
okoume.cost.min-instances=0
okoume.cost.requests-per-month=2000000

# Optional (Phase 2): live p99 from Cloud Monitoring. Needs
# com.google.auth:google-auth-library-oauth2-http on the classpath + ADC.
okoume.observe.service=okoume
okoume.observe.project-id=your-gcp-project
```

Then `GET /actuator/rightsizing`:

```jsonc
{
  "measured":  { "memoryLimit": "512Mi", "actualMaxHeap": "...", "liveThreadCount": 43, "loadedClassCount": 14820, "source": "..." },
  "estimated": {
    "whatIf": { "threadCountAssumed": 250, "computedHeap": "-84Mi", "oomRisk": "HIGH", "projectedHeapAfterFix": "111Mi" },
    "cost":   { "currency": "XAF", "estPerMonth": 3168, "dominantDriver": "CPU", "breakdown": { "cpu": 0.96, "memory": 0.03, "requests": 0.01 } }
  },
  "observed":   { "memoryUtilizationP99": null, "note": "..." },
  "suggestion": { "action": "REDUCE_THREADS_OR_INCREASE_MEMORY", "options": ["server.tomcat.threads.max=50", "memory=1.0Gi"] },
  "assumptions": [ "threadCount=250 (buildpack default, NOT measured; live threads=43)", "..." ],
  "confidence":  { "measured": "exact", "whatIf": "directional", "cost": "order-of-magnitude" }
}
```

A diagnostic is also logged at startup (separating `Mesuré` from `Estimation`).

## Build

```powershell
.\mvnw.cmd verify     # build + tests
```

See `CLAUDE.md` for module layout, the opt-in buildpack-validation test, and gotchas.

## Deploy (Cloud Run, JVM + CDS)

The demo deploys to Cloud Run on **512 Mi** by *eating its own dog food*: with the buildpack's
default 250 threads, 512 Mi yields a negative heap and the container refuses to start — exactly the
trap Okoumé flags. Budgeting **50 threads** (`BPL_JVM_THREAD_COUNT=50`) brings the heap back to
~135 MiB. Okoumé, deployed on half the RAM, by its own advice.

```powershell
# Okoumé-optimized profile (default): 512Mi + 50 threads + --cpu-boost
.\deploy\cloudRunDeploy.ps1

# Safe profile (no thread tuning):
.\deploy\cloudRunDeploy.ps1 -Memory 1Gi -ThreadCount 0
```

`skaffold.yaml` + `service.yaml` enable the **Cloud Code** workflow in IntelliJ (local Cloud Run
emulator + deploy). Full prerequisites and the dogfooding story: **`docs/deploy-cloud-run.md`**.

## Modules

- **okoume-core** — pure-Java engine (memory formula + cost model + advisor), zero Spring.
- **okoume-spring-boot-autoconfigure** — JMX/cgroup reader + `/actuator/rightsizing` + startup log.
- **okoume-spring-boot-starter** — add-this-one dependency.
- **okoume-demo** — sample app + buildpack-validation IT.

## License

Apache-2.0 © BANGA Romaric
