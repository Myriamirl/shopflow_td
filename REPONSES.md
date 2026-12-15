# REPONSES AUX QUESTIONS DU TD - ShopFlow

### Q0.1 — Pourquoi interdit-on de pousser directement sur main ? Donnez deux raisons, dont une qui concerne le travail en binôme.
Pour la traçabilité du code : passer par une branche et une Pull Request impose un historique par fonctionnalité/étape comme on a pu le faire dans l'autre travaux de groupe. Et on est obligé de faire une vérification des changements du code pour éviter d'introduire des modifications de code cassées directement sur la branche de référence.

Travail en binôme : cela empêche d'écraser ou de faire entrer en conflit sans contrôle le travail de l'autre membre du binôme avant de fusionner sur main 


### Q0.2 — La collection Bruno est faite de fichiers texte rangés dans le dépôt. Qu'est-ce que cela change pour la relecture d'une Pull Request ?
Le relecteur peut voir exactement quelles requêtes ont été ajoutées ou modifiées et les exécuter localement après avoir récupéré la branche.

## Constater le problème
1. Arrêtez catalog-service (Ctrl+C dans son terminal).
2. Envoyez la requête Bruno de commande valide plusieurs fois. Notez le code HTTP et le temps de réponse affiché par Bruno.
temps de reponse : 10ms - 503 Service Unavailable  
{
  "detail": "Le catalogue est momentanément indisponible, réessayez plus tard",
  "status": 503,
  "title": "Catalogue indisponible",
  "type": "https://shopflow.example/problems/catalog-unavailable"
}

## PARTIE 1 — Resilience4j

### Q1.1 — Ici la connexion est refusée tout de suite, donc la réponse est rapide. Imaginez maintenant que le catalogue soit allumé mais très lent. Que se passe-t-il pour chaque commande, compte tenu du read-timeout de 2 secondes ? Et si 200 clients commandent en même temps ?
Pour chaque commande, le thread d'order-service attend jusqu'à 2 secondes  avant qu'un délai d'expiration ne se déclenche, ce qui rend chaque création de commande lente.
Si 200 clients commandent en même temps, jusqu'à 200 requêtes peuvent rester bloquées en attente sur le catalogue en même temps.

### Q1.2 — Expliquez avec vos mots l'image du disjoncteur électrique : que protège-t-il, et quand se réarme-t-il ?
C'est un peu comme un disjoncteur electrique : quand il y a trop de courant ou un court-circuit, il coupe tout pour protéger l'installation et éviter qu'un problème n'abîme le reste. Là, c'est pareil : si le catalogue tombe en panne ou rame trop, le circuit breaker coupe les appels pour éviter de fatiguer order-service et de faire planter le reste.

### Q1.3 — Pourquoi placer le circuit breaker sur `CatalogGateway` plutôt que sur `OrderService.place` ?
Parce que `CatalogGateway` sert uniquement à appeler le service catalogue, alors que `OrderService.place` s'occupe de créer la commande.

### Q1.4 — Pourquoi un appel interne direct (`this.getActiveProduct(...)`) ne déclenche-t-il pas `@CircuitBreaker` ni `@Retry` ?
Pour faire fonctionner `@CircuitBreaker` et `@Retry`, Spring crée un intermédiaireautour de la classe. Si une méthode appelle une autre méthode de la même classe avec `this.`, elle passe en direct sans traverser cet intermédiaire, donc Resilience4j n'est pas déclenché.

### Q1.5 — Un produit inconnu (404 / 422) doit-il compter comme un échec du circuit breaker ? Comment l'éviter ?
Non : le serveur catalogue fonctionne bien, c'est juste le client qui a demandé un mauvais numéro de produit. Si on le comptait comme un échec, le circuit se couperait pour tout le monde sans raison. Pour éviter ça, on ajoute `InvalidOrderException` dans `ignore-exceptions` dans le fichier `application.yml`.

### Q1.6 — Pourquoi est-il sûr de retenter un `GET` vers le catalogue, alors qu'un `POST` de paiement demanderait une précaution supplémentaire ?
Un `GET` ne fait que lire des informations. En revanche, un `POST` de paiement sert à débiter de l'argent : si la réponse met trop de temps à revenir mais que le paiement a quand même été validé, retenter automatiquement risquerait de faire payer le client deux fois.

