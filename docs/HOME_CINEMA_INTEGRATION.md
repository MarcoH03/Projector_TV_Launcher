# Integración del launcher con Home Cinema

Este documento es para trabajar en el repositorio **Streaming_app** (Home Cinema). Explica qué hace ya el
launcher del proyector con el servidor tal como está hoy, y qué cambios en Home Cinema hacen falta para que
la experiencia en el proyector sea completa. Están ordenados por prioridad; cada uno es independiente.

> Nada de esto se ha cambiado en Streaming_app. Todo lo que hace el launcher hoy funciona con la versión
> 0.1.0 del servidor sin tocarlo (probado contra el servidor real: ver `CinemaServerTest.kt`).

---

## 0. Resumen

| | Estado hoy (sin cambios en Home Cinema) | Con los cambios de este documento |
|---|---|---|
| Encontrar el servidor | El launcher pregunta a todas las direcciones de la Wi-Fi en el puerto 8484 (`/api/status`), o se escribe la IP a mano | Aparece solo por nombre (mDNS, §4), aunque cambie la IP |
| Seguir viendo en la pantalla de inicio | ✅ Fila "Seguir viendo · Home Cinema" con `/api/library` → `continueWatching`; OK reproduce con el reproductor nativo | Igual |
| Navegar la biblioteca | Web de Home Cinema dentro del launcher (WebView), con **puntero** movido con las flechas: funciona, pero es lento | Navegación con flechas de verdad: el foco salta de póster en póster (§1) |
| Reproducir desde la web | El reproductor web (hls.js en el WebView): sin decodificar MKV, más carga para el Mac | La web pasa el vídeo al **reproductor nativo** del proyector (§2) |
| Reproductor nativo | ✅ Reproduce el archivo tal cual (MKV incluido) si el proyector lo decodifica; si no, pide a `/api/play` un stream HLS; subtítulos, progreso y siguiente episodio | Decide mejor de entrada (10-bit, DTS, bitrate) gracias a más datos en `/api/media` (§3) |

---

## 1. Modo TV en la web app (control remoto) — prioridad alta

**Problema.** La web está hecha para tocar y para ratón. En el proyector solo hay un mando con flechas, OK y
Atrás. Hoy el launcher lo resuelve con un puntero (como un ratón), que sirve pero es incómodo para recorrer
filas de pósters.

**Cómo detectar que se está en el proyector.** El launcher añade a la página un objeto
`window.HomeCinemaTV` (ver §5) y añade `HomeCinemaTV/0.1` al User-Agent.

```js
// web/js/tv.js
export const TV = typeof window.HomeCinemaTV !== 'undefined';
export const tvInfo = TV ? JSON.parse(window.HomeCinemaTV.info()) : null;
if (TV) document.documentElement.classList.add('tv');
```

### 1.1 Navegación espacial con las flechas

Cuando la web llame a `HomeCinemaTV.setNavigation('dpad')`, el launcher quita el puntero y entrega las
flechas a la página como teclas normales (`keydown` con `ArrowUp/Down/Left/Right`, `Enter`).
La web tiene que mover el foco ella misma. Casi todo lo interactivo ya es `<a>` o `<button>`
(enfocable); falta el algoritmo que elige "el siguiente elemento hacia la derecha/abajo…":

```js
// web/js/tv.js (continuación) — navegación espacial mínima
const FOCUSABLE = 'a[href], button:not([disabled]), [tabindex="0"], input, select';

function candidates() {
  return [...document.querySelectorAll(FOCUSABLE)].filter(el => {
    const r = el.getBoundingClientRect();
    return r.width > 0 && r.height > 0 && getComputedStyle(el).visibility !== 'hidden' && !el.closest('[inert]');
  });
}

function move(dir) {
  const from = document.activeElement && document.activeElement !== document.body
    ? document.activeElement.getBoundingClientRect() : { left: 0, top: 0, right: 0, bottom: 0, width: 0, height: 0 };
  const cx = from.left + from.width / 2, cy = from.top + from.height / 2;
  let best = null, bestScore = Infinity;
  for (const el of candidates()) {
    if (el === document.activeElement) continue;
    const r = el.getBoundingClientRect();
    const x = r.left + r.width / 2, y = r.top + r.height / 2;
    const dx = x - cx, dy = y - cy;
    const ok = dir === 'ArrowRight' ? dx > 4 : dir === 'ArrowLeft' ? dx < -4 : dir === 'ArrowDown' ? dy > 4 : dy < -4;
    if (!ok) continue;
    // Distancia en la dirección + penalización por desviarse (mantiene el foco en la misma fila/columna).
    const main = dir === 'ArrowRight' || dir === 'ArrowLeft' ? Math.abs(dx) : Math.abs(dy);
    const side = dir === 'ArrowRight' || dir === 'ArrowLeft' ? Math.abs(dy) : Math.abs(dx);
    const score = main + side * 3;
    if (score < bestScore) { bestScore = score; best = el; }
  }
  if (best) {
    best.focus({ preventScroll: true });
    best.scrollIntoView({ block: 'nearest', inline: 'nearest', behavior: 'smooth' });
  }
}

if (TV) {
  addEventListener('keydown', e => {
    if (!['ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight'].includes(e.key)) return;
    if (e.target.matches?.('input, textarea') && ['ArrowLeft', 'ArrowRight'].includes(e.key)) return;
    if (document.querySelector('.player')) return;      // el reproductor web usa sus propias teclas
    e.preventDefault();
    move(e.key);
  });
  window.HomeCinemaTV.setNavigation('dpad');
}
```

