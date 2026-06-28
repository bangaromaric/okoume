<#
.SYNOPSIS
  Build + déploie Okoumé (démo) sur Cloud Run en mode JVM + CDS (PAS de natif).

.DESCRIPTION
  Workflow : sync git -> bump version -> commit/tag/push -> build JVM (CDS) via Paketo
  Buildpacks -> push direct sur Artifact Registry -> déploiement Cloud Run.

  DOGFOODING : la démo est déployée sur 512Mi en appliquant SA PROPRE recommandation
  (BPL_JVM_THREAD_COUNT=50 + server.tomcat.threads.max=50). Avec les 250 threads par
  défaut du buildpack, 512Mi donnerait un heap NÉGATIF et le conteneur refuserait de
  démarrer — le piège exact qu'Okoumé diagnostique. Avec 50 threads, heap ~135 MiB, OK.

  Prérequis :
    - Docker Desktop lancé (Paketo Buildpacks utilise Docker).
    - gcloud CLI authentifié (`gcloud auth login`).
    - Application Default Credentials (`gcloud auth application-default login`).
    - `docker-credential-gcr` installé et dans le PATH (push vers Artifact Registry).
    - Dépôt git établi : branche $BRANCH (def. main) + remote origin (voir docs/deploy-cloud-run.md).
    - Variables d'environnement :
        GCP_OKOUME_PROJECT_ID    (ex: votre-projet-gcp ; identique à MboloPay)
        GCP_OKOUME_REGION        (ex: europe-west1)
        GCP_OKOUME_REPOSITORY    (ex: okoume)
        GCP_OKOUME_IMAGE_NAME    (ex: okoume)
        GCP_OKOUME_SERVICE_NAME  (ex: okoume)

.PARAMETER Memory
  Palier mémoire Cloud Run. Défaut "512Mi" (profil optimisé Okoumé). "1Gi" = profil sûr
  sans réglage de threads.

.PARAMETER ThreadCount
  Threads budgétés par le memory-calculator ET max Tomcat. Défaut 50 (cohérent avec 512Mi).
  Mettre 0 pour laisser les défauts (250) — à n'utiliser qu'avec --Memory 1Gi.

.AUTHOR
  BANGA Romaric
#>

param(
    [string]$Memory = "512Mi",
    [int]$ThreadCount = 50,
    [string]$Branch = "main"
)

$ErrorActionPreference = "Stop"

# ============================================================
# 1. Lecture + validation des variables d'environnement
# ============================================================
$PROJECT_ID   = $env:GCP_OKOUME_PROJECT_ID
$REGION       = $env:GCP_OKOUME_REGION
$REPOSITORY   = $env:GCP_OKOUME_REPOSITORY
$IMAGE_NAME   = $env:GCP_OKOUME_IMAGE_NAME
$SERVICE_NAME = $env:GCP_OKOUME_SERVICE_NAME

$requiredVars = @(
    "GCP_OKOUME_PROJECT_ID",
    "GCP_OKOUME_REGION",
    "GCP_OKOUME_REPOSITORY",
    "GCP_OKOUME_IMAGE_NAME",
    "GCP_OKOUME_SERVICE_NAME"
)
foreach ($var in $requiredVars) {
    if (-not (Get-Item "env:$var" -ErrorAction SilentlyContinue)) {
        Write-Host "ERREUR : la variable d'environnement $var est manquante." -ForegroundColor Red
        Write-Host "Voir deploy/.env.example et docs/deploy-cloud-run.md." -ForegroundColor Red
        exit 1
    }
}

