# L Transfert

Transfert de fichiers entre Android, Android TV et Windows.

- `android/`, `android-tv/` : applications (build.sh)
- `windows/` : application et installateur
- `netlify/` : envoi à distance chiffré (https://calm-gaufre-28fc0c.netlify.app)

Les installateurs sont dans les Releases.

## Téléchargement (Releases)
| Fichier | Pour |
|---|---|
| L-Transfert.apk | Téléphone Android 8 et plus |
| L-Transfert-TV.apk | Android TV |
| L-Transfert-Installateur.exe | Windows (installation) |
| L-Transfert-portable.exe | Windows (sans installation) |

## Utilisation
Ouvrir l'application sur les deux appareils, sur le même Wi-Fi, toucher un appareil, choisir les fichiers, puis accepter sur l'autre.

## Limites
Sur le réseau local, les transferts ne sont **pas chiffrés** : à utiliser sur un réseau de confiance. L'envoi à distance est chiffré de bout en bout. Version non signée pour Windows (avertissement SmartScreen possible).
