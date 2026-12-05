# Jangalma — Backend

Backend de la plateforme Jangalma (UADB, Bambey) : sept services Spring Boot 4 qui exposent une API REST
derrière une passerelle unique. Ce dépôt contient les services, les tests automatisés, les Dockerfiles
et les workflows GitHub Actions.

## Sommaire
1. [Architecture](#1-architecture)
2. [Prérequis](#2-prérequis)
3. [Démarrage depuis zéro (développement)](#3-démarrage-depuis-zéro-développement)
4. [Tests](#4-tests)
5. [Docker](#5-docker)
6. [Intégration continue (CI) et images](#6-intégration-continue-ci-et-images)
7. [Scénarios vérifiés](#7-scénarios-vérifiés)

## 1. Architecture

| Service | Port | Rôle |
|---|---|---|
| `eureka-server` | 8761 | Annuaire des services (découverte) |
| `api-gateway` | 8080 | Point d'entrée unique, vérifie le jeton JWT |
| `identity-service` | 8081 | Comptes, connexion, rôles, candidatures tuteur |
| `academic-service` | 8082 | UFR, filières, niveaux, matières (cours) |
| `matching-service` | 8083 | Tuteurs, disponibilités, séances, avis |
| `resource-service` | 8084 | Dépôt, validation et téléchargement des PDF, signalements |
| `notification-service` | 8085 | Notifications dans l'application |

Données : une base MySQL par service (`identity_db`, `academic_db`, `matching_db`, `resource_db`,
`notification_db`), et MinIO (stockage S3) pour les fichiers des ressources.

Le projet est un projet Maven multi-modules : le `pom.xml` à la racine déclare les 7 modules.

## 2. Prérequis
- **Java 21** (`java -version`)
- **Maven 3.9+**
- **Docker** et Docker Compose (MySQL et MinIO tournent dans des conteneurs)
- **Python 3** (uniquement pour les tests de bout en bout)

## 3. Démarrage depuis zéro (développement)

### 3.1 Cloner et configurer
```bash
git clone https://github.com/Seydina-Ibrahima-DIENG/jangalma-backend.git
cd jangalma-backend
cp .env.example .env
```
Ouvre `.env` et renseigne au minimum :
- `JWT_SECRET` : une chaîne aléatoire d'au moins 64 caractères (`openssl rand -base64 48`) ;
- `INTERNAL_API_KEY` : une autre chaîne aléatoire ;
- `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` (8 caractères minimum) : le compte administrateur créé au premier démarrage ;
- les mots de passe MySQL et MinIO.

Le fichier `.env` ne doit **jamais** être versionné (il est exclu par `.gitignore`).

### 3.2 Lancer l'infrastructure (MySQL et MinIO)
```bash
set -a; . ./.env; set +a          # charge les variables dans le shell
docker compose up -d mysql minio
```
Attends que MySQL soit prêt (`docker compose ps` affiche `healthy`), puis crée les bases :
```bash
docker compose exec mysql /docker-entrypoint-initdb.d/01-app-databases.sh
```

> Port 9000 : MinIO utilise le port 9000 sur la machine. Si un autre projet l'occupe déjà,
> change le port publié dans `docker-compose.yml` et la valeur `MINIO_ENDPOINT` du `.env`.

### 3.3 Compiler
```bash
mvn -B clean install -DskipTests
```

### 3.4 Lancer les services, dans cet ordre
Chaque service tourne dans son propre terminal (ou en arrière-plan). L'ordre compte : l'annuaire
Eureka d'abord, puis les services, puis la gateway.

```bash
java -jar eureka-server/target/eureka-server-1.0.0-SNAPSHOT.jar
java -jar identity-service/target/identity-service-1.0.0-SNAPSHOT.jar
java -jar academic-service/target/academic-service-1.0.0-SNAPSHOT.jar
java -jar matching-service/target/matching-service-1.0.0-SNAPSHOT.jar
java -jar resource-service/target/resource-service-1.0.0-SNAPSHOT.jar
java -jar notification-service/target/notification-service-1.0.0-SNAPSHOT.jar
java -jar api-gateway/target/api-gateway-1.0.0-SNAPSHOT.jar
```

Vérification : `curl http://localhost:8080/actuator/health` doit répondre `{"status":"UP"}`.
Les services doivent aussi apparaître sur `http://localhost:8761`.

Ensuite, lance le front (dépôt `jangalma-react`) : `npm run dev`, puis ouvre `http://localhost:5173`.

## 4. Tests

### 4.1 Tests unitaires et d'intégration (Maven)
```bash
mvn -B verify
```
Compile les 7 modules et lance tous les tests. C'est exactement la commande lancée par la CI.

### 4.2 Tests de bout en bout des cas d'usage
Le script `tests/cas_usage.py` exécute 48 scénarios contre la gateway : inscription, dépôt et validation
de PDF, candidature tuteur, disponibilités, réservation, avis, administration des comptes et de la structure.
Il crée des données de test uniques à chaque exécution.
```bash
python3 tests/cas_usage.py
```
Résultat attendu : `48/48 cas validés`. Le détail est écrit dans `tests/resultats.json`.
Prérequis : la stack est démarrée (section 3), et le conteneur MySQL s'appelle `uadb-mysql`.

## 5. Docker

Un seul Dockerfile sert aux sept services. On choisit le service avec `--build-arg SERVICE=...` :
```bash
docker build --build-arg SERVICE=identity-service -t jangalma-identity-service .
```
Le contexte de build est la racine du projet, pour que Maven voie le `pom.xml` parent.
Le fichier `docker-compose.yml` construit tous les services de cette manière.

## 6. Intégration continue (CI) et images

Deux workflows GitHub Actions (dossier `.github/workflows/`) :

- **`backend.yml`** — CI : à chaque push sur `main` et à chaque pull request, installe Java 21 et lance
  `mvn -B verify`. Un test qui échoue fait échouer la CI.
- **`images.yml`** — CD (livraison) : à chaque push sur `main`, construit les images des 7 services en
  parallèle (matrice) et les publie sur GitHub Container Registry :
  `ghcr.io/seydina-ibrahima-dieng/jangalma-<service>:latest`.

Les images n'ont besoin d'aucun secret autre que le jeton fourni par GitHub.

## 7. Scénarios vérifiés
Les 48 scénarios de `tests/cas_usage.py` couvrent :
- **Étudiant** : création de compte (domaine @uadb.edu.sn), dépôt de PDF, téléchargement, consultation des
  tuteurs et de leurs disponibilités, avis, réservation d'un créneau proposé, demande pour devenir tuteur.
- **Tuteur** : inscription directe avec validation par l'administration, disponibilités, acceptation ou refus
  des demandes, séances terminées.
- **Administrateur** : création, modification, suspension et suppression de comptes, validation des
  candidatures tuteur, validation ou rejet des PDF, gestion de la structure pédagogique.
