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

### Q3.1: Pourquoi utiliser orderId comme clé de message ? Pensez à un CREATED suivi d'un CANCELLED pour la même commande.
La commande est enregistrée et publie un événement (`CREATED` ou `CANCELLED`) sur le topic `order-events`. `inventory-service` et `notification-service` lisent ce topic chacun de leur côté, sans s'attendre en direct.

### Q3.2: Le même record est recopié dans trois services. Pourquoi ne pas en faire une bibliothèque partagée ?
La clé du message est l'`orderId`. Comme ça, tous les événements d'une même commande vont sur la même partition et restent dans le bon ordre.

### Q3.3: L'événement contient les lignes de la commande. Que devrait faire inventory-service s'il nerecevait que l'orderId ? Qu'est-ce que cela changerait au couplage ?
Les messages passent en JSON via Jackson (avec les dates bien gérées en ISO-8601).

### Q3.4:Pourquoi ne pas appeler kafka.send directement dans place ? Décrivez le scénario qui poserait problème.
* `CREATED` : baisse le stock si c'est bon.
* `CANCELLED` : remet le stock.
* Stock trop bas (ex. produit `8` x `5`) : la commande passe quand même (`201`), le stock ne bouge pas (`2`) et `inventory-service` affiche un warning.

### Q3.5: Si Kafka est arrêté au moment du commit, la commande existe mais l'événement est perdu. Quel patron de conception corrige ce défaut ? Décrivez-le en deux phrases (on ne l'implémente pas).
`notification-service` écoute `order-events` et affiche/envoie l'e-mail quand une commande arrive.

### Q3.6: inventory-service et notification-service lisent le même topic. Pourquoi reçoivent-ils chacun tous les messages ? Que se passerait-il avec le même groupId ?
Chaque message a un `eventId`. Si on renvoie le même message dans Kafka UI, il est ignoré et le stock ne bouge pas une deuxième fois.

### Q3.7: Comparez avec la partie 1 : order-service a-t-il besoin qu'inventory-service soit allumé pour accepter une commande ?
Si `notification-service` est coupé et qu'on passe 3 commandes, les messages restent dans Kafka. Dès qu'il redémarre, il reprend à son offset et traite les 3 commandes en retard.

### Q3.8: Pourquoi --force-with-lease plutôt que --force ?
On a dû mettre `@PathVariable("...")` (et avoir `-parameters`) car sinon Spring ne retrouvait pas les noms des paramètres au runtime.