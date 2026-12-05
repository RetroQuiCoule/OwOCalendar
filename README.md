# OwOCalendar

Application Android native (**Kotlin + Jetpack Compose**, API 29–35) qui synchronise un planning **Skello (ICS)** et programme automatiquement tes alertes de boulangerie, conçue pour résister à la veille nocturne (Doze / Samsung One UI).

## Alertes par shift

| Alerte | Délai par défaut | Type |
| --- | --- | --- |
| 🌙 **Coucher** | `10h15` avant le shift | Notification prioritaire |
| ⏰ **Réveil** | `45 min` avant le shift | Alarme plein écran (`AlarmClock`, `USAGE_ALARM`, vibreur, snooze) |
| 🚶 **Départ** | `22 min` avant le shift | Notification prioritaire |

> Tous les délais, le lien ICS et les options (montée progressive du son, snooze, vibreur, synchro) sont modifiables dans les **Réglages**.

## Fonctionnalités

- **Filtrage automatique des repos** : ignore `Repos hebdomadaire`, congés, absences, RTT, jours fériés et événements 00:00→00:00.
- **Fusion des demi-shifts** : regroupe les créneaux séparés par une pause (≤ 3h par défaut) pour ne déclencher les alertes qu'une seule fois sur l'heure de début.
- **Fiabilité nocturne (Doze & Samsung One UI)** :
  - `AlarmManager.setAlarmClock()` pour le réveil (réveille l'appareil depuis le Deep Doze et affiche l'icône d'alarme système).
  - `AlarmManager.setExactAndAllowWhileIdle()` pour les rappels coucher et départ.
  - Assistant au lancement vérifiant `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT` (Android 14/15) et l'exclusion batterie.
  - Réarmement automatique depuis le cache local après redémarrage, mise à jour ou changement d'heure (CET/CEST).
- **Synchro légère** : `WorkManager` périodique avec cache HTTP conditionnel (`ETag` / `If-Modified-Since`).
- **Outils de test intégrés** : déclenchement d'un réveil test à 5 s (écran verrouillé) et de notifications de test depuis les Réglages.

## Installation (APK)

1. Installe `OwOCalendar-v1.0.0.apk` sur ton téléphone Android.
2. Au lancement, valide les **4 autorisations** demandées sur l'écran *Protection anti-veille*.
3. Sur **Samsung One UI**, ouvre *Infos appli → Batterie → Non restreinte* (et ajoute l'app aux *Applis jamais en veille*).
4. Colle ton lien ICS Skello dans **Réglages** si nécessaire, puis teste via **Réveil (5s)** écran verrouillé.

## Build depuis les sources

Prérequis : **JDK 17** et **Android SDK (API 35)**.

```bash
./gradlew testDebugUnitTest assembleRelease
```

L'APK généré se trouve dans `app/build/outputs/apk/release/app-release.apk`.