### Q1.7 — Combien d'appels partent réellement vers `catalog-service` lors d'une panne, avant puis après l'ouverture du circuit ?
- **Avant l'ouverture du circuit (`CLOSED`) :** jusqu'à **3 appels** par commande (1 essai normal + 2 retries grâce à `max-attempts: 3`).
- **Après l'ouverture du circuit (`OPEN`) :** **0 appel** vers le catalogue, le circuit bloque tout de suite et renvoie directement l'erreur `503`.

### Q1.8 — Si un problème est détecté pendant la relecture de la Pull Request, faut-il fermer la PR et en ouvrir une nouvelle ?
Non, il ne faut pas la fermer. On corrige simplement le code sur son ordinateur (sur la même branche `feature/1-resilience`), puis on refait `git commit` et `git push` : la Pull Request sur GitHub se met à jour toute seule.

## PARTIE 2 — Config Server et Eureka

### Q2.1 : Que change le mot optional: dans l'import ? Quel risque prend-on en le laissant ?
optional: veut dire que le Config Server n'est pas obligatoire au démarrage. Si on le laisse, un service peut démarrer sans sa vraie config (ou avec des valeurs par défaut) et on risque de ne pas voir tout de suite que le Config Server est mal branché ou injoignable.

### Q2.2 : Changez le niveau de log de Feign dans config-repo/order-service.yml puis redémarrez orderservice sans le recompiler. Qu'est-ce que cela démontre ?
Quand on redémarre order-service, il va relire le fichier order-service.yml sur le Config Server et prend en compte le nouveau niveau de log. Ça montre que la configuration est séparée du code et qu'on n'a pas besoin de recompiler le service quand on change un réglage.

### Q2.3 : L'attribut url a disparu. Qui transforme maintenant le nom catalog-service en adresse, et à quel moment ? 
C'est Eureka (avec le load balancer côté client / Feign) qui regarde les instances enregistrées sous le nom catalog-service et trouve leur adresse au moment où l'appel part, au lieu d'avoir une URL écrite en dur.

### Q2.4 : Lancez une seconde instance du catalogue avec ./gradlew bootRun --args="--server.port=8091". Passez six commandes. Que montrent les logs des deux instances ?
Les deux instances apparaissent bien dans Eureka et les 6 commandes se répartissent entre les deux : on voit des logs des deux côtés au lieu que tout passe sur un seul port.

### Q2.5 : Que signifie le préfixe lb:// ?
lb:// veut dire load balancer : la Gateway utilise Eureka et le load balancer pour trouver le service et répartir les requêtes entre ses instances disponibles.

### Q2.6 : Citez trois responsabilités qu'on a intérêt à placer dans la Gateway plutôt que dans chaque service.
Trois choses utiles dans la Gateway : avoir une seule entrée pour les clients, gérer des règles communes comme la sécurité/authentification, et centraliser le routage ou la limitation de requêtes sans le refaire dans chaque service.

### Q2.7 : Cette Pull Request touche beaucoup de fichiers. Aurait-il été préférable de faire trois Pull Requests ? Donnez un avantage et un inconvénient.
Faire trois PR permet de relire chaque brique séparément et d'annuler plus facilement si un truc casse, mais ça fait plus de PR à gérer et à fusionner dans l'ordre.

## PARTIE 3 — Kafka

### Q3.1 — Pourquoi utiliser orderId comme clé de message ? Pensez à un CREATED suivi d'un CANCELLED pour la même commande.
La clé du message est l'`orderId`. Comme ça, tous les événements qui concernent la même commande (`CREATED` puis `CANCELLED`) arrivent sur la même partition et restent dans le bon ordre de traitement.

### Q3.2 — Le même record est recopié dans trois services. Pourquoi ne pas en faire une bibliothèque partagée ?
Recopier un petit record évite de créer un couplage entre les services via une dépendance partagée : chaque service garde son propre contrat d'événement et peut évoluer plus facilement sans obliger les autres à mettre à jour une bibliothèque commune.

### Q3.3 — L'événement contient les lignes de la commande. Que devrait faire inventory-service s'il ne recevait que l'orderId ? Qu'est-ce que cela changerait au couplage ?
S'il ne recevait que l'`orderId`, `inventory-service` devrait rappeler `order-service` (par exemple en HTTP/REST ou Feign) pour récupérer le détail des lignes de commande. Cela créerait un couplage synchrone en plus : si `order-service` est lent ou indisponible, le traitement du stock en dépendrait aussi

