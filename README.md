# Carretes

**ES** · Cuaderno de carretes para fotografía analógica en Android, con fotómetro y exportación de metadatos a Lightroom.
**EN** · A film-roll logbook for analog photography on Android, with a light meter and metadata export to Lightroom.

App en español, inglés y francés · App in Spanish, English and French.

---

## Español

### Qué hace

- **Carretes**: película (catálogo con B/N, color, diapositiva, cine y Polaroid, o una propia), ISO/EI, formato (35 mm, 120, medio fotograma, 4x5, Pola), exposiciones, cámara y objetivo. Numeración por año: #2026-1, #2026-2…
- **Disparos**: con un toque se apunta hora, GPS, diafragma, velocidad, objetivo, nota y una pequeña foto de referencia. Pulsación larga en *Disparar* = marca rápida.
- **Perfiles de cámara y objetivo**: las ruedas solo ofrecen las velocidades y diafragmas que tiene tu equipo (enteros, medios o tercios, más velocidades sueltas).
- **Fotómetro**: luz reflejada con la cámara del móvil (toca para medir un punto) o incidente con el sensor de luz. Prioridad de diafragma o velocidad, retener lectura, compensación ajustable y hora de amanecer/atardecer.
- **Lightroom**: escribe el EXIF directamente en los escaneos JPEG del laboratorio desde el móvil, o exporta un `.xmp` por fotograma más CSV, JSON y scripts de [exiftool](https://exiftool.org) para JPEG/TIFF/DNG en el ordenador.
- **Correr fotogramas**: si te saltaste una foto al anotar, mantén pulsado un disparo y corre la numeración +1/−1.
- Dos estilos: **Aluminio** (claro u oscuro) y **Baquelita**.
- Sin anuncios, sin cuentas y sin conexión a ningún servidor: todo se queda en el móvil.

### Instalar

**Con actualizaciones automáticas (recomendado)**: instala [Obtainium](https://obtainium.imranr.dev), pulsa *Añadir app* y pega la dirección de este repositorio. Te avisará de cada versión nueva.

**A mano**: descarga el `.apk` de la última versión en [Releases](../../releases) y ábrelo. Android pedirá permiso para instalar apps de esa fuente. Las versiones nuevas se instalan encima sin perder los datos.

Requiere Android 8.0 o posterior.

### Flujo con Lightroom

1. Al recibir los escaneos, déjalos en una carpeta (solo los de ese carrete).
2. **En el móvil**: carrete › *Etiquetar escaneos*. Se ordenan por nombre y el primero se asigna al fotograma que indiques; se escribe el EXIF en cada JPEG y, si quieres, se renombran.
3. **En el ordenador**: carrete › *Exportar*. Con escaneos y `.xmp` con el mismo nombre (`R2026-04_2026-12-09_01.jpg` + `.xmp`), DNG/RAW los lee Lightroom al importar; para JPEG/TIFF ejecuta antes `aplicar_xmp.sh` (o `.ps1`).
4. Importa en Lightroom (o *Metadatos › Leer metadatos de archivos* si ya estaban importados).

Los fotogramas sin marca heredan la hora y el lugar del disparo anterior (+1 s por fotograma para mantener el orden).

### Precisión del fotómetro

- Reflejada: EV100 = log2(N²/t) − log2(ISO/100), a partir de la exposición que elige el móvil. Compara con un fotómetro o una cámara de referencia y ajusta la compensación en Ajustes.
- Incidente: EV100 = log2(lux / 2,5). El sensor está en el frontal: colócate en el sujeto y apunta la pantalla hacia la cámara.

---

## English

### What it does

- **Rolls**: film stock (built-in catalogue of B&W, colour, slide, cine and Polaroid, or your own), ISO/EI, format, exposures, camera and lens. Numbered per year: #2026-1, #2026-2…
- **Shots**: one tap logs time, GPS, aperture, shutter speed, lens, a note and a small reference photo. Long-press *Shoot* for a quick log.
- **Camera and lens profiles**: the wheels only offer the speeds and apertures your gear actually has.
- **Light meter**: reflected (phone camera, tap to spot-meter) or incident (light sensor), aperture or shutter priority, hold, calibration offset and sunrise/sunset times.
- **Lightroom**: writes EXIF straight into your lab's JPEG scans on the phone, or exports one `.xmp` per frame plus CSV, JSON and exiftool scripts.
- **Shift frames** if you skipped one while logging.
- Two styles: **Aluminium** (light or dark) and **Bakelite**.
- No ads, no accounts, no servers: everything stays on your phone.

### Install

Use [Obtainium](https://obtainium.imranr.dev) with this repository's URL to get automatic updates, or download the `.apk` from [Releases](../../releases). Android 8.0+.

---

## Compilar · Build

JDK 17 y Android SDK 35 · JDK 17 and Android SDK 35:

```bash
./gradlew assembleDebug
```

Las versiones firmadas usan una clave que no está en el repositorio (`keystore.properties`). · Signed releases use a key that is not in this repository (`keystore.properties`).

Stack: Kotlin, Jetpack Compose, Room, CameraX, ExifInterface.

```
app/src/main/java/app/carrete/
  MainActivity.kt        Navegación · Navigation
  AppViewModel.kt        Estado, GPS, acciones · State, GPS, actions
  I18n.kt                Traducciones · Translations (es, en, fr)
  data/                  Carretes, marcas, ajustes, perfiles · Rolls, shots, settings, profiles
  util/Exposure.kt       Fotómetro y escalas · Metering and scales
  util/Metadata.kt       EXIF, XMP, CSV, JSON, exiftool
  util/Photos.kt         Fotos de referencia · Reference photos
  ui/                    Pantallas y componentes · Screens and components
```

## Licencia · License

[GNU GPL v3](LICENSE). Puedes usar, modificar y redistribuir el código; si distribuyes una versión modificada, debe publicarse también con licencia GPL v3. · You may use, modify and redistribute the code; modified versions you distribute must also be released under the GPL v3.
