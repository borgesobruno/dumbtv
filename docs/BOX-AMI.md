# Installer dumbtv home sur la Mi Box d'un ami, et la garder à jour

Pour une Xiaomi Mi Box S / Mi Box 4 (Android TV 9). Deux choses : le launcher se met
à jour seul depuis les releases GitHub de ce dépôt, et Tailscale permet de dépanner la
box à distance avec adb, comme à la maison.

## 1. Préparer la box (chez toi, sur ton Wi-Fi)

1. Sur la box : Paramètres › Préférences de l'appareil › À propos › appuie 7 fois sur
   **Build**. Puis Préférences de l'appareil › Options pour les développeurs › active
   **Débogage USB**.
2. Note l'adresse IP de la box (Paramètres › Réseau et Internet › ton Wi-Fi).
3. Depuis le Mac :

```bash
adb connect IP_DE_LA_BOX:5555
```

   Accepte la demande « Autoriser le débogage ? » sur la TV, en cochant « Toujours
   autoriser depuis cet ordinateur ».

## 2. Installer le launcher

```bash
curl -fLO https://github.com/borgesobruno/dumbtv/releases/latest/download/dumbtv-home.apk
adb -s IP_DE_LA_BOX:5555 install -r dumbtv-home.apk
adb -s IP_DE_LA_BOX:5555 shell appops set tv.dumbtv.home REQUEST_INSTALL_PACKAGES allow
adb -s IP_DE_LA_BOX:5555 shell settings put global alarm_manager_constants min_futurity=0
adb -s IP_DE_LA_BOX:5555 shell settings put secure enabled_accessibility_services tv.dumbtv.home/tv.dumbtv.home.Guard
adb -s IP_DE_LA_BOX:5555 shell settings put secure accessibility_enabled 1
```

La troisième ligne autorise les mises à jour. Les trois suivantes donnent le bouton
Home à dumbtv : l'accueil Google reste installé et activé, dumbtv le remplace dès
qu'il s'ouvre (sans délai grâce à `min_futurity=0`).

**Pour rendre le bouton Home à Google**, sans ordinateur : dans dumbtv, Options ›
**Home button opens** › « The TV's own home screen ». Pour revenir, même réglage sur
« dumbtv home ». Options › « Open the TV's own home screen » ouvre l'accueil Google une
fois, sans changer le réglage.

En option, les suggestions TMDB (une clé gratuite sur themoviedb.org) :

```bash
adb -s IP_DE_LA_BOX:5555 shell "echo 'tmdb.key=LA_CLE' >> /sdcard/Android/data/tv.dumbtv.home/files/home.conf"
```

La même clé fait apparaître l'icône **Que regarder** (un clap, à côté du +) : un catalogue
de films et séries avec filtres et bandes-annonces. Sans clé, l'icône reste cachée.

## 3. Tailscale, pour la dépanner à distance

1. Installe **Tailscale** sur la box (Play Store) et sur ton Mac (tailscale.com).
2. Connecte les deux au **même compte Tailscale** (le tien). Sur la TV, Tailscale
   affiche un code ou un QR code à valider depuis ton téléphone.
3. Dans l'app Tailscale du Mac, note l'adresse de la box (100.x.y.z).
4. Une fois la box chez ton ami, depuis n'importe où :

```bash
adb connect 100.X.Y.Z:5555
```

Tout marche ensuite comme chez toi : `adb install -r`, captures d'écran, réglages.
Ton ami doit être d'accord : ça te donne un accès complet à sa box. La box doit être
allumée et sur Internet.

Si `adb connect` ne répond plus après un redémarrage de la box, le débogage réseau a pu
se couper : il faudra un passage chez lui (ou qu'il réactive le Débogage USB).

## 4. Publier une mise à jour

1. Dans `launcher/version.env`, augmente `VERSION`, `VERSION_CODE` et `VERSION_NAME`
   (le code doit toujours monter).
2. Puis :

```bash
./launcher/build.sh && ./launcher/publish.sh
```

La box vérifie une fois par jour en revenant à l'accueil, télécharge la nouvelle
version et affiche l'écran d'installation d'Android : ton ami appuie sur **Installer**.
Il peut aussi forcer la vérification dans Options › Check for updates.

**Garde `launcher/release.keystore`** (et son mot de passe) en lieu sûr : Android
n'accepte une mise à jour que signée avec la même clé. Sans elle, il faudrait
désinstaller puis réinstaller, et ton ami perdrait ses réglages.
