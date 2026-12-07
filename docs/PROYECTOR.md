# Instalar y configurar el launcher en el proyector

## 1. Conseguir el APK

- **Desde GitHub** (recomendado): pestaña *Actions* → último *Build APK* → artefacto
  `projector-launcher-apk` → descomprimir → `app-release.apk`.
- **Compilándolo**: `./gradlew assembleRelease` (JDK 17 y Android SDK) →
  `app/build/outputs/apk/release/app-release.apk`.

Todas las versiones van firmadas con la misma clave (`keystore/launcher.keystore`), así que una versión
nueva se instala encima de la anterior sin perder favoritos ni ajustes.

## 2. Instalarlo

**Con una memoria USB** (sin ordenador): copia el APK a la memoria, conéctala al proyector y ábrelo con el
explorador de archivos del proyector. Android pedirá permitir "instalar apps desconocidas" para ese
explorador.

**Con adb** (más cómodo para actualizar): activa *Opciones de desarrollador* (Ajustes → Acerca de → pulsa
7 veces *Compilación*) y *Depuración por red/USB*. Luego, desde el portátil:

```sh
adb connect IP_DEL_PROYECTOR:5555      # si es por Wi-Fi
adb install -r app-release.apk
```

## 3. Hacerlo el launcher predeterminado

Al pulsar **Inicio** en el mando, Android suele preguntar qué launcher usar: elige *Projector Launcher* →
*Siempre*. Si no pregunta:

```sh
# Android 10 o más nuevo
adb shell cmd package set-home-activity com.marcoh03.projectorlauncher/.MainActivity
```

Si el proyector usa **Google TV** o un launcher del fabricante que se impone siempre, se puede desactivar
(se reactiva con `enable` en vez de `disable-user`; no borra nada):

```sh
adb shell pm list packages | grep -i -E "launcher|home|tvlauncher"   # buscar el launcher de fábrica
adb shell pm disable-user --user 0 NOMBRE.DEL.PAQUETE
```

> No desactives el launcher de fábrica hasta haber comprobado que este funciona bien y que tienes adb a mano.

## 4. Permisos

- **Archivos de la memoria USB**: la primera vez que abras *USB*, el launcher pide "Acceso a todos los
  archivos". Si el proyector no tiene esa pantalla de permisos (algunos Android TV no la traen):
  ```sh
  adb shell appops set com.marcoh03.projectorlauncher MANAGE_EXTERNAL_STORAGE allow
  ```
- **Instalar APKs desde la memoria USB con el launcher**: Ajustes → Apps → Acceso especial → Instalar apps
  desconocidas → Projector Launcher.

## 5. Play Store

El acceso **Play Store** abre la tienda de Google si está instalada. Muchos proyectores económicos traen
Android "AOSP" sin servicios de Google: en ese caso el launcher abre otra tienda si la encuentra
(Aptoide TV, Aurora Store, Uptodown TV). Instalar la Play Store en un dispositivo que no la trae depende
del modelo (y a veces no es posible sin certificación de Google); la información del proyector que tengo
pendiente (punto 7) me dirá qué opción tiene el tuyo.

## 6. Duplicar la pantalla del iPhone

Un iPhone duplica con **AirPlay**, que Android no recibe por sí mismo. Hace falta una app receptora:

- **AirScreen** (gratis en la Play Store para Android TV): recibe AirPlay (iPhone/iPad/Mac), Google Cast y
  Miracast. El launcher la detecta, y si no está, la pantalla *Duplicar* tiene un botón para instalarla.
- Muchos proyectores traen su propio receptor (EShare, LeLink/HappyCast, "Screen Mirroring"); el launcher
  los detecta por nombre, o puedes elegirlo a mano.

En el iPhone: misma Wi-Fi → Centro de control → *Duplicar pantalla* → el nombre del proyector.
Limitaciones: hay ~0,3–1 s de retraso (bien para fotos y vídeos, no para juegos), y Netflix, Disney+, etc.
bloquean la duplicación por DRM: para esas, mejor su app en el proyector.

## 7. Lo que necesito del PDF del proyector

El launcher está hecho para funcionar en cualquier Android TV/AOSP desde Android 7, pero algunas partes
dependen del modelo. Con estos datos lo ajusto:

| Dato | Para qué |
|---|---|
| Marca, modelo, chip (Allwinner H713, Amlogic…) y versión de Android | Probar las APIs adecuadas; elegir decodificadores |
| ¿Es Android TV / Google TV certificado o AOSP? ¿Trae Play Store? | Play Store y launcher predeterminado (§3, §5) |
| Cómo cambia hoy a HDMI: ¿app "Fuente/Source/Input"? ¿botón en el mando? | Si el sistema no publica las entradas HDMI, abrir la app correcta directamente (nombre de paquete) |
| Lista de apps del sistema (`adb shell pm list packages -f`) | Detectar la app de fuentes, la de ajustes (trapecio/enfoque) y el receptor de duplicado |
| Salida de `adb shell dumpsys tv_input` | Ver si las entradas HDMI se pueden mostrar dentro del launcher |
| Resolución nativa y si el mando es infrarrojo o Bluetooth (¿tiene micrófono?) | Tamaños de la interfaz y atajos de teclas |

Muchos de estos datos los muestra el propio launcher en **Ajustes → Información del proyector**.
