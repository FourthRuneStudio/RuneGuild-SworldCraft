# SworldCraft — RuneGuild

Minecraft Java **26.3** · NeoForge **26.3.0.102** · **Java 25** · **RunePurse 0.1.1**

## Installation

1. Place `sworldcraft-jobs-0.1.2.jar` et `runepurse-0.1.1.jar` dans le dossier `mods` du client et du serveur. En solo, le dossier `mods` du client suffit.
2. En jeu, saisis `/jobs` pour ouvrir les métiers et le journal quotidien.
3. `/money` affiche le solde RunePurse utilisé par les deux mods.

## Métiers et quêtes

![RuneGuild — Main professions menu](./2.png)

Les six métiers progressent en parallèle. Le serveur compte l’extraction avec un outil adapté, la coupe de troncs, la récolte à maturité, le retrait de potions effectivement brassées, la reproduction et l’élimination de monstres. L’XP et les objectifs sont réservés au mode Survie ou Aventure.

Les paliers des niveaux 5 à 45 débloquent des actions. Le quartz du Nether est disponible au niveau 15 et les débris antiques au niveau 45. Le niveau 50 est le palier de maîtrise. Chaque palier de cinq niveaux crédite automatiquement RunePurse et augmente de cinq points le bonus d’XP du métier. Les valeurs d’XP par action affichées sur les fiches sont les valeurs de base.

![RuneGuild — Miner XP and ore unlocks](./3.png)

Les dix quêtes de la journée proposent des objectifs déjà accessibles au joueur. Les récompenses des quêtes se réclament dans le journal. Ce journal se renouvelle à minuit, heure de Paris. Les niveaux, la progression des quêtes et les récompenses déjà encaissées sont enregistrés dans le monde.

![RuneGuild — Daily quests and RunePurse rewards](./1.png)

## Compiler les sources

Dans le dossier extrait, sous Windows, exécute `.\gradlew.bat build` avec un JDK 25. Sous Linux ou macOS, exécute `./gradlew build`. Le JAR est généré dans `build/libs/`.

Pour un essai depuis les sources avec `runClient` ou `runServer`, place aussi le JAR de RunePurse dans `run/mods/`.

Les valeurs d’équilibrage sont dans `Job.java` et `JobsProgress.java`.
