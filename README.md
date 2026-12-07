# Projector TV Launcher

Un launcher sencillo y fácil de usar con el mando para mi proyector Android.

![Pantalla de inicio](docs/screenshots/home.png)

## Qué hace

- **Home Cinema**: abre mi servicio de streaming del portátil ([Streaming_app](https://github.com/MarcoH03/Streaming_app))
  y muestra en el inicio la fila **Seguir viendo**, que se reproduce con el reproductor del proyector.
  Encuentra el servidor solo en la Wi-Fi. Detalles y lo que falta del lado de Home Cinema:
  **[docs/HOME_CINEMA_INTEGRATION.md](docs/HOME_CINEMA_INTEGRATION.md)**.
- **HDMI**: lista las entradas del proyector (con su estado: con señal / sin cable) y las muestra a pantalla
  completa; **Atrás** vuelve al launcher. Con HDMI-CEC el mando también controla el aparato conectado.
  Si el proyector no publica sus entradas, abre su app de fuentes (detectada o elegida a mano).
  Opcional: cambiar a HDMI al enchufar un aparato.
- **USB**: explorador de memorias USB con reproductor propio (MKV, MP4, AVI…; subtítulos `.srt/.ass/.vtt`
  al lado del vídeo, elección de audio y subtítulos, continúa donde lo dejaste, pasa al siguiente vídeo de la
  carpeta), visor de fotos y "abrir con otra app" (VLC, Kodi). Se abre solo al conectar una memoria.
- **Play Store**: abre la tienda (o Aptoide TV / Aurora / Uptodown si no hay Play Store).
- **Duplicar pantalla**: encuentra el receptor AirPlay/Miracast instalado (AirScreen, EShare…) y explica cómo
  conectar el iPhone; si no hay ninguno, ofrece instalar AirScreen.
- **Apps**: todas las apps instaladas; mantener OK para añadir a Inicio, ordenar, ver información o desinstalar.
- **Ajustes**: Wi-Fi, Bluetooth, pantalla, sonido…, la app de trapecio/enfoque del fabricante, y
  **Información del proyector** (modelo, chip, Android, formatos de vídeo y audio que decodifica).

Todo en español, con letras grandes, colores por sección y un marco blanco bien visible en lo seleccionado.

| | |
|---|---|
| ![HDMI](docs/screenshots/inputs.png) | ![Duplicar](docs/screenshots/mirroring.png) |
| ![Ajustes](docs/screenshots/settings.png) | ![Home Cinema](docs/screenshots/cinema-setup.png) |

## Instalar

Ver **[docs/PROYECTOR.md](docs/PROYECTOR.md)**: descargar el APK de *Actions*, instalarlo (USB o adb),
hacerlo el launcher predeterminado, permisos, Play Store y duplicar el iPhone.

## Desarrollo

Kotlin + Jetpack Compose for TV, Media3 (ExoPlayer) para el vídeo. Android 7 (API 24) o más nuevo.

```sh
./gradlew assembleRelease        # APK en app/build/outputs/apk/release/
./gradlew testDebugUnitTest      # pruebas + capturas de las pantallas en docs/screenshots/
HC_TEST_SERVER=http://localhost:8484 ./gradlew testDebugUnitTest --tests '*CinemaServerTest*'
                                 # prueba contra un servidor Home Cinema de verdad
```

```
MainActivity.kt / LauncherState.kt   pantalla de inicio (HOME), navegación entre pantallas, estado
home/            inicio, todas las apps, opciones de una app
inputs/          entradas HDMI (TvInputManager) y pantalla HDMI a pantalla completa (TvView)
files/           memorias USB, carpetas, visor de fotos
player/          reproductor (USB y Home Cinema), formatos que decodifica el proyector, subtítulos
cinema/          API de Home Cinema, búsqueda del servidor en la red, web con puntero y puente JS
mirroring/       receptores AirPlay / Miracast
settings/        ajustes e información del proyector
```
