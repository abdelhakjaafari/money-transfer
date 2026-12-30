# Service de transfert d'argent

[English version](README.en.md)

Un backend où les utilisateurs s'envoient de l'argent (fictif). Il répond à quatre questions que tout système de paiement doit résoudre :

| Question | Réponse dans ce projet |
|---|---|
| Et si l'utilisateur clique deux fois sur « Envoyer » ? | Chaque transfert porte une clé `Idempotency-Key`. Une demande répétée renvoie le premier transfert et ne déplace rien. |
| Et si deux transferts utilisent le même solde au même moment ? | Les deux comptes sont verrouillés dans PostgreSQL, toujours dans le même ordre : le solde reste juste et les transferts ne se bloquent pas entre eux. |
| Et si Kafka est en panne ? | Le message est enregistré dans la même transaction que l'argent (patron outbox), puis envoyé au retour de Kafka. |
| Et si un message arrive deux fois ? | Une contrainte d'unicité rend la deuxième copie sans effet. |

## Fonctionnement

```
Angular ──> Spring Boot ──> PostgreSQL : soldes, journal, outbox   (une seule transaction)
                                              │
                                    publication de l'outbox
                                              │
                                            Kafka ──> notifications
```

Redis compte les connexions échouées et bloque les essais répétés de mots de passe. Chaque changement de solde est aussi écrit dans un journal : la somme des lignes d'un compte est toujours égale à son solde.

**Technologies :** Java 21, Spring Boot 4, Spring Security (JWT), PostgreSQL, Flyway, Apache Kafka, Redis, Angular, JUnit 5, Testcontainers.

## Lancer le projet

Il faut Java 21, Node.js 22 et Docker.

```bash
docker compose up -d
export JWT_SECRET=$(openssl rand -hex 32)
export ADMIN_EMAIL=admin@example.com ADMIN_PASSWORD=choisissez-un-mot-de-passe
./mvnw spring-boot:run
```

Dans un deuxième terminal :

```bash
cd frontend
npm install
npm start
```

Ouvrez http://localhost:4200, créez un utilisateur et ouvrez un compte. Seul l'administrateur peut ajouter de l'argent : connectez-vous en administrateur dans une autre fenêtre et faites un dépôt avec le numéro du compte.

## API

| Requête | Rôle |
|---|---|
| `POST /api/auth/register`, `POST /api/auth/login` | Créer un utilisateur, obtenir un jeton |
| `POST /api/accounts`, `GET /api/accounts` | Ouvrir un compte, lister ses comptes |
| `GET /api/accounts/{id}/entries` | Les 50 derniers mouvements d'un compte |
| `POST /api/transfers` | Envoyer de l'argent (en-tête `Idempotency-Key` obligatoire) |
| `GET /api/notifications` | Messages créés à partir de Kafka |
| `POST /api/admin/accounts/{id}/deposits` | Ajouter de l'argent (administrateur seulement) |

## Tests

```bash
./mvnw test
```

Les tests appellent l'application en HTTP avec de vrais PostgreSQL, Kafka et Redis, démarrés par Testcontainers. Ils couvrent dix demandes identiques simultanées, vingt transferts en concurrence sur le même solde, des transferts en sens opposés, une panne de Kafka et un message répété.

## Limites

- Une seule devise par transfert : il n'y a pas de change.
- Les dépôts n'ont pas de clé d'idempotence.
- Un message impossible à traiter est signalé dans les logs après plusieurs essais, il n'est pas conservé.