try {
    # ============================================================
    # 2. Pré-requis : Docker + gcloud auth + ADC + docker-credential-gcr
    # ============================================================
    Write-Host "***** 1. Vérification de Docker Desktop... *****" -ForegroundColor Yellow
    docker info 2>$null | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Docker Desktop n'est pas lancé. Paketo Buildpacks nécessite Docker."
    }

    Write-Host "***** 2. Vérification de l'authentification gcloud... *****" -ForegroundColor Yellow
    $gcloudUser = gcloud config get-value account 2>$null
    if (-not $gcloudUser) { throw "gcloud non authentifié. Lance 'gcloud auth login'." }
    Write-Host "Compte gcloud actif : $gcloudUser"

    Write-Host "***** 2bis. Vérification des ADC... *****" -ForegroundColor Yellow
    $adcPath = "$env:APPDATA\gcloud\application_default_credentials.json"
    if (-not (Test-Path $adcPath)) {
        throw "ADC non configurées. Lance 'gcloud auth application-default login' (une fois)."
    }
    $adcToken = gcloud auth application-default print-access-token 2>$null
    if ([string]::IsNullOrWhiteSpace($adcToken)) {
        throw "ADC présentes mais token impossible (périmées ?). Relance 'gcloud auth application-default login'."
    }
    Write-Host "ADC OK : $adcPath"

    Write-Host "***** 2ter. Vérification de docker-credential-gcr... *****" -ForegroundColor Yellow
    $helper = Get-Command docker-credential-gcr -ErrorAction SilentlyContinue
    if (-not $helper) {
        throw "docker-credential-gcr introuvable dans le PATH. Voir docs/deploy-cloud-run.md."
    }
    Write-Host "Helper trouvé : $($helper.Source)"

    # ============================================================
    # 3. Synchronisation avec la branche
    # ============================================================
    Write-Host "***** 3. Checkout $Branch + pull origin... *****" -ForegroundColor Yellow
    git checkout $Branch
    if ($LASTEXITCODE -ne 0) { throw "Échec du git checkout $Branch (la branche existe-t-elle ?)" }
    git pull origin $Branch
    if ($LASTEXITCODE -ne 0) { throw "Échec du git pull origin $Branch (remote 'origin' configuré ?)" }

    # ============================================================
    # 4. Bump de version Maven (multi-module)
    # ============================================================
    Write-Host "***** 4. Bump de version Maven... *****" -ForegroundColor Yellow
    ./mvnw -q versions:set -DnextSnapshot -DprocessAllModules=true -DgenerateBackupPoms=false
    if ($LASTEXITCODE -ne 0) { throw "Échec du versions:set" }

    $pom = [xml](Get-Content "./pom.xml")
    $RAW_VERSION = $pom.project.version
    $VERSION = $RAW_VERSION -replace "-SNAPSHOT", ""
    Write-Host "Nouvelle version Maven : $RAW_VERSION" -ForegroundColor Green
    Write-Host "Tag Docker (sans SNAPSHOT) : $VERSION" -ForegroundColor Green

    # ============================================================
    # 5. Commit + push de la nouvelle version
    # ============================================================
    Write-Host "***** 5. Commit + push de la version... *****" -ForegroundColor Cyan
    git add -A
    git commit -m "chore(release): bump version $VERSION pour déploiement Cloud Run"
    if ($LASTEXITCODE -ne 0) { throw "Échec du git commit" }
    git push origin $Branch
    if ($LASTEXITCODE -ne 0) { throw "Échec du git push" }

    # ============================================================
    # 6. Création (ou recréation) du tag Git
    # ============================================================
    Write-Host "***** 6. Création du tag Git v$VERSION... *****" -ForegroundColor Magenta
    $TAG = "v$VERSION"
    $tagExists = git tag --list $TAG
    if ($tagExists -ne "") {
        Write-Host "Tag $TAG existe déjà, suppression et recréation..." -ForegroundColor Yellow
        git tag -d $TAG | Out-Null
        git push origin ":refs/tags/$TAG" | Out-Null
    }
    git tag $TAG -m "Release $TAG (JVM + CDS)"
    if ($LASTEXITCODE -ne 0) { throw "Échec du git tag" }
    git push origin $TAG
    if ($LASTEXITCODE -ne 0) { throw "Échec du git push tag" }
    Write-Host "Tag créé et poussé : $TAG" -ForegroundColor Green

    # ============================================================
    # 7. Sélection du projet GCP
    # ============================================================
    Write-Host "***** 7. Sélection du projet GCP... *****" -ForegroundColor Cyan
    gcloud config set project $PROJECT_ID

    # ============================================================
    # 8. Installation des modules + build JVM (CDS) + push Artifact Registry
    # ============================================================
    $IMAGE_URL  = "${REGION}-docker.pkg.dev/${PROJECT_ID}/${REPOSITORY}/${IMAGE_NAME}:${VERSION}"
    $LATEST_URL = "${REGION}-docker.pkg.dev/${PROJECT_ID}/${REPOSITORY}/${IMAGE_NAME}:latest"

    Write-Host "***** 8a. Installation des modules dans le dépôt local... *****" -ForegroundColor Cyan
    # build-image ne sait pas construire le reactor (okoume-core n'a pas de main class) :
    # on installe d'abord, puis on build-image sur la démo seule.
    ./mvnw -q -pl okoume-demo -am install -DskipTests
    if ($LASTEXITCODE -ne 0) { throw "Échec de l'install des modules" }

    Write-Host "***** 8b. Build JVM (CDS) + push vers Artifact Registry... *****" -ForegroundColor Cyan
    ./mvnw -pl okoume-demo spring-boot:build-image -DskipTests `
        "-Dspring-boot.build-image.imageName=$IMAGE_URL" `
        "-Dspring-boot.build-image.publish=true"
    if ($LASTEXITCODE -ne 0) { throw "Échec du build / push vers Artifact Registry" }

    # ============================================================
    # 9. Tag :latest (alias mutable)
    # ============================================================
    Write-Host "***** 9. Push du tag :latest... *****" -ForegroundColor Cyan
    docker tag $IMAGE_URL $LATEST_URL
    docker push $LATEST_URL
    if ($LASTEXITCODE -ne 0) { throw "Échec du push du tag :latest" }

    # ============================================================
    # 10. Déploiement Cloud Run (512Mi, cpu-boost, dogfooding threads)
    # ============================================================
    Write-Host "***** 10. Déploiement sur Cloud Run ($Memory, $ThreadCount threads)... *****" -ForegroundColor Cyan

    $deployArgs = @(
        "run", "deploy", $SERVICE_NAME,
        "--image", $IMAGE_URL,
        "--region", $REGION,
        "--project", $PROJECT_ID,
        "--port", "8080",
        "--memory", $Memory,
        "--cpu", "1",
        "--cpu-boost",
        "--min-instances", "0",
        "--max-instances", "10",
        "--concurrency", "80",
        "--allow-unauthenticated",
        "--quiet"
    )
    # Profil optimisé Okoumé : on budgète peu de threads pour un heap positif sur 512Mi.
    # ^@^ redéfinit le séparateur sur '@' (sinon la virgule casse --set-env-vars).
    if ($ThreadCount -gt 0) {
        $deployArgs += "--set-env-vars"
        $deployArgs += "^@^BPL_JVM_THREAD_COUNT=$ThreadCount@SERVER_TOMCAT_THREADS_MAX=$ThreadCount"
    }

    gcloud @deployArgs
    if ($LASTEXITCODE -ne 0) { throw "Échec du déploiement Cloud Run" }

    $SERVICE_URL = gcloud run services describe $SERVICE_NAME `
        --region $REGION --project $PROJECT_ID --format "value(status.url)"

    Write-Host ""
    Write-Host "********* SUCCÈS : Okoumé déployé *********" -ForegroundColor Green
    Write-Host "URL service      : $SERVICE_URL"                       -ForegroundColor Green
    Write-Host "Diagnostic       : $SERVICE_URL/actuator/rightsizing"  -ForegroundColor Green
    Write-Host "Image versionnée : $IMAGE_URL"                         -ForegroundColor Green
    Write-Host "Profil           : $Memory / $ThreadCount threads / cpu-boost" -ForegroundColor Green
    Write-Host "Tag Git          : $TAG"                               -ForegroundColor Green
}
catch {
    Write-Host ""
    Write-Host "ERREUR CRITIQUE : $_" -ForegroundColor Red
    exit 1
}