Detalles que mejoran mucho la sensación:

- **Foco inicial**: al cambiar de pantalla (`hashchange`) enfocar el primer elemento útil (el botón *Play*
  del billboard en Home, el primer episodio en una serie).
- **Recordar el foco por fila**: al volver a una fila, enfocar el último póster en el que estabas
  (guardar en `data-` o en un `Map` por fila).
- **Filas horizontales**: `scrollIntoView({ inline: 'nearest' })` ya hace scroll dentro de la fila; quitar
  `scroll-snap` si molesta.

### 1.2 Estilos de foco

Hoy hay `:focus-visible { outline: 2px solid #fff }`. A 3 metros no se ve bien. En modo TV:

```css
.tv :focus-visible { outline: 3px solid #fff; outline-offset: 3px; }
.tv .poster-card:focus-visible, .tv .wide-thumb:focus-visible { transform: scale(1.08); z-index: 2; }
.tv .ep.playable:focus-visible { background: var(--bg2); }
.tv .ep.playable:focus-visible .play-overlay, .tv .wide-card:focus-within .play-overlay { opacity: 1; }
.tv .row-arrow, .tv .tabbar { display: none; }          /* solo sirven con ratón / en el móvil */
```

Todo lo que hoy aparece solo con `:hover` (overlays de play, flechas de las filas) debe aparecer también con
`:focus-visible` o `:focus-within`.

### 1.3 Tamaño de pantalla

En el **P1** (1280×720 a 160 dpi) el WebView mide **1280×720 px CSS a 1×** (`devicePixelRatio` = 1).
En otros proyectores puede ser 960×540 (1080p a 2×). La web ya entra en el diseño "de escritorio"
(> 740 px). Revisar que:

- el texto mínimo sea ~18 px (se lee desde el sofá, y a 1× no hay nitidez extra);
- se deje un margen seguro de ~48 px a los lados y ~27 px arriba y abajo (el proyector puede recortar bordes);
- el billboard no ocupe toda la altura (en 720 px de alto la primera fila debería verse sin bajar);
- la barra superior tenga *Buscar* y *Ajustes* enfocables (hoy son `.wide-only`, se ven a partir de 960 px).

### 1.3.1 Poca memoria (Android Go, 32 bits)

El P1 tiene 2 GB de RAM y es *Android Go*: el WebView vive en un proceso con muy poco margen. Para que la
página no se recargue sola ni vaya a tirones:

- pedir los pósters y fondos a un tamaño cercano al que se muestran (p. ej. `?w=342` para pósters y
  `?w=1280` para fondos, si el servidor puede redimensionar) en vez del original de TMDB;
- `loading="lazy"` en las imágenes de las filas y no montar filas fuera de pantalla con cientos de elementos;
- evitar `backdrop-filter: blur()` grandes y vídeos de fondo (la GPU Mali-G31 es modesta);
- en el modo TV, desactivar animaciones largas (`prefers-reduced-motion` o la clase `.tv`).

### 1.4 Botón Atrás

En modo `dpad` el launcher **no** hace "atrás" del navegador: envía un evento a la página.
La página decide qué cerrar y, si no hay nada que cerrar, pide salir:

```js
if (TV) addEventListener('homecinematv:back', e => {
  e.preventDefault();                                   // "lo manejo yo"
  if (closeTopOverlay()) return;                        // diálogo / panel de audio y subtítulos
  if (location.hash && location.hash !== '#/') { history.back(); return; }
  window.HomeCinemaTV.exit();                           // en Inicio: volver al launcher
});
```

