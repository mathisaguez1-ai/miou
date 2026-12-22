# Chat Roux : Saut

Application Android native inspirée du jeu du dinosaure de Chrome. Le chat roux saute par-dessus des buissons et évite les pigeons.

## Fonctionnalités

- Un toucher pour commencer, sauter et rejouer.
- Compteur de distance en mètres en haut à gauche.
- Record sauvegardé localement en haut à droite.
- Difficulté progressive : vitesse, fréquence des obstacles et pigeons augmentent avec la distance.
- Pause automatique lorsque l'application passe en arrière-plan.
- Graphismes dessinés nativement, sans moteur de jeu externe.

## Ouvrir et compiler

Ouvrir la racine du projet dans Android Studio avec JDK 17 et le SDK Android 34, puis lancer l'application. Le wrapper Gradle est inclus.

Pour compiler depuis un terminal :

```bash
./gradlew assembleDebug
```

L'APK de debug est généré dans `app/build/outputs/apk/debug/app-debug.apk`.

Pour vérifier le code :

```bash
./gradlew lintDebug
```
