# Projector TV Launcher

Un launcher sencillo y elegante, al estilo de **tvOS**, para mi proyector Android **P1 (Allwinner H716M,
Android 11 Go, 1280×720)**. Funciona también en otros Android TV.

![Pantalla de inicio](docs/screenshots/home.png)

## Qué hace

- **Home Cinema**: abre mi servicio de streaming del portátil ([Streaming_app](https://github.com/MarcoH03/Streaming_app))
  y muestra en el inicio la fila **Seguir viendo**, que se reproduce con el reproductor del proyector.
  Encuentra el servidor solo en la Wi-Fi. Detalles y lo que falta del lado de Home Cinema:
  **[docs/HOME_CINEMA_INTEGRATION.md](docs/HOME_CINEMA_INTEGRATION.md)**.
- **Estante superior (Top Shelf)**: como en Apple TV, al seleccionar un icono la parte de arriba muestra su
  contenido: *Seguir viendo* de Home Cinema, accesos a Imagen / Trapecio / Enfoque del proyector, Wi-Fi,
  Bluetooth…, o el fondo de la app seleccionada.
- **Proyector**: Imagen, Trapecio y Enfoque están en el estante de *Ajustes* (▲ desde el icono de Ajustes)
  y en la pantalla de Ajustes; abren las apps del fabricante del P1 (`com.yhk.setting`,
  `com.softwinner.tcorrection`, `com.yhk.autofocus`), también con los botones del mando.
- **HDMI**: lista las entradas del proyector (con su estado: con señal / sin cable) y las muestra a pantalla
  completa; **Atrás** vuelve al launcher. Con HDMI-CEC el mando también controla el aparato conectado.
  Si el proyector no publica sus entradas, abre su app de fuentes (`com.softwinner.awsource` en el P1).
  Opcional: cambiar a HDMI al enchufar un aparato.
- **USB**: explorador de memorias USB con reproductor propio (MKV, MP4, AVI…; subtítulos `.srt/.ass/.vtt`
  al lado del vídeo, elección de audio y subtítulos, continúa donde lo dejaste, pasa al siguiente vídeo de la
  carpeta), visor de fotos, instalar APKs y "abrir con otra app" (VLC, Kodi). Se abre solo al conectar una memoria.
- **Play Store**: la primera de las apps (si no descarga desde Cuba, ver [PROYECTOR.md §6](docs/PROYECTOR.md)).
- **Duplicar pantalla**: AirScreen (AirPlay para el iPhone), TvCast y Miracast del P1, con instrucciones
  para conectar el iPhone, Android o Windows.
- **Estado del proyector**: vigila la temperatura, la memoria y el almacenamiento, y avisa en pantalla
  (encima de la película) antes de que provoquen un apagado. Si el proyector se reinicia solo, al volver
  dice la causa más probable. Ver [PROYECTOR.md §10](docs/PROYECTOR.md).
- **Apps**: debajo de los accesos, en filas de 5, y al final la carpeta *Todas las apps* (sin las de fábrica y
  test); mantener OK o pulsar Menú para añadir a Inicio, ordenar, ver información o desinstalar.
- **Ajustes**: Wi-Fi, Bluetooth, pantalla, sonido…, la app de trapecio/enfoque del fabricante, y
  **Información del proyector** (modelo, chip, Android, formatos de vídeo y audio que decodifica).

Todo en español, con letra Inter (parecida a la San Francisco de Apple) y el aspecto de tvOS: 5 iconos por
fila, estante superior, carpetas, listas que se vuelven blancas y ajustes a dos columnas.
Como la imagen proyectada tiene poco contraste, **lo seleccionado se distingue de varias formas a la vez**:
crece un 16 %, los demás iconos se oscurecen, su borde se ilumina, se balancea suavemente (el efecto
"parallax" de Apple TV) y solo él muestra su nombre debajo. Diseñado para 1280×720 dp con márgenes seguros
de 48/27 dp.

| Seleccionado: Ajustes | Seleccionada: una app |
|---|---|
| ![Ajustes seleccionado](docs/screenshots/home-settings.png) | ![App seleccionada](docs/screenshots/home-app.png) |

| | |
|---|---|
| ![Apps](docs/screenshots/all-apps.png) | ![HDMI](docs/screenshots/inputs.png) |
| ![Duplicar](docs/screenshots/mirroring.png) | ![Ajustes](docs/screenshots/settings.png) |
| ![Home Cinema](docs/screenshots/cinema-setup.png) | ![Estado del proyector](docs/screenshots/health.png) |

## Instalar

Ver **[docs/PROYECTOR.md](docs/PROYECTOR.md)**: descargar el APK de *Actions*, instalarlo con adb desde el
Mac, hacerlo el launcher predeterminado (y cómo volver atrás), permisos, Play Store desde Cuba y duplicar el
iPhone.

## Desarrollo

Kotlin + Jetpack Compose for TV, Media3 (ExoPlayer) para el vídeo. Android 7 (API 24) o más nuevo; sin
código nativo (vale para el `armeabi-v7a` de 32 bits del P1). Las imágenes se guardan en caché en RGB_565
y con límite de tamaño, porque el P1 es *Android Go* (128 MB por app).

```sh
./gradlew assembleRelease        # APK en app/build/outputs/apk/release/
./gradlew testDebugUnitTest -Proborazzi.test.record=true   # pruebas + capturas (1280×720) en docs/screenshots/
HC_TEST_SERVER=http://localhost:8484 ./gradlew testDebugUnitTest --tests '*CinemaServerTest*'
                                 # prueba contra un servidor Home Cinema de verdad
```

```
MainActivity.kt / LauncherState.kt   pantalla de inicio (HOME), navegación entre pantallas, estado
ui/              tema (Inter, colores) y componentes estilo tvOS
device/          apps y propiedades del proyector P1
home/            inicio con Top Shelf, todas las apps, opciones de una app
inputs/          entradas HDMI (TvInputManager) y pantalla HDMI a pantalla completa (TvView)
files/           memorias USB, carpetas, visor de fotos
player/          reproductor (USB y Home Cinema), formatos que decodifica el proyector, subtítulos
cinema/          API de Home Cinema, búsqueda del servidor en la red, web con puntero y puente JS
mirroring/       receptores AirPlay / Miracast
settings/        ajustes e información del proyector
health/          vigilancia de temperatura y memoria, avisos, causa de los reinicios
```

La letra Inter (subconjunto latino) se distribuye con la licencia SIL OFL: `third_party/Inter-OFL.txt`.