(Si la página no llama a `preventDefault()`, el launcher hace `history.back()` del WebView, o cierra
Home Cinema si no hay historial.) La tecla **Menú** del mando alterna entre puntero y flechas, por si alguna
pantalla queda inaccesible.

### 1.5 Reproductor web con el mando (si no se usa el nativo)

Hoy: espacio/K = pausa, ←/→ = ±10 s, F = pantalla completa, M = silencio, Esc = cerrar. En el mando:

| Tecla del mando | `e.key` en el WebView | Acción propuesta |
|---|---|---|
| OK | `Enter` | Pausa/reanudar (si no hay un botón enfocado) |
| ← / → | `ArrowLeft` / `ArrowRight` | −10 s / +10 s (ya existe) |
| ↑ / ↓ | `ArrowUp` / `ArrowDown` | Mostrar controles y mover el foco por ellos (panel de Audio y Subtítulos) |
| ⏯ ⏪ ⏩ | `MediaPlayPause`, `MediaRewind`, `MediaFastForward` | Pausa, −10 s, +10 s |
| Atrás | evento `homecinematv:back` | Cerrar el panel; si no hay panel, cerrar el reproductor |

En modo TV ocultar AirPlay, Picture in Picture y pantalla completa (el WebView ya ocupa toda la pantalla).

---

## 2. Pasar la reproducción al reproductor nativo — prioridad alta

**Por qué.** El reproductor nativo del launcher (ExoPlayer, Media3) usa los decodificadores por hardware del
proyector y **reproduce MKV directamente** desde `/api/files/:id/raw` (con todas las pistas de audio y
subtítulos, incluidos PGS de Blu-ray, y saltos instantáneos), así que el Mac no tiene que ejecutar ffmpeg para
la mayoría de archivos. Si el proyector no puede con un archivo, el launcher pide a `/api/play` un stream
HLS exactamente como hace la web (y si falla, la versión *compat*). Guarda el progreso cada 10 s con
`/api/progress` y al acabar pasa al siguiente episodio (`/api/media` → `next`).

**Qué cambiar en la web** (en `web/js/nav.js`, donde se abre el reproductor):

```js
import { TV, tvInfo } from './tv.js';

export function playFile(fileId, start = 0, opts = {}) {
  if (TV && tvInfo?.nativePlayer && local.get('tvPlayer', 'native') === 'native') {
    window.HomeCinemaTV.play(JSON.stringify({
      fileId,
      start,                                   // segundos desde el inicio del episodio
      audioIndex: opts.audioIndex ?? null,     // opcional: índice ffprobe de la pista (como en /api/play)
      subtitleId: opts.subtitleId ?? null,     // opcional: 'e3' (embebido) o 'x0' (archivo .srt)
    }));
    return;
  }
  // …reproductor web de siempre
}

// Al cerrar el reproductor nativo: refrescar barras de progreso y "Continue Watching".
addEventListener('homecinematv:playerclosed', e => {
  // e.detail = { fileId, position, duration }
  refreshLibrary();
});
```

Si `audioIndex`/`subtitleId` no se envían, el launcher elige igual que la web (`chooseTracks` del player):
lo recordado para la serie (`prefs`) y si no los idiomas por defecto de Settings (`audioLanguage`,
`subtitleLanguage`, `subtitleMode`). Si se envía `audioIndex` sin `subtitleId`, se entiende "sin subtítulos".

Recomendable: un ajuste en Settings de la web, *"Reproductor en el proyector: nativo / web"*, guardado en
`localStorage` (`tvPlayer`), por si algún archivo va mejor con uno u otro.

**Cambiar de audio/subtítulos mientras se ve**: en el reproductor nativo se hace con su propio botón de
ajustes (no hace falta nada del servidor). *Limitación actual*: cuando el launcher usa un stream HLS del
servidor (archivos que el proyector no puede leer tal cual), solo puede saltar dentro de lo que el servidor ya
preparó (hasta 5 minutos por delante); un salto más largo necesitaría una sesión nueva. Lo resolveré en el
launcher (pidiendo `/api/play` con el nuevo `start`), no hace falta tocar el servidor.

---

## 3. Más datos en la API para el reproductor nativo — prioridad media

El launcher decide si puede reproducir el archivo tal cual comparando `/api/media/:id` con los
decodificadores del proyector. Hoy `/api/media` no dice la profundidad de color ni el tamaño, así que un
H.264 10-bit o un archivo demasiado pesado para la Wi-Fi solo se descubre al fallar (2–5 s de espera antes de
pasar al stream del servidor). El servidor **ya tiene** estos datos en `probe` (`server/lib/probe.js`); solo
hay que devolverlos.

