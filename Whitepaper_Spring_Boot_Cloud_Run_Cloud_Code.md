# Livre Blanc — Dimensionnement, CNCF Buildpacks et Boucle de Rétroaction pour Microservices Spring Boot sur Google Cloud Run

> Cible technique : **Java 25 (LTS, OpenJDK)** + **Spring Boot 4.1.0** (Spring Framework 7), déployé sur **Google Cloud Run** (deuxième génération).
> Alignement Architectural, DevEx et FinOps — Juin 2026.

Ce document formalise les arbitrages techniques, d'ingénierie système, de vélocité de développement (DevEx) et de FinOps requis pour exécuter de manière optimale des charges de travail d'entreprise basées sur **Spring Boot 4.1.0 / Java 25** au sein de l'environnement managé serverless **Google Cloud Run**.

---

## 1. Alignement systémique : la JVM face au Serverless

L'exécution d'une application JVM dans un environnement éphémère et scalable pose un défi inhérent : l'empreinte mémoire d'initialisation et le cycle de warmup du compilateur JIT (Just-In-Time) s'opposent à la réactivité attendue d'une plateforme Container-as-a-Service.

Trois caractéristiques de la JVM doivent être maîtrisées sur Cloud Run :

1. **Cold start** : démarrage du conteneur, puis de la JVM, puis du contexte Spring avant la première requête.
2. **Warmup JIT** : le code n'atteint sa performance maximale qu'après compilation C2, donc après un certain volume de trafic.
3. **Empreinte mémoire** : le Heap et les zones natives (Metaspace, Code Cache, piles de threads, mémoire directe) doivent tenir dans la limite cgroup, sous peine de terminaison du conteneur par la plateforme (équivalent **OOM**).

Le **Google Cloud Well-Architected Framework** préconise un compromis optimal entre coût d'infrastructure (FinOps) et excellence opérationnelle (performance). Avec **Java 25 et Spring Boot 4**, ces trois problèmes se traitent désormais en priorité par des mécanismes de plateforme — **CDS / AOT Cache** (§3) et **compilation native GraalVM** (§4) — le réglage manuel de flags JVM devenant un complément, et non la stratégie centrale.

---

## 2. Profil de dimensionnement de référence

