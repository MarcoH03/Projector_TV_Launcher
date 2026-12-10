# Instalar y configurar el launcher en el proyector P1 (H716M)

Esta guía está escrita para **tu** proyector, según el *Developer Brief*:

| | |
|---|---|
| Proyector | "P1" tipo HY300, Allwinner **H716M** (`sun50iw12p1`), GPU Mali-G31 |
| Sistema | **Android 11** (API 30) *Go* (poca RAM: 2 GB, 128 MB por app), solo **32 bits** (`armeabi-v7a`) |
| Firmware | `P1_1.0.13_20241113` (`ro.system.version`). `Build.MODEL` dice "ADT-3" (falso) |
| Pantalla | 1280×720 a 160 dpi → la interfaz se diseña sobre **1280×720 dp** (1 dp = 1 px) |
| Red | adb por Wi-Fi en el puerto **5555, sin autorización**; IP actual `192.168.1.104` (DHCP, puede cambiar) |
| Launchers actuales | Projectivy (`com.spocky.projengmenu`, instalado a mano) y Zeasn (`com.zeasn.launcher`, de fábrica) |

El launcher funciona igual en otros Android TV: cada atajo del P1 comprueba antes que su app existe.

## 1. Conseguir el APK

- **Desde GitHub** (recomendado): pestaña *Actions* → último *Build APK* → artefacto
  `projector-launcher-apk` → descomprimir → `app-release.apk` (~2 MB, sin librerías nativas, vale para 32 bits).
- **Compilándolo tú**: hace falta JDK 17 y Android SDK 35 (`./gradlew assembleRelease`). En el MacBook Pro
  2014 con Big Sur es posible pero lento; es más cómodo bajar el APK que compila GitHub.

Todas las versiones van firmadas con la misma clave (`keystore/launcher.keystore`), así que una versión
nueva se instala encima de la anterior sin perder favoritos ni ajustes.

## 2. Instalarlo con adb (desde el Mac)

Usa el adb antiguo que ya tienes (r33.0.3, el último que funciona en Big Sur):

```sh
cd ~/Downloads/adb-old/platform-tools
./adb connect 192.168.1.104:5555          # la IP del proyector (míralo en Ajustes → Red si cambió)
./adb devices                              # debe salir "192.168.1.104:5555  device"
./adb install -r ~/Downloads/app-release.apk
```

`-r` reinstala encima de la versión anterior. También se puede instalar sin ordenador: copia el APK a una
memoria USB y ábrelo desde el gestor de archivos del proyector.

> Si algún día no aparecen las *Opciones de desarrollador*:
> `./adb shell settings put global development_settings_enabled 1`.

## 3. Hacerlo el launcher predeterminado

Primero ábrelo una vez y comprueba que todo va bien. Luego:

```sh
./adb shell cmd package set-home-activity com.marcoh03.projectorlauncher/.MainActivity
# Para que el botón Inicio no vuelva a Zeasn ni a Projectivy:
./adb shell pm disable-user --user 0 com.zeasn.launcher
./adb shell pm disable-user --user 0 com.spocky.projengmenu      # o desinstálalo: ./adb uninstall com.spocky.projengmenu
```

**Para deshacerlo** (no se borra nada, solo se desactiva):

```sh
./adb shell pm enable com.zeasn.launcher
./adb shell pm enable com.spocky.projengmenu
# Si alguna app del sistema se hubiera quitado para el usuario 0:
./adb shell cmd package install-existing com.zeasn.launcher
```

Como adb por Wi-Fi no pide autorización en este proyector, siempre podrás recuperarlo desde el Mac aunque
el launcher fallara. **No desactives** las apps del fabricante marcadas como necesarias
(`com.yhk.setting`, `com.softwinner.tcorrection`, `com.softwinner.awsource`…): el launcher las usa.

## 4. Qué usa el launcher del P1

El launcher no escribe ninguna propiedad del sistema (`persist.*`) ni necesita adb para funcionar: abre las
apps del fabricante, que son las que cambian el hardware. Muchas no tienen icono de "launcher"; en ese caso
abre su primera pantalla exportada, y si no puede, muestra un aviso.

| Función en el launcher | App del P1 |
|---|---|
| Imagen (estante de Ajustes en Inicio, pantalla Ajustes y botón ⚙ del mando) | `com.yhk.setting` |
| Trapecio (ídem) | `com.softwinner.tcorrection` (guarda sus valores en `persist.display.keystone_*`) |
| Enfoque (ídem, y botón de enfoque del mando) | `com.yhk.autofocus` (puede ser solo un servicio) |
| HDMI → Fuente HDMI / AV (y botón SOURCE) | `com.softwinner.awsource`, visor `com.softwinner.awlivetv` |
| Duplicar → TvCast / Miracast | `com.zeasn.tv.cast`, `com.softwinner.miracastReceiver` |
| USB → Gestor de archivos del proyector | `com.softwinner.TvdFileManager` / `com.aumi.TvdFileManager` |
| Ajustes → Ajustes de Android TV | `com.android.tv.settings` |