### 3.1 `server/lib/library.js` → `mediaInfo()`

```js
  return {
    fileId, itemId: f.itemId, type: item?.type, title: …,
    // NUEVO: para el reproductor del proyector
    container: p.container || '',          // 'matroska,webm', 'mov,mp4,m4a,3gp,3g2,mj2'…
    size: f.size || p.size || 0,           // bytes → bitrate = size * 8 / duration
    video: p.video ? {
      codec: p.video.codec, width: p.video.width, height: p.video.height, hdr: p.video.hdr,
      profile: p.video.profile,            // NUEVO: 'High 10', 'Main 10'…
      pixFmt: p.video.pixFmt,              // NUEVO: 'yuv420p10le' → 10-bit
      interlaced: p.video.interlaced,      // NUEVO: DVD entrelazado
    } : null,
    audio: (p.audio || []).map(a => ({ …, profile: a.profile })),   // NUEVO: 'DTS-HD MA', 'DTS'…
    …
  };
```

El launcher ya lee `pixFmt` y `size` si vienen (y mide la Wi-Fi con `/api/speedtest`, igual que la web):
en cuanto el servidor los envíe, se usan sin actualizar el launcher.

### 3.2 `server/stream/plan.js` → capacidades de Android

El launcher manda en `/api/play` → `caps` lo que el proyector puede decodificar. Hoy el servidor solo mira
`hevc`, `ac3`, `eac3` y `appleHls`. Para que no convierta sin necesidad (ni deje pasar algo que el proyector no
puede), contemplar también:

```js
export function videoPlayable(v, caps) {
  if (!v) return true;
  const tenBit = /(10|12)(le|be)/.test(v.pixFmt);
  if (v.codec === 'h264') return tenBit ? !!caps.h264High10 : !/high 4:2:2|high 4:4:4/i.test(v.profile) && !/422|444/.test(v.pixFmt);
  if (v.codec === 'hevc') return !!caps.hevc && (!tenBit || caps.hevcMain10 !== false);
  if (v.codec === 'mpeg2video') return !!caps.mpeg2;     // la mayoría de proyectores Android lo decodifican
  return false;
}

export function audioCopyable(a, caps) {
  if (!a) return true;
  if (a.codec === 'aac') return true;
  if (a.codec === 'ac3') return !!caps.ac3;
  if (a.codec === 'eac3') return !!caps.eac3;
  if (a.codec === 'dts') return !!caps.dts;             // NUEVO
  if (a.codec === 'truehd') return !!caps.truehd;       // NUEVO
  return false;
}
```

Ojo: `DEFAULT_CAPS` debe seguir dando `undefined` (= no) para las nuevas, así Safari no cambia. Las
capacidades que manda el launcher (`HomeCinemaTV.info().caps`) son:
`h264, h264High10, hevc, hevcMain10, mpeg2, mpeg4, vp9, av1, aac, ac3, eac3, dts, truehd, maxHeight`.
Hoy el launcher manda en `/api/play` solo `hevc`, `ac3`, `eac3` y `appleHls: false`; cuando el servidor
acepte las demás, añadirlas es un cambio de una línea en `PlayerActivity.kt`.

### 3.3 Segmentos MPEG-TS vs fMP4

Con `appleHls: false` el servidor envía fMP4, que ExoPlayer lee bien. No hace falta cambiar nada.

---

## 4. Encontrar el servidor por nombre (mDNS) — prioridad media

Hoy el launcher guarda la IP del Mac (p. ej. `http://192.168.1.20:8484`). Si el router le da otra IP, hay
que volver a buscar (*Ajustes → Home Cinema → Buscar*). Dos soluciones; cualquiera basta:

**a) Reservar la IP del Mac en el router** (DHCP reservation). Cero código.

**b) Anunciar el servicio con Bonjour.** macOS trae `dns-sd`, así que no hace falta ninguna dependencia de npm.
En `server/index.js`, dentro de `server.listen(…)`:

```js
import { spawn } from 'node:child_process';

// Anuncia "Home Cinema" en la red como _homecinema._tcp, para que el proyector lo encuentre solo.
let bonjour = null;
if (process.platform === 'darwin') {
  bonjour = spawn('dns-sd', ['-R', `Home Cinema (${os.hostname().replace(/\.local$/, '')})`,
    '_homecinema._tcp', 'local', String(PORT), `version=${VERSION}`], { stdio: 'ignore' });
  bonjour.on('error', () => { bonjour = null; });
}
// …y en el manejador de SIGINT/SIGTERM:  bonjour?.kill();
```