### Q3.4 — Pourquoi ne pas appeler kafka.send directement dans place ? Décrivez le scénario qui poserait problème.
Si on appelle `kafka.send(...)` directement dans `place`, le message peut partir vers Kafka alors que la commande n'est pas encore validée en base ou qu'une erreur survient ensuite (et la transaction échoue). `inventory-service` ou `notification-service` réagirait alors à une commande qui n'existe pas ou a été annulée faute de commit. Avec `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`, l'envoi ne part qu'une fois la transaction validée

### Q3.5 — Si Kafka est arrêté au moment du commit, la commande existe mais l'événement est perdu. Quel patron de conception corrige ce défaut ? Décrivez-le en deux phrases (on ne l'implémente pas).
C'est le patron **Transactional Outbox** (*Outbox pattern*). On enregistre l'événement dans une table `outbox` en base de données dans la même transaction que la commande. Un processus dédié lit ensuite cette table et publie les messages vers Kafka en garantissant qu'aucun événement validé en base ne soit perdu.

### Q3.6 — inventory-service et notification-service lisent le même topic. Pourquoi reçoivent-ils chacun tous les messages ? Que se passerait-il avec le même groupId ?
Chaque service a son propre `groupId` (`inventory` et `notification`), donc Kafka suit l'avancement (l'offset) de chaque groupe séparément et chacun reçoit tous les messages du topic `order-events`. S'ils avaient le même `groupId`, Kafka répartirait les messages entre eux (un message lu par l'un ne serait pas lu par l'autre).

### Q3.7 — Comparez avec la partie 1 : order-service a-t-il besoin qu'inventory-service soit allumé pour accepter une commande ?
Non, `order-service` n'a pas besoin qu'`inventory-service` soit allumé pour accepter une commande (`201`). Les messages restent dans Kafka et `inventory-service` les traitera dès qu'il sera disponible.

### Q3.8 — Pourquoi --force-with-lease plutôt que --force ?
`--force-with-lease` vérifie que la branche distante n'a pas reçu de nouveaux commits (par exemple poussés par ton binôme) avant d'écraser l'historique, contrairement à `--force` qui écrase sans vérifier et risque de faire perdre le travail de l'autre.

## PARTIE 4 — Docker et MySQL

### Q4.1 — Pourquoi deux étapes ? Comparez la taille des deux images avec `docker images`.
On fait deux étapes pour ne pas garder tout l'attirail de compilation (le JDK complet, le code source et le cache Gradle) dans l'image finale. La première étape compile l'application et produit `app.jar`, puis la deuxième étape repart d'une image plus légère (`eclipse-temurin:25-jre-alpine`) avec juste le JAR pour exécuter le service. Avec `docker images`, l'image finale est donc bien plus légère que l'image de build qui embarque le JDK complet.

### Q4.2 — Pourquoi ne pas simplement copier dans l'image le JAR compilé sur votre machine ?
Si on copie un JAR déjà compilé sur sa machine, le résultat dépend de l'environnement local et on risque d'oublier de recompiler après une modification. Faire la compilation dans Docker permet d'avoir un build reproductible sur n'importe quelle machine propre.

### Q4.3 — Chaque service a son utilisateur MySQL, qui n'a de droits que sur sa propre base. Qu'est-ce que cela empêche ? Pourquoi est-ce important dans une architecture microservices ?
Cela empêche un service (par exemple `order-service`) de lire ou modifier les tables d'un autre service (comme `catalog_db`). En microservices, c'est important pour garder chaque service indépendant et éviter qu'un bug ou une mauvaise requête n'abîme les données d'un autre service.

### Q4.4 — On a mis les quatre bases sur un seul serveur MySQL. Donnez un avantage de ce choix pour le TP, et un risque si on gardait ce choix en production.
- **Avantage pour le TP :** c'est plus simple à lancer avec Docker Compose et ça consomme moins de mémoire et de ressources sur la machine.
- **Risque en production :** si ce serveur MySQL tombe ou ralentit, toutes les bases et tous les services qui en dépendent sont touchés en même temps (point de défaillance unique et ressources partagées).