Profil typique d'un microservice d'entreprise (couche d'accès Spring Data + validation + sécurité), **en mode JVM classique** :

| Composant | Seuil recommandé | Justification technique |
|-----------|------------------|-------------------------|
| **Mémoire (RAM)** | **512 Mi – 1 Gi** | Avec le CDS activé et une charge modérée, **512 Mi est souvent suffisant** ; 1 Gi reste un point de départ sûr avant rightsizing (§6). Couvre Heap + Metaspace + Reserved Code Cache + piles de threads + Direct Memory. Le dépassement de la limite cgroup provoque la **terminaison de l'instance** par Cloud Run. |
| **CPU (vCPU)** | **1 vCPU** | Alloue les cycles requis aux threads de compilation HotSpot (C1/C2) et au démarrage du contexte Spring. À **combiner avec `--cpu-boost`** (§2.2) pour réduire la latence du cold start. |

> ⚠️ **Mode Native (GraalVM) :** ces seuils chutent fortement — typiquement **128–256 Mi**, et le cold start passe sous les ~100 ms. Voir §4.

### 2.1 Directive d'ingénierie : allocation CPU

Deux objectifs distincts appellent deux leviers distincts :

- **Cold start (démarrage d'une nouvelle instance)** → **`--cpu-boost`**. Cloud Run alloue dynamiquement davantage de CPU pendant le démarrage. La fonctionnalité est **activée par défaut** sur les nouveaux services et réduit le temps de démarrage **jusqu'à ~50%** pour les applications Spring.
- **Warmup JIT continu / latence du premier appel après inactivité** → **`--no-cpu-throttling`** (CPU toujours alloué : la compilation de fond se poursuit entre les requêtes) **et/ou `--min-instances=1`** (maintenir une instance chaude pour annihiler la latence d'aiguillage).

> 💡 Pour un service critique : combiner **`--cpu-boost`** (accélère les montées en charge) **et `--min-instances=1`** (supprime le cold start sur le chemin nominal). Tenir compte du coût de `--min-instances` (instance facturée en continu) et de `--no-cpu-throttling`.

### 2.2 Exemple de déploiement

```bash
gcloud run deploy enterprise-spring-service \
  --source . \
  --memory 1Gi \
  --cpu 1 \
  --cpu-boost \
  --min-instances 1 \
  --concurrency 80 \
  --update-env-vars "^@^JAVA_TOOL_OPTIONS=-Xss512k -XX:+UseCompactObjectHeaders" \
  --allow-unauthenticated
```

> **Note sur les variables d'environnement :** `--set-env-vars` utilise la **virgule** comme séparateur d'entrées ; toute valeur contenant une virgule (fréquent dans les options JVM) casse le parsing. Utiliser `--update-env-vars` avec le délimiteur personnalisé `^@^`, qui redéfinit le séparateur sur `@` le temps de la commande.

---

## 3. CNCF / Paketo Buildpacks et calcul mémoire

L'écriture manuelle de `Dockerfile` introduit un risque de dérive de configuration (Configuration Drift) et de vulnérabilités au niveau des couches OS. L'approche recommandée s'appuie sur les **Cloud Native Buildpacks (CNCF)**, via les **Paketo Java Buildpacks** — exactement ce que produit `spring-boot:build-image`.

### 3.1 Le `java-memory-calculator`

À l'initialisation du conteneur, le composant interroge les limites **cgroup** imposées par l'infrastructure Cloud Run et calcule l'allocation mémoire. **Point clé : le Heap est obtenu comme un RESTE**, et non comme un terme indépendant.

**Formule réelle :**

```
Heap = Mémoire totale
       − Headroom
       − Direct Memory
       − Metaspace
       − Reserved Code Cache
       − (Thread Count × Thread Stack Size)
```

**Valeurs par défaut du calculateur :**

| Paramètre | Défaut |
|-----------|--------|
| Headroom | 0 % |
| Direct Memory | 10M |
| Metaspace | `(5800 × nb de classes) + ~14M` (calculé) |
| Reserved Code Cache | 240M |
| Thread Stack | 1M |
| Thread Count | 250 |

**Conséquence concrète sur 1 Gi :** une fois retranchés le Code Cache (240M), 250 piles × 1M (250M), le Metaspace (~100M) et la Direct Memory (10M), **il ne reste qu'environ ~424 Mo de Heap**. C'est pourquoi un microservice Spring « tient » sur 512 Mi–1 Gi — mais aussi pourquoi augmenter le nombre de threads ou la taille des piles réduit directement le heap disponible. Cette approche prévient les plantages : la JVM adapte automatiquement son espace d'adressage de tas aux contraintes strictes de l'environnement serverless.

### 3.2 CDS — l'optimisation de démarrage de référence

Spring Boot 4 active le **Class Data Sharing (CDS)** lors du build, ce qui réduit le temps de démarrage de **~30 à 60 %** sur une JVM standard, **sans refactoring**.

Avec les Paketo Buildpacks :

```bash
# "Training run" au build : génère et embarque l'archive CDS dans l'image
./mvnw spring-boot:build-image -Dspring-boot.build-image.env.BP_JVM_CDS_ENABLED=true
```

Le buildpack exécute l'application une fois au build, sauvegarde l'archive CDS dans l'image, puis la réutilise au lancement. **Cumulable avec `--cpu-boost`.**

> **AOT Cache (Project Leyden) :** Java 25 et Spring Boot 4 introduisent l'**AOT Cache**, évolution du CDS qui mémorise également le profilage et du code compilé. C'est la trajectoire vers des démarrages encore plus rapides sans passer au natif.

### 3.3 Réglages JVM à manier avec précaution

- **`-XX:TieredStopAtLevel=1`** accélère le démarrage en arrêtant le JIT au niveau C1, **mais désactive C2** et **dégrade le débit en régime permanent**. Sur un service `min-instances ≥ 1` qui vit longtemps, c'est un mauvais arbitrage. Préférer **CDS/AOT/Native** pour le démarrage et **laisser C2 actif** pour le débit.
- **Taille des piles (`-Xss`)** : les piles de threads sont des **réservations d'adressage virtuel engagées paresseusement** — réduire `-Xss` ne « libère » pas de la RAM physique d'un coup, mais diminue ce que le calculateur mémoire réserve (donc augmente le heap disponible). **256k est risqué** avec les piles d'appels profondes de Spring/Hibernate (`StackOverflowError`). Si une réduction est nécessaire, **`-Xss512k`** est un compromis bien plus sûr, à valider sous test de charge.

---

## 4. Compilation Native GraalVM (option recommandée pour le serverless)

Pour un microservice Cloud Run où le cold start et la densité mémoire priment, **GraalVM Native Image** est l'option la plus radicale et la mieux adaptée :

- Démarrage en **dizaines de millisecondes** (vs plusieurs secondes en JVM).
- Empreinte mémoire **~128 Mi** au lieu de 512 Mi–1 Gi.
- Aucun warmup JIT (le code est compilé AOT).

```bash
# Image native via Buildpacks (profil native de Spring Boot)
./mvnw -Pnative spring-boot:build-image
```

**Compromis à connaître :**

- Build plus long et plus gourmand en mémoire.
- Débit de pointe potentiellement inférieur à une JVM bien chauffée (pas de C2 adaptatif).
- La réflexion et le proxying dynamique nécessitent des *hints* — largement gérés par Spring AOT, mais à valider pour les bibliothèques tierces.

> **Règle de décision :** trafic en pics/irrégulier, scale-to-zero, coût serré → **Native**. Trafic soutenu et stable, besoin de débit maximal → **JVM + CDS/AOT + `--min-instances`**.

### 4.1 Bonus Java 25 : compact object headers

JDK 25 stabilise les **compact object headers** (`-XX:+UseCompactObjectHeaders`), réduisant l'empreinte mémoire des objets de **~10 à 20 %** sur des charges riches en petits objets — pertinent pour densifier sur Cloud Run. À mesurer (§6) avant de l'inscrire en production.

---

## 5. Expérience développeur (DevEx) via Google Cloud Code

La boucle de rétroaction serverless classique (`Code → Build Image → Push Registry → Deploy → Logs`) est lente comparée à un cycle d'exécution local. **Cloud Code** (extension IntelliJ IDEA / VS Code) réduit drastiquement cette friction. Sous le capot, il orchestre avec **Skaffold**.

### 5.1 Émulateur Cloud Run local (usage principal)

Cloud Code intègre un **émulateur Cloud Run local** : l'application tourne dans un conteneur local configuré comme Cloud Run (CPU, mémoire, variables d'environnement, connexions Cloud SQL). En **watch mode**, chaque sauvegarde déclenche :

1. la détection des modifications de classes Java ou de configuration Spring ;
2. un build incrémental via le Buildpack local (sans ré-empaqueter les dépendances immuables) ;
3. un redéploiement instantané dans l'émulateur ;
4. la redirection des flux de logs applicatifs vers la console de l'IDE.

C'est le mode itératif le plus rapide.

### 5.2 Débogage

Deux modes, à ne pas confondre :

1. **Debug local (émulateur)** — le plus courant : l'IDE attache le débogueur Java au conteneur tournant **en local** dans l'émulateur. Points d'arrêt, inspection du heap, analyse du cycle d'injection des Beans Spring — le tout en local.
2. **Debug distant (service déployé)** — Cloud Code peut déboguer un service déjà déployé sur Cloud Run en **réécrivant l'entrypoint** et en injectant un débogueur via un **init-container** piloté par Skaffold (`skaffold debug`). L'écoute Java standard utilise **JDWP** :

   ```
   -agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005
   ```

> Les instances **Cloud Run managées n'exposent ni SSH ni `kubectl port-forward`** : le débogage distant passe par le mécanisme Skaffold ci-dessus, avec des limites (instance dédiée au debug, latence supérieure au local). Pour l'itération quotidienne, **privilégier l'émulateur local**.

---

## 6. Industrialisation du pipeline de livraison

### Méthode A — Build managé via Cloud Build

Déléguer le build à **Google Cloud Build** garantit la traçabilité et supprime les écarts liés aux machines de développement :

```bash
gcloud run deploy enterprise-spring-service \
  --source . \
  --memory 1Gi --cpu 1 --cpu-boost \
  --allow-unauthenticated
```

`--source .` déclenche un build côté Google (Buildpacks par défaut pour un projet Maven/Spring Boot), pousse vers **Artifact Registry**, puis déploie.

### Méthode B — Image construite en amont (CI)

```bash
# 1. Build de l'image (CDS activé) dans la CI
./mvnw spring-boot:build-image \
  -Dspring-boot.build-image.imageName=REGION-docker.pkg.dev/PROJECT/REPO/app:TAG \
  -Dspring-boot.build-image.env.BP_JVM_CDS_ENABLED=true

# 2. Déploiement de l'image versionnée
gcloud run deploy enterprise-spring-service \
  --image REGION-docker.pkg.dev/PROJECT/REPO/app:TAG \
  --memory 1Gi --cpu 1 --cpu-boost
```

### Synthèse des leviers d'exécution

| Levier | Effet | Recommandation |
|--------|-------|----------------|
| `--cpu-boost` | Cold start ~50 % plus rapide (Spring) | **À activer** |
| `BP_JVM_CDS_ENABLED=true` | Démarrage -30 à -60 % | **À activer** |
| Native GraalVM | Cold start < 100 ms, ~128 Mi | À évaluer selon le profil de trafic |
| `-Xss512k` | Plus de heap disponible | Optionnel, après test de charge |
| `-XX:TieredStopAtLevel=1` | Démarrage + rapide, **débit dégradé** | À éviter sur service durable |

---

## 7. Observabilité et stratégie FinOps

Conformément au pilier d'observabilité de Google Cloud, la performance d'un service **se mesure** par télémétrie passive, elle ne se présume pas.

### 7.1 Télémétrie « sidecarless » (gVisor)

Cloud Run s'exécute dans un bac à sable **gVisor** (virtualisation légère au niveau noyau). La plateforme collecte les métriques d'utilisation **sans agent intrusif** dans le conteneur applicatif — donc sans surconsommation.

### 7.2 Cycle de rightsizing (Métrique → Configuration)

1. **Observation** : déploiement initial prudent à **1 Gi**. Exécuter scénarios nominaux et stress-tests.
2. **Audit** : console **Cloud Monitoring** → *Cloud Run > Services > Métriques*. Analyser le **p99** de `container/memory/used` (et `container/cpu/utilizations`).
3. **Rightsizing** : si le pic stable p99 ≤ **~300 MiB**, descendre à **512 Mi** dans le descripteur YAML ou via `gcloud`. Le calculateur mémoire des Buildpacks **recalculera le heap proportionnellement** à la prochaine révision — économie immédiate sans dégradation, à condition de **re-vérifier le p99 après bascule**.

> 💡 **FinOps avancé :** comparer le coût de trois profils sur charge réelle —
> (a) **JVM + min-instances=1** (latence nulle, coût d'instance permanent) ;
> (b) **JVM + CDS + cpu-boost, scale-to-zero** (coût bas, cold start résiduel) ;
> (c) **Native GraalVM, scale-to-zero** (coût le plus bas + cold start quasi nul, au prix d'un build plus complexe).
> Le bon choix dépend du **profil de trafic**, pas d'une règle universelle.

---

## 8. Synthèse — Recommandations prioritaires

1. **Activer `--cpu-boost`** — gratuit, par défaut, ~50 % de cold start en moins sur Spring.
2. **Activer le CDS** au build (`BP_JVM_CDS_ENABLED=true`) — -30 à -60 % de démarrage, sans refactoring.
3. **Laisser C2 actif** (ne pas figer `TieredStopAtLevel=1`) sur un service durable ; ne pas descendre les piles à 256k.
4. **Mesurer avant de dimensionner** (p99 de `container/memory/used`), puis rightsizer vers 512 Mi si justifié.
5. **Évaluer GraalVM Native** pour les charges en pics / scale-to-zero (cold start < 100 ms, ~128 Mi).
6. **Itérer avec l'émulateur Cloud Code local** ; réserver le debug distant Skaffold aux cas ponctuels.
7. **Tirer parti de Java 25 / Spring Boot 4** : AOT Cache (Leyden), compact object headers, Spring AOT.

---

## Sources

- [Faster cold starts with startup CPU Boost — Google Cloud Blog](https://cloud.google.com/blog/products/serverless/announcing-startup-cpu-boost-for-cloud-run--cloud-functions)
- [Configure CPU limits for services — Cloud Run docs](https://docs.cloud.google.com/run/docs/configuring/services/cpu)
- [gcloud run deploy — référence SDK](https://docs.cloud.google.com/sdk/gcloud/reference/run/deploy)
- [Class Data Sharing — Spring Boot docs](https://docs.spring.io/spring-boot/how-to/class-data-sharing.html)
- [Spring Boot CDS support and Project Leyden anticipation — spring.io](https://spring.io/blog/2024/08/29/spring-boot-cds-support-and-project-leyden-anticipation/)
- [Java Buildpack Reference — Paketo](https://paketo.io/docs/reference/java-reference/)
- [java-buildpack-memory-calculator — Cloud Foundry (GitHub)](https://github.com/cloudfoundry/java-buildpack-memory-calculator)
- [Develop / Debug a Cloud Run service locally — Cloud Code docs](https://cloud.google.com/code/docs/vscode/develop-service)
- [Debug a Cloud Run service in Cloud Code for VS Code](https://cloud.google.com/code/docs/vscode/debug-service)
- [How to Optimize Cloud Run Cold Start Latency for Java/Spring Boot](https://oneuptime.com/blog/post/2026-02-17-how-to-optimize-cloud-run-cold-start-latency-for-java-and-spring-boot-applications/view)