Ocultas siempre de la lista de apps: menú de fábrica, herramientas de test (`dragonbox`, `dragonatt`,
`agingdragonbox`, `factestinstaller`, `awlogsettings`…), Zeasn y Projectivy.

Teclas del mando que el launcher entiende: **Inicio** (vuelve arriba, a la primera fila), **Atrás** (en
Inicio no hace nada), **Menú** sobre una app (opciones), y **Ajustes**, **Fuente/Input**, **HDMI 1/2** y
**Enfoque** si el mando las envía como teclas de Android (ver §9).

## 5. Permisos

- **Archivos de la memoria USB**: la primera vez que abras *USB*, el launcher pide "Acceso a todos los
  archivos". Si esa pantalla no existe en el firmware:
  ```sh
  ./adb shell appops set com.marcoh03.projectorlauncher MANAGE_EXTERNAL_STORAGE allow
  ```
- **Instalar APKs desde la memoria USB con el launcher**: al abrir un `.apk`, el launcher lleva a "Permitir
  de esta fuente". Si el firmware no tiene esa pantalla:
  ```sh
  ./adb shell appops set com.marcoh03.projectorlauncher REQUEST_INSTALL_PACKAGES allow
  ```

## 6. Play Store desde Cuba

La Play Store está instalada y el launcher la pone la primera en *Apps*, pero Google bloquea las descargas
desde Cuba, así que puede abrir y no descargar nada. Lo práctico:

- Bajar el APK en el Mac (web del desarrollador, APKMirror…; con VPN si hace falta) y
  `./adb install -r archivo.apk`, o copiarlo a una memoria y abrirlo desde *USB* en el launcher.
- **Importante en este proyector**: elige siempre la variante **armeabi-v7a** (32 bits) y, si existe,
  la versión **para Android TV**. Las variantes solo `arm64-v8a` no se instalan.

## 7. Duplicar la pantalla del iPhone

Un iPhone duplica con **AirPlay**, que Android no recibe por sí mismo:

- **AirScreen** (`com.ionitech.airscreen`): recibe AirPlay (iPhone/iPad/Mac), Google Cast y Miracast.
  Como la Play Store puede no descargar, instálalo por adb (variante armeabi-v7a, para Android TV).
  Cuando está instalado, la pantalla *Duplicar* lo pone el primero.
- **TvCast** (`com.zeasn.tv.cast`), el receptor que trae el P1: el launcher lo muestra. Hay que comprobar
  si el iPhone lo ve en *Duplicar pantalla*; si no, AirScreen.
- **Miracast** (`com.softwinner.miracastReceiver`): para Android y Windows (Win + K), no para iPhone.
- **DLNA** (`com.allwinnertech.platinum.media`): fotos y vídeos enviados desde apps del móvil.

En el iPhone: misma Wi-Fi → Centro de control → *Duplicar pantalla* → el nombre del proyector.
Hay ~0,3–1 s de retraso, y Netflix, Disney+, etc. bloquean la duplicación por DRM.

## 8. Hora

El proyector está en `America/New_York`. Cuba tiene casi siempre la misma hora, pero si quieres la zona
correcta: Ajustes → Sistema → Fecha y hora → Zona horaria → La Habana (el atajo *Fecha y hora* está en el
estante de Ajustes del launcher).

## 9. Cosas a comprobar en el proyector

No las pude verificar sin el aparato; dime qué sale y lo ajusto:

| Comprobar | Comando | Para qué |
|---|---|---|
| Qué pantallas exporta cada app del fabricante | `./adb shell dumpsys package com.yhk.setting \| grep -A3 Activity` (y lo mismo con `com.softwinner.tcorrection`, `com.softwinner.awsource`, `com.yhk.autofocus`, `com.zeasn.tv.cast`) | Abrir la pantalla exacta (trapecio, imagen, fuente) |
| Si el sistema publica las entradas HDMI | `./adb shell dumpsys tv_input` | Ver HDMI dentro del launcher en vez de en `awsource` |
| Qué envían los botones extra del mando (Ajustes, Fuente, Enfoque, Ratón) | `./adb shell getevent -l` y pulsar cada botón | Asignarlos a funciones del launcher |
| Si `com.yhk.autofocus` tiene pantalla | `./adb shell cmd package query-activities -a android.intent.action.MAIN com.yhk.autofocus` | Atajo de enfoque |
| Que el botón Inicio abre este launcher | pulsar Inicio tras el §3 | — |

Muchos datos los muestra el propio launcher en **Ajustes → Información del proyector**.

## 10. Reinicios, temperatura y memoria

El launcher vigila el proyector en segundo plano mientras está encendido, también cuando estás en otra
app o viendo una película en el navegador. Cada 30 segundos (cada 10 s si algo va mal) lee:

