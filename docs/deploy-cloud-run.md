# Déployer Okoumé sur Cloud Run

Déploiement **JVM + CDS** (pas de natif), avec un récit *dogfooding* : la démo tient sur **512 Mi**
en appliquant **sa propre recommandation**.

> Avec les **250 threads par défaut** du buildpack, 512 Mi donne un **heap négatif** et le
> conteneur **refuse de démarrer** — le piège exact qu'Okoumé diagnostique. En budgétant
> **50 threads** (`BPL_JVM_THREAD_COUNT=50`), le heap repasse à ~135 MiB. Okoumé déployé sur la
> moitié de la RAM, par sa propre logique.

---

## 1. Prérequis

### Outils locaux
- **Docker Desktop** lancé (Paketo Buildpacks build via Docker).
- **gcloud CLI** : `gcloud auth login`.
- **Application Default Credentials** : `gcloud auth application-default login` (une fois — ouvre le navigateur).
- **docker-credential-gcr** dans le `PATH` (helper officiel pour pousser vers Artifact Registry) :
  ```powershell
  gcloud components install docker-credential-gcr
  docker-credential-gcr configure-docker --registries=europe-west1-docker.pkg.dev
  ```

### Côté GCP (une fois)
Même projet que MboloPay, service différent. APIs + dépôt d'images :
```powershell
gcloud config set project <PROJECT_ID>
gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com
gcloud artifacts repositories create okoume `
  --repository-format=docker --location=europe-west1 `
  --description="Images Okoumé"
```

### Côté git (le script « complet » en a besoin)
Le dépôt Okoumé n'est pas encore poussé. Avant le 1er déploiement :
```powershell
git branch -m master main                 # renomme la branche
git remote add origin https://github.com/bangaromaric/okoume.git
git add -A
git commit -m "feat(okoume): starter de right-sizing JVM/FinOps Cloud Run"
git push -u origin main
```

### Variables d'environnement
Voir `deploy/.env.example`. En PowerShell :
```powershell
$env:GCP_OKOUME_PROJECT_ID   = "<PROJECT_ID>"   # idem MboloPay
$env:GCP_OKOUME_REGION       = "europe-west1"
$env:GCP_OKOUME_REPOSITORY   = "okoume"
$env:GCP_OKOUME_IMAGE_NAME   = "okoume"
$env:GCP_OKOUME_SERVICE_NAME = "okoume"
```

---

## 2. Déploiement (script complet)

```powershell
# Profil optimisé Okoumé (défaut) : 512Mi + 50 threads + cpu-boost
.\deploy\cloudRunDeploy.ps1

# Profil sûr (aucun réglage de threads) :
.\deploy\cloudRunDeploy.ps1 -Memory 1Gi -ThreadCount 0
```

Le script : checks prérequis → bump version → commit/tag/push → `install` → `build-image --publish`
(JVM, CDS) → `gcloud run deploy` (512 Mi, `--cpu-boost`, threads=50).

Le déploiement passe `--set-env-vars "^@^BPL_JVM_THREAD_COUNT=50@SERVER_TOMCAT_THREADS_MAX=50"`.
Le délimiteur `^@^` évite que la virgule casse le parsing (cf. whitepaper §2.2).

---

## 3. Vérification

```powershell
# URL renvoyée par le script, puis :
curl https://<URL>/hello
curl https://<URL>/actuator/rightsizing
```

`/actuator/rightsizing` doit renvoyer le JSON `measured` / `estimated` / `assumptions` /
`confidence`. Le service **tourne sur 512 Mi** → preuve que la reco d'Okoumé fonctionne.
Dans les logs Cloud Run, la ligne `Calculated JVM Memory Configuration` doit montrer
`Thread Count: 50` et un `-Xmx` positif.

---

## 4. Itérer dans Cloud Code (la vidéo)

`skaffold.yaml` + `service.yaml` sont à la racine ; Cloud Code (IntelliJ) les détecte.

1. Ouvre le projet dans **IntelliJ** avec le plugin **Cloud Code**.
2. **Run on Cloud Run Emulator** → build buildpacks local + exécution dans l'émulateur,
   **watch mode** à chaque sauvegarde.
3. **Deploy to Cloud Run** → déploiement via `service.yaml` (mémoire/cpu-boost/threads inclus).

> Renseigne `deploy.cloudrun.projectid` / `region` dans `skaffold.yaml` (ou laisse Cloud Code
> te les demander) et la région dans `service.yaml`.

---

## 5. Notes

- **Accès** : `--allow-unauthenticated` (démo publique ; l'endpoint n'expose rien de sensible).
  Pour durcir : retire le flag et appelle avec un jeton d'identité.
- **CDS** : activé via `BP_JVM_CDS_ENABLED=true` (image démo + skaffold) — démarrage plus rapide,
  sans refactoring.
- **Coût** : à faible trafic en scale-to-zero, la facture est dominée par le CPU, pas la RAM
  (voir `/actuator/rightsizing`). Le jalon 5 (Observe) lira le p99 réel depuis Cloud Monitoring.