### Q4.5 — À la partie 2, l'import du Config Server est `optional:`. Que se passerait-il dans Docker si un service démarrait avant le Config Server ? Et s'il démarrait avant MySQL ? Pourquoi la condition `service_healthy` règle-t-elle les deux problèmes ?
Si un service démarre avant le Config Server avec `optional:`, il peut démarrer sans sa configuration distante (ou avec des valeurs par défaut) et mal fonctionner. S'il démarre avant MySQL, la connexion à la base va échouer tant que MySQL n'est pas prêt. `service_healthy` attend que le `healthcheck` confirme que le Config Server et MySQL sont vraiment prêts à répondre avant de lancer les services qui en dépendent.

### Q4.6 — Pourquoi `--scale` échoue-t-il si le service a un `container_name` ou publie un port ?
Avec `container_name`, Docker ne peut pas créer plusieurs conteneurs avec le même nom. Et avec un port publié (`ports`), deux conteneurs sur la même machine ne peuvent pas écouter en même temps sur le même port externe.

### Q4.7 — Quelle différence entre `docker compose down` et `docker compose down -v` pour vos données ? Pourquoi les bases H2 n'avaient-elles pas ce problème... ni cet avantage ?
`docker compose down` garde le volume `mysql-data`, donc les données restent au prochain démarrage. `docker compose down -v` supprime aussi les volumes, ce qui efface les données MySQL et relance `init.sql` au prochain démarrage. Avec H2 en mémoire, il n'y avait ni ce risque de perdre un volume ni cet avantage de garder ses données entre deux arrêts.

## PARTIE 5 — Bilan et synthèse

### Q5.1 — Dessinez la plateforme finale : les huit projets, Kafka, MySQL et ses quatre bases, et une flèche par communication. Distinguez les flèches synchrones et asynchrones.

```
Client / Bruno
   │  (HTTP synchrone)
   ▼
[Gateway :8080] ──(HTTP / découverte)──► [Discovery :8761]
   │                                         ▲
   │  (HTTP synchrone vers services)          │  (enregistrement / découverte)
   ▼                                         │
[order-service] ──(HTTP synchrone Feign)──► [catalog-service] ──(JDBC synchrone)──► MySQL [catalog_db]
   │   │                                         ▲
   │   ├──(JDBC synchrone)──► MySQL [order_db]   │ (config)
   │   │                                         │
   │   └──(Kafka asynchrone : order-events) ─────┴──► [Config Server :8888] ◄──(lecture)── config-repo/
   │         │                                         ▲
   │         ├──► [inventory-service] ──(JDBC synchrone)──► MySQL [inventory_db]
   │         └──► [notification-service]
   │
[payment-service] ──(JDBC synchrone)──► MySQL [payment_db]
```

### Q5.2 — Le catalogue est toujours appelé en synchrone. Proposez un moyen de supprimer ce dernier couplage, et dites ce qu'on y perd.
Pour supprimer cet appel synchrone, order-service pourrait garder une copie locale minimale des produits (un cache ou une table miroir mise à jour de façon asynchrone via des événements du catalogue, par exemple ProductCreated / ProductUpdated), ou valider les infos produit de manière asynchrone/différée.
On y perd la fraîcheur immédiate de la donnée au moment exact de la commande (risque de lire un prix ou un statut produit légèrement périmé) et on ajoute de la complexité (synchronisation du cache/projection et gestion des écarts éventuels).

### Q5.3 — Parmi les quatre parties, laquelle a le plus amélioré la disponibilité de ShopFlow ? Justifiez avec un test Bruno que vous avez fait.
La Partie 1 (Resilience4j) (combinée à l'asynchrone Kafka de la Partie 3) a joué un rôle clé sur la disponibilité : quand catalog-service est arrêté (docker compose stop catalog-service) et qu'on envoie plusieurs commandes valides dans Bruno, le circuit breaker passe à OPEN et renvoie rapidement un 503 sans saturer order-service ni bloquer les appels (comme GET /api/v1/orders/{{orderId}} qui continue de fonctionner). 
De plus, grâce à Kafka, créer une commande reste possible même si inventory-service ou notification-service sont arrêtés temporairement, le traitement se faisant dès leur redémarrage.
