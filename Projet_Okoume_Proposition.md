# Okoumé — Proposition de projet

> **Objectif stratégique :** produire un artefact technique de référence (open-source + article + vidéo) qui démontre publiquement une expertise pointue sur **Google Cloud Run + Java/Spring**, en vue d'une candidature **Google Developer Expert (catégorie Cloud)**.
> **Stack cible :** Java 25 (LTS) + Spring Boot 4.1.0, déployé sur Cloud Run.
> **Auteur :** BANGA Romaric — Juin 2026.

> 🌳 **Nom retenu : Okoumé** — d'après l'arbre emblématique du Gabon, réputé *léger mais solide* : la métaphore exacte d'une JVM lean sur Cloud Run. Cohérent avec la marque MboloPay. *Tagline : « Garde ta JVM légère comme l'okoumé. »*
> Identifiants techniques : `okoume` (sans accent) — artefact `okoume-spring-boot-starter`, préfixe de config `okoume.*`. L'endpoint reste `/actuator/rightsizing` (fonctionnel et découvrable).

---

## 1. Contexte et positionnement

Cette proposition découle du *Livre Blanc — Dimensionnement, CNCF Buildpacks et Boucle de Rétroaction* (`Whitepaper_Spring_Boot_Cloud_Run_Cloud_Code.md`).

