# Traducteur Oral NH4 — Application Android

Application Android native (Kotlin + Jetpack Compose) dédiée au module de traduction orale en face-à-face, connectée à votre serveur NH4 / FreeLLMAPI.

## Fonctionnalités
- Connexion sécurisée par compte utilisateur NH4 (`/llm/api/auth/login`, token Bearer mémorisé et chiffré sur le téléphone).
- Affichage **partagé tête-bêche** pour discuter face à face (moitié supérieure pivotée à 180° pour l'interlocuteur, moitié inférieure pour vous).
- Modèle IA par défaut : **Haiku 4.5 en streaming** (avec choix d'autres modèles et mode haute précision).
- Lecture vocale **Android instantanée (0 ms)** par défaut + voix serveur (`/llm/api/tts`) en option, avec **Écouter / Pause / Reprendre / Répéter / Stop / Vitesse**.
- Micro natif Android (`SpeechRecognizer`) sans blocage HTTP + repli audio serveur (`/llm/api/translator/stt`).

## Générer l'APK directement sur GitHub (sans Android Studio)
1. Créez un nouveau dépôt GitHub (privé ou public) et envoyez le contenu de ce dossier dedans.
2. Ouvrez l'onglet **Actions** sur GitHub : le workflow `Build Android APK` démarre automatiquement (ou cliquez sur **Run workflow**).
3. Une fois terminé (~2 minutes), téléchargez l'artefact **`TraducteurNH4-debug.apk`**, dézippez-le et installez le fichier `.apk` sur votre smartphone Android.