El launcher ya busca `_homecinema._tcp` (con `NsdManager`) además de escanear la red, y muestra el nombre del
servicio. (En Linux/Raspberry Pi el equivalente es `avahi-publish -s`.)

**Recomendado además:** que el launcher pueda volver a encontrar el servidor solo si la IP guardada deja de
responder. Lo puedo añadir en el launcher cuando el mDNS exista (es barato con mDNS; con escaneo de red no
conviene hacerlo en cada arranque).

---

## 5. Contrato `window.HomeCinemaTV` (lo que ofrece el launcher)

Disponible solo dentro de Home Cinema abierto desde el launcher. Todas las funciones son síncronas.

| Función / evento | Qué hace |
|---|---|
| `HomeCinemaTV.info()` → `string` (JSON) | `{ launcher: "projector-launcher", version: "0.1.0", bridge: 1, nativePlayer: true, device: { manufacturer, model, android, sdk }, caps: { h264, h264High10, hevc, hevcMain10, mpeg2, mpeg4, vp9, av1, aac, ac3, eac3, dts, truehd, maxHeight } }` |
| `HomeCinemaTV.setNavigation('dpad' \| 'pointer')` | `dpad`: la página maneja las flechas y Atrás (se oculta el puntero). `pointer`: vuelve el puntero |
| `HomeCinemaTV.play(json)` | Abre el reproductor nativo. `json` = `{"fileId": "…", "start": 0, "audioIndex": 1, "subtitleId": "x0"}` (solo `fileId` es obligatorio) |
| `HomeCinemaTV.exit()` | Cierra Home Cinema y vuelve al launcher |
| evento `homecinematv:back` (en `window`, cancelable) | Botón Atrás del mando en modo `dpad`. `preventDefault()` = "lo manejé yo" |
| evento `homecinematv:playerclosed` (en `window`) | El reproductor nativo se cerró. `e.detail = { fileId, position, duration }` (segundos) |
| User-Agent | Termina en `HomeCinemaTV/0.1 (ProjectorLauncher; Android)` |

**Para probar en Chrome del Mac sin proyector**, pegar en la consola un sustituto:

```js
window.HomeCinemaTV = {
  info: () => JSON.stringify({ launcher: 'projector-launcher', version: 'dev', bridge: 1, nativePlayer: false,
    device: { model: 'Chrome' }, caps: { h264: true, hevc: false, ac3: false, eac3: false, maxHeight: 1080 } }),
  setNavigation: m => console.log('navigation', m),
  play: j => console.log('play', JSON.parse(j)),
  exit: () => console.log('exit'),
};
// Chrome con la ventana a 1280×720 para ver lo mismo que el P1; Atrás = dispatchEvent(new Event('homecinematv:back', { cancelable: true }))
```

---

## 6. Otras cosas a tener en cuenta

- **Seguridad.** El servidor no tiene contraseña y cualquiera en la Wi-Fi puede usar `/api/fs` (ver carpetas
  del Mac), añadir/quitar bibliotecas o cambiar Settings. El proyector no necesita nada de eso. Si algún día
  se abre fuera de casa (Tailscale, punto 9 del roadmap), conviene un PIN o un token, y el launcher lo
  enviaría en una cabecera (`Authorization: Bearer …`). Avísame si lo añades y lo soporto en el launcher.
- **CORS.** No hace falta: el launcher llama a la API desde código nativo (no es un navegador) y la web se
  carga desde el propio servidor.
- **Perfiles ("Who's watching", punto 3 del roadmap).** Si se añaden, el launcher necesitaría saber el perfil
  activo para `/api/library` y `/api/progress` (por ejemplo `?profile=` o una cabecera). Definirlo en la API
  desde el principio facilita que el proyector tenga su propio perfil.
- **"Recién añadido" en la pantalla de inicio.** Si quieres más filas en el inicio del launcher, un endpoint
  ligero `/api/tv/home` con filas ya preparadas (`continueWatching`, `recentlyAdded` con imagen) evitaría que el
  launcher descargue toda `/api/library`. Opcional: hoy `continueWatching` basta.
- **El Mac dormido.** `caffeinate` mantiene el Mac despierto mientras corre el servidor; si el Mac se duerme,
  el launcher muestra "Servidor apagado" en la tarjeta de Home Cinema.

## 7. Orden sugerido

1. §1.1–1.4 (modo TV + Atrás) y §2 (reproductor nativo): con esto la experiencia en el proyector es completa.
2. §3.1 (datos extra en `/api/media`): una tarde, evita esperas al reproducir archivos 10-bit o pesados.
3. §4 (Bonjour) o reservar la IP en el router.
4. §3.2 y §6 cuando haga falta.