Le whitepaper couvre plusieurs axes. Un article déjà publié ([ban.ga/posts/spring-native-cloud-run](https://ban.ga/posts/spring-native-cloud-run/)) traite **l'axe « démarrage rapide » (Native/GraalVM)**. Pour **ne pas se répéter** et construire un corpus cohérent, ce projet exploite **deux axes non encore couverts** :

- **§7 — Mémoire / FinOps** : le *fond* (la substance de l'outil).
- **§5 — DevEx / Cloud Code** : le *médium* (le décor de la vidéo de démonstration).

---

## 2. Analyse des deux axes

### 2.1 §7 — Mémoire / FinOps

**Problème réel :** la majorité des développeurs Java sur Cloud Run **sur-provisionnent la mémoire par peur du OOM-kill**, sans comprendre la relation entre le palier mémoire Cloud Run et le heap réel de la JVM (rappel §3.1 : *le heap est un reste* ≈ 424 Mo sur 1 Gi).

**Insight contre-intuitif (vérifié sur les prix 2026)** — c'est ce qui rend le contenu « expert » et non « hype » :

| Profil | Effet d'un rightsizing 1 Gi → 512 Mi |
|---|---|
| **Scale-to-zero, faible trafic** (2M req/mois, 200 ms) | **≈ 0 $ d'économie** : la mémoire est absorbée par le free tier (360 000 GiB-s/mois) ; **c'est le CPU qui domine**. |
| **`min-instances=1` (toujours allumé)** | RAM : ~5,6 $ → ~2,3 $ (−58 %), **mais le CPU always-on coûte ~58 $/mois** et écrase tout. |

**Message expert qui en découle :** « Ne rightsize pas ta RAM à l'aveugle. Selon ton profil de trafic, soit ça ne change rien, soit le vrai problème est le CPU always-on — et la seule vraie économie est le **Native qui autorise le scale-to-zero sans douleur**. » → rebranche naturellement sur l'article Native existant.

**Pourquoi un OUTIL et pas un article :** trois besoins qu'un texte ne peut pas servir —
1. **Prédire** le heap avant de déployer (offline, instantané) ;
2. **Lire** le p99 réel via l'API Cloud Monitoring ;
3. **Traduire** le tout en coût mensuel (FCFA) et recommander le palier le moins cher *qui ne OOM pas*.

### 2.2 §5 — DevEx / Cloud Code

**Constat franc :** Cloud Code + émulateur Cloud Run + Skaffold sont **matures et déjà fournis par Google** (buildpacks supportés, file-sync, debug local et distant). **Il n'y a quasiment rien de neuf à construire ici.**

**Conclusion :** §5 n'est pas un axe « outil » mais un axe « **médium** ». Sa valeur : être le **décor de la vidéo** (montrer dans IntelliJ le cycle code → Cloud Run sans friction). En faire un projet séparé serait artificiel.

---

## 3. La proposition : `Okoumé`

> **Pitch :** *« combien de RAM ta Spring Boot a-t-elle vraiment besoin, et combien gaspilles-tu chaque mois ? »*

> ✅ **FORME RETENUE (décision) : Spring Boot Starter** — une dépendance qui expose `/actuator/rightsizing` et auto-diagnostique l'application. **Aucun prior-art équivalent.** Façade choisie parmi : (A) app web 3 modes, (B) plugin Maven/CLI, (C) calculateur web public, (D) **Spring Boot Starter ✓**. Voir §3bis.

**Avantage décisif du starter vs une calculatrice :** il lit les **vraies valeurs runtime** de l'app — nombre de classes réellement chargées (`ClassLoadingMXBean`), threads Tomcat configurés, limite cgroup détectée — au lieu de *deviner*. Il diagnostique l'app réelle, pas une estimation.

### 3.1 Fonctionnalités — MVP (3 modes)

**Mode 1 — Predict (offline, zéro cloud)**
- Entrées : palier mémoire (ex. 512 Mi), nb de threads, nb de classes (ou estimation Spring typique), options JVM.
- Sortie : heap calculé (formule §3.1 réimplémentée), décomposition visuelle (Code Cache / Metaspace / piles / Direct Memory / Heap), **drapeau de risque OOM**.
- Valeur : rend le §3.1 *interactif*.

**Mode 2 — Observe (lit Cloud Monitoring)**
- Entrée : nom d'un service Cloud Run.
- Sortie : **p99 de `run.googleapis.com/container/memory/utilizations`** sur 7/30 jours, marge restante vs palier actuel.
- Valeur : automatise la boucle de rightsizing §7.2.

**Mode 3 — Recommend (le payoff FinOps)**
- Combine Modes 1 + 2 + profil de trafic (req/mois, durée moyenne, min-instances).
- Sortie : **palier le moins cher qui tient**, traduit en **FCFA/mois**, avec l'insight honnête « ton coût dominant est le CPU, pas la RAM » lorsque c'est le cas.
- Option : comparaison de coût JVM vs Native.

### 3.2 Stack technique (cohérente + « dogfooding »)

| Brique | Choix |
|---|---|
| Backend | Spring Boot 4.1.0 / Java 25 (prouve la stack du whitepaper) |
| Calcul mémoire | Réimplémentation de la formule (~100 lignes documentées) ou wrap du binaire `java-buildpack-memory-calculator` |
| Monitoring | Client Java Cloud Monitoring (`timeSeries.list` sur le ratio) |
| Modèle de coût | Prix Cloud Run 2026 encodés (voir §5) |
| UI | Minimale (Thymeleaf ou front léger), **pas de SPA lourde** |
| Build & déploiement | CDS (`BP_JVM_CDS_ENABLED=true`) + `--source .` + `--cpu-boost` |
| DevEx | `skaffold.yaml` + config Cloud Code (support de la vidéo §5) |

### 3.3 Faisabilité (vérifiée)

| Brique | Statut |
|---|---|
| Formule mémoire | Documentée (Paketo / CloudFoundry) — réimplémentable ✅ |
| Métrique p99 | `container/memory/utilizations`, API Monitoring standard ✅ |
| Modèle de coût | Prix publics, encodables ✅ |
| Cloud Code DevEx | Émulateur + Skaffold + buildpacks confirmés ✅ |
| Ampleur | 3 modes, 1 service, UI minimale → **2–3 week-ends** ✅ |

---

## 4. Données de référence (à encoder dans l'outil)

### 4.1 Formule mémoire (java-memory-calculator)

```
Heap = Mémoire totale − Headroom − Direct Memory − Metaspace
       − Reserved Code Cache − (Thread Count × Thread Stack Size)
```

Défauts : Headroom 0 %, Direct Memory 10M, Metaspace `(5800 × nb classes) + ~14M`,
Reserved Code Cache 240M, Thread Stack 1M, Thread Count 250.

### 4.2 Métrique d'observation
`run.googleapis.com/container/memory/utilizations` — ratio 0→1 (distribution).
OOM-kill à 1.0 ; alerte recommandée à **0.85**.
*(Correction utile : le whitepaper mentionnait `container/memory/used` ; la métrique réelle est `…/utilizations`.)*

### 4.3 Prix Cloud Run 2026 (Tier 1, CPU toujours alloué)
- Free tier mensuel : **180 000 vCPU-s**, **360 000 GiB-s**, **2 M requêtes**.
- Au-delà : **0,000024 $/vCPU-s**, **0,0000025 $/GiB-s**, **0,40 $/M requêtes**.
- Variante Tier 2 (CPU alloué à la requête uniquement) : tarifs différents à encoder en option.

---

## 5. Plan de publication (article + vidéo)

- **Article** (`ban.ga`) : *« J'ai construit un outil qui te dit combien de RAM ta Spring Boot gaspille vraiment sur Cloud Run »*.
  Hook : le calcul contre-intuitif (« rightsizer ta RAM peut t'économiser 0 $ — voici pourquoi, et où va vraiment ton argent »). **Complète** l'article Native sans le répéter.
- **Vidéo** (rôle de §5) : *« Du code à Cloud Run sans quitter IntelliJ »* — construction/lancement de `Okoumé` dans **Cloud Code** (émulateur local → watch mode → déploiement), puis usage en direct pour rightsizer un vrai service. **Une vidéo = deux sujets démontrés.**

---

## 6. Jalons

| Étape | Livrable |
|---|---|
| 1 | `okoume-core` (Java pur) : `MemoryCalculator` (formule §4.1) + tests unitaires |
| 2 | **Test de validation contre le buildpack** : `spring-boot:build-image`, capture des flags JVM réels (`-Xmx`, `-XX:MaxMetaspaceSize`…), assertion que `okoume-core` les reproduit à l'octet près. *(Transforme « j'estime » en « j'ai vérifié » — section d'article clé.)* |
| 3 | `okoume-spring-boot-starter` : auto-config + lecture JMX/cgroup (`measured`) + endpoint `/actuator/rightsizing` + log de démarrage |
| 4 | `CostModel` + `RightsizingAdvisor` (bloc `estimated` avec `assumptions`/`confidence`) |
| 5 | ✅ Mode Observe : `CloudMonitoringObserver` (RestClient + ADC, léger — pas le SDK gRPC) lit le p99 de `container/memory/utilizations` via l'API REST Monitoring. Optionnel/conditionnel (`@ConditionalOnClass` google-auth + `okoume.observe.service`). Dégrade en note si pas de creds/données. |
| 6 | ✅ App de démo déployable sur Cloud Run (CDS + cpu-boost) : `deploy/cloudRunDeploy.ps1` + `skaffold.yaml`/`service.yaml` Cloud Code |
| 7 | Rédaction article + tournage vidéo |

### Jalon 2 — résultat de validation (réel, 2026-06-28)

Image construite via Paketo (`spring-boot:build-image`), exécutée à **1 GiB**. Ligne du `java-memory-calculator` :

```
Calculated JVM Memory Configuration: -XX:MaxDirectMemorySize=10M -Xmx457416K
-XX:MaxMetaspaceSize=79159K -XX:ReservedCodeCacheSize=240M -Xss1M
(Total Memory: 1G, Thread Count: 250, Loaded Class Count: 11562, Headroom: 0%)
```

| Flag | Paketo (réel) | `okoume-core` | Écart |
|---|---|---|---|
| `-Xmx` | 468 393 984 o | 468 394 224 o | **240 o** |
| `MaxMetaspaceSize` | 81 058 816 o | 81 059 600 o | **784 o** |

Sur un heap de ~468 Mo, l'écart est de **240 octets** (l'arrondi au K près du buildpack). `okoume-core` est **byte-for-byte aligné** sur Paketo → accroche d'article : *« mon calculateur reproduit la sortie officielle de Paketo à 240 octets près »*. IT : `OkoumeBuildpackValidationIT` vert.

---

## 7. Décisions ouvertes

1. **Forme de l'UI** : Thymeleaf (server-side, simple) vs front léger (HTMX / petit JS).
2. **Calcul mémoire** : réimplémentation pure Java vs wrap du binaire Go existant.
3. **Authentification Monitoring** : compte de service dédié (lecture seule `roles/monitoring.viewer`).
4. **Domaine de démo** : générique (n'importe quel service Cloud Run) vs branché sur MboloPay (continuité de récit).

---

## 8. Prochaine étape

➡️ **Cahier des charges détaillé du starter** (logique de `okoume-core`, packaging, tests) puis **squelette du repo**, sur la base de la maquette §9 validée.

---

## 3bis. Forme retenue — `okoume-spring-boot-starter`

### Structure modulaire (un moteur, réutilisable)

```
okoume/ (pom parent)
├── okoume-core/                  ← Java pur, ZÉRO dépendance Spring
│   ├── MemoryCalculator               (formule §4.1)
│   ├── CostModel                      (prix §4.3, multi-devise dont FCFA)
│   └── RightsizingAdvisor             (reco : palier/threads le moins cher sans OOM)
└── okoume-spring-boot-starter/   ← auto-config + endpoint Actuator
    ├── OkouméAutoConfiguration
    ├── OkouméEndpoint            (@Endpoint id = "rightsizing")
    └── OkouméProperties          (préfixe okoume.*)
```

> `okoume-core` est volontairement découplé de Spring : il pourra alimenter plus tard les autres façades (plugin Maven, web, calculateur public) **sans réécriture**.

### Les 3 modes, version starter

- **Predict** → calculé au démarrage à partir des **vraies valeurs runtime** (classes chargées, threads, limite cgroup).
- **Observe** *(optionnel)* → si `okoume.observe.service` est configuré, lit le p99 de `container/memory/utilizations` via Cloud Monitoring.
- **Recommend** → exposé dans la réponse de l'endpoint + log de démarrage si risque OOM.

---

## 9. Maquette — contrat développeur (à valider avant code)

### 9.1 Ce que le dev ajoute

```xml
<dependency>
  <groupId>ga.banga</groupId>
  <artifactId>okoume-spring-boot-starter</artifactId>
  <version>0.1.0</version>
</dependency>
```

### 9.2 Configuration (`application.properties`)

```properties
okoume.enabled=true
# Profil de trafic pour l'estimation de coût
okoume.cost.requests-per-month=2000000
okoume.cost.avg-duration-ms=200
okoume.cost.min-instances=0
okoume.cost.currency=XAF        # FCFA
okoume.cost.region-tier=1
# Observe (optionnel) : lecture du p99 réel
okoume.observe.service=mbolopay
okoume.observe.window-days=30
```

### 9.3 Log de démarrage (le « wow » visible dans les logs Cloud Run)

```
INFO  Okoumé : Mesuré — heap réel = 124 Mo | metaspace 96 Mo | threads vivants 43 | limite 512Mi.
WARN  Okoumé : ⚠ Estimation what-if — au dimensionnement PAR DÉFAUT du buildpack (250 threads),
WARN  Okoumé :   le heap tomberait à -89 Mo sur 512Mi → OOM/échec de démarrage.
INFO  Okoumé :   Reco : server.tomcat.threads.max=50 → heap ≈ 111 Mo ✅ (ou mémoire = 1Gi)
INFO  Okoumé :   Coût estimé (ordre de grandeur) : ~3 250 FCFA/mois — moteur dominant : CPU (96%).
```

> Le log distingue explicitement **« Mesuré »** (exact) de **« Estimation »** (hypothèses). Même discipline que le contrat JSON §9.4.

### 9.4 Contrat de l'endpoint `GET /actuator/rightsizing`

**Principe directeur :** séparer ce qui est **`measured`** (lu via JMX/cgroup → exact, inattaquable) de ce qui est **`estimated`** (recalculé → barres d'erreur assumées). Chaque estimation expose ses **`assumptions`** et un niveau de **`confidence`**. C'est ce qui distingue un outil d'expert d'une calculatrice qui ment sur sa précision.

```json
{
  "measured": {
    "memoryLimit": "512Mi",
    "actualMaxHeap": "...",
    "actualMaxMetaspace": "...",
    "reservedCodeCache": "240M",
    "threadStackSize": "1M",
    "liveThreadCount": 43,
    "loadedClassCount": 14820,
    "source": "JMX (Runtime, HotSpotDiagnosticMXBean) + cgroup memory.max"
  },
  "estimated": {
    "whatIf": {
      "memoryLimit": "512Mi",
      "threadCountAssumed": 250,
      "metaspace": "101M",
      "nonHeapTotal": "601M",
      "computedHeap": "-89M",
      "oomRisk": "HIGH",
      "projectedHeapAfterFix": "111M"
    },
    "cost": {
      "currency": "XAF",
      "estPerMonth": 3250,
      "dominantDriver": "CPU",
      "breakdown": { "cpu": 0.96, "memory": 0.03, "requests": 0.01 }
    }
  },
  "observed": {
    "memoryUtilizationP99": null,
    "note": "définir okoume.observe.service pour le p99 réel (Cloud Monitoring)"
  },
  "suggestion": {
    "action": "REDUCE_THREADS_OR_INCREASE_MEMORY",
    "options": ["server.tomcat.threads.max=50", "memory=1Gi"]
  },
  "assumptions": [
    "threadCount=250 → défaut du memory-calculator du buildpack, NON mesuré (threads réels vivants = 43)",
    "metaspace = 5800 × loadedClassCount + 14M",
    "coût : concurrency=1 et facturation CPU always-on (simplification)",
    "profil de trafic issu de la config, non tiré de Monitoring"
  ],
  "confidence": {
    "measured": "exact",
    "whatIf": "directionnel (±metaspace selon classes, ±threads)",
    "cost": "ordre de grandeur — insight qualitatif (driver dominant) robuste, montant exact mou"
  }
}
```

> **Pourquoi deux chiffres de heap qui semblent se contredire ?** `measured.actualMaxHeap` = le heap *réel* configuré par le buildpack sur cette app. `estimated.whatIf.computedHeap = -89M` = ce que produirait le **dimensionnement par défaut du buildpack (250 threads)** sur 512Mi — un piège réel (OOM/échec de démarrage). Les deux sont vrais : ils répondent à deux questions distinctes. L'outil l'explicite au lieu de masquer.