| Qué | De dónde | Aviso en pantalla cuando… |
|---|---|---|
| Temperatura del chip | sensores del kernel (`/sys/class/thermal`) y su temperatura de apagado | faltan ≤ 12 °C para el apagado (≤ 5 °C: peligro), o sube rápido cerca del límite |
| Estado térmico de Android y límite de velocidad del procesador | `PowerManager`, `cpufreq` | Android declara calor severo, o el procesador se frena por debajo del 70 % estando caliente |
| Memoria libre | `ActivityManager` y `/proc/meminfo` | quedan < 200 MB o Android ya está cerrando apps (< 120 MB: peligro). También señala una **fuga**: la memoria baja más de 350 MB en media hora |
| Almacenamiento interno | `StatFs` | quedan < 500 MB (< 200 MB: peligro) |

El aviso sale **arriba a la derecha, encima de la película**, sin quitarle el mando, y se va solo. Si el
problema sigue, se repite cada 15 minutos (cada 5 si es peligro), o enseguida si empeora.
Las lecturas se guardan en un archivo que sobrevive al reinicio. Al volver a arrancar, si el apagado
anterior **no** fue normal, el launcher dice la causa más probable:
- con las lecturas de los 10 minutos anteriores (temperatura máxima, memoria mínima, app en pantalla,
  cuánto llevaba encendido);
- con los registros de fallos de Android, si tiene permiso (calor, *kernel panic*, bloqueo del sistema,
  falta de memoria, fallo del decodificador de vídeo).

Todo está en **Ajustes → Estado del proyector** (también en el estante de Ajustes en Inicio: *Estado*),
con los últimos reinicios y un botón para probar el aviso.

**Permisos (una sola vez, desde el Mac).** Este firmware no tiene las pantallas para darlos:

```sh
cd ~/Downloads/adb-old/platform-tools
./adb shell appops set com.marcoh03.projectorlauncher SYSTEM_ALERT_WINDOW allow        # aviso encima de la película
./adb shell pm grant com.marcoh03.projectorlauncher android.permission.READ_LOGS       # causa exacta de los reinicios
./adb shell appops set com.marcoh03.projectorlauncher GET_USAGE_STATS allow            # qué app estaba en pantalla
```

Sin el primero, el aviso es el mensaje pequeño de Android (*toast*). Sin los otros dos, la causa se deduce
solo de las lecturas.

**Lo que no se puede prever.** Un corte o bajón de corriente y un fallo del firmware (por ejemplo del
decodificador de vídeo) ocurren sin aviso. En esos casos el launcher dice después que no había calor ni
falta de memoria, lo que apunta a la alimentación o al firmware. Tampoco puede leer la velocidad del
ventilador: si la temperatura sube mucho, revisa que las rejillas no estén tapadas ni con polvo.

**Para investigar los reinicios mientras ves Dune:**
1. Da los tres permisos de arriba e instala esta versión.
2. Antes de la película, abre *Estado del proyector*. Si la temperatura sale "—", este firmware no deja
   leer los sensores; dímelo y miramos otra fuente.
3. Si se reinicia, al volver a encenderse verás el aviso "El proyector se reinició solo" con la causa. Los
   detalles están en *Estado del proyector → Reinicios inesperados*.
4. Además, justo después del reinicio, desde el Mac (guárdalo y pásamelo):
   ```sh
   ./adb shell getprop sys.boot.reason
   ./adb shell dumpsys dropbox --print SYSTEM_LAST_KMSG > kmsg.txt
   ./adb shell dumpsys dropbox > dropbox.txt
   ./adb shell ls /sys/class/thermal/
   ```

## 11. Enfoque y trapecio automáticos

El launcher **no** enfoca ni corrige el trapecio por sí mismo: moverlo depende del motor de la lente y de
los sensores del proyector, y eso solo lo controlan las apps del fabricante con permisos de sistema. Lo que
hace el launcher es abrirlas desde *Ajustes → Proyector*, desde los accesos *Enfoque* y *Trapecio* del
estante de Ajustes en Inicio, y con el botón de enfoque del mando:

- **Enfoque**: `com.yhk.autofocus`. Si el P1 tiene enfoque automático (motor + sensor de distancia), es esa
  app o servicio la que lo hace. Muchos proyectores lo lanzan solos al encenderse o al moverlos.
- **Trapecio**: `com.softwinner.tcorrection`. El trapecio *automático* de estos proyectores suele usar el
  sensor de inclinación (acelerómetro), y solo corrige el ángulo vertical. *Ajustes → Información del
  proyector → Sensores* dice si el P1 tiene ese sensor.

Si el fabricante permite lanzar el enfoque o el trapecio automático con una orden (un servicio o un aviso
interno), puedo conectarlo al botón *Enfoque* del launcher para que no haga falta abrir su pantalla. Para
saberlo necesito la salida de:

```sh
./adb shell dumpsys package com.yhk.autofocus > autofocus.txt
./adb shell dumpsys package com.softwinner.tcorrection > keystone.txt
./adb shell dumpsys sensorservice | head -40 > sensores.txt
```
