# prueba versión 2 — Proyecto Android (Cámara lúcida)

Aplicación Android basada exactamente en tu archivo completo `camara-lucida.html` (incluyendo enfoque al tocar, bloqueo AE/AF con calibración de brillo, filtros hasta 1600 px, botón `Ver dibujo` de doble modo y auto-guardado completo cada segundo), con estas mejoras para Android:

- **Nombre en el teléfono:** `prueba versión 2`
- **Archivo APK generado:** `prueba-version-2.apk`
- **Selección manual de las 4 lentes:**
  - Ya no se ocultan cámaras frontales ni secundarias al enumerar `videoinput`.
  - Panel `Cambiar lente` con **4 botones y 4 selectores manuales independientes** (`Lente 1 · Normal`, `Lente 2 · Macro`, `Lente 3 · Panorámica`, `Lente 4 · Frontal/Extra`) más botón `↻ Detectar`.
  - Diagnóstico nativo con `CameraManager` de Android (`AndroidBridge.listarCamarasNativas()`), que muestra el **ID, dirección, distancia focal (mm), distancia mínima de enfoque (cm)** y rol sugerido de cada cámara física y lógica del teléfono para que identifiques fácilmente cuál es cuál.
- **Guardado nativo en Galería:** las capturas de la burbuja `📷` se guardan directamente en `Pictures/prueba-version-2` mediante `MediaStore`.

## Opción 1: Compilar con Android Studio
1. Descomprime `prueba-version-2-Android.zip`.
2. Abre la carpeta `prueba-version-2` en **Android Studio**.
3. Espera a que termine Gradle Sync.
4. Ve a **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. Obtendrás `app/build/outputs/apk/debug/prueba-version-2.apk`. Pásalo a tu teléfono e instálalo.

## Opción 2: Compilar gratis en la nube (GitHub Actions)
1. Sube el contenido descomprimido (incluido `.github/workflows/build-apk.yml`) a un repositorio nuevo de GitHub.
2. Ve a la pestaña **Actions** y espera a que termine **Build prueba versión 2 APK**.
3. Descarga el artefacto `prueba-version-2-apk`, descomprímelo e instala `prueba-version-2.apk`.
