# Metro Launcher TV

Launcher para Android TV con el estilo "Metro" de la pantalla de inicio de Windows 8: mosaicos de colores, esquinas rectas y secciones que se recorren de lado con el control remoto.

Está hecho con Kotlin y Jetpack Compose. Su prioridad es ir fluido en televisores modestos: el APK pesa unos 2 MB.

## Funciones

**Inicio**
- Mosaicos cortos (1 celda) y largos (2 celdas), con 3 a 6 celdas por columna. Los largos muestran el banner de Android TV de cada app, si lo tiene.
- Secciones editables, carpetas y buscador de apps.
- Modo de reordenar con el control remoto o arrastrando con el dedo.
- Ocultar apps sin desinstalarlas.

**Widgets**
- Reloj con el tiempo, pronóstico semanal, calendario del mes y reloj simple.
- Estado del sistema (memoria y almacenamiento), red, apps recientes y fondos sugeridos.

**Personalización**
- Fondos en degradado, fondos dibujados por código o una imagen de la galería.
- Cuatro sonidos de navegación, con volumen y silencio.
- Animaciones que se pueden apagar por separado.
- 19 idiomas: sigue el del sistema o el que elijas.

**Barra superior**
- Accesos a ajustes, red, VPN, reordenar y buscador. Todos se pueden ocultar, menos el engranaje.

## Requisitos

| | |
|---|---|
| Dispositivo | Android 7.0 (API 24) o superior. Pensado para Android TV; también abre en teléfonos, en horizontal |
| SDK de Android | API 37 |
| Java | JDK 17 o superior para iniciar Gradle, que descarga por su cuenta el JDK que usa para compilar |

## Compilar

```bash
git clone https://github.com/playmakerowo/MetroLauncher.git
cd MetroLauncher
./gradlew assembleFullDebug
```

Si Gradle no encuentra el SDK, abre el proyecto una vez en Android Studio o define `ANDROID_HOME`.

Hay dos variantes con el mismo código:

| Variante | Comando | Resultado | Diferencia |
|---|---|---|---|
| `full` | `./gradlew assembleFullRelease` | APK para instalar a mano | Incluye el interruptor de VPN |
| `play` | `./gradlew bundlePlayRelease` | AAB para Google Play | Sin interruptor: el icono de VPN abre la app de VPN |

Los archivos quedan en `app/build/outputs/`. Las versiones `release` salen **sin firmar**: fírmalas con tu propia clave (`apksigner` para el APK, `jarsigner` para el AAB).

Para revisar el código:

```bash
./gradlew assembleDebug lint test
```

## Instalar en la TV

1. Activa la depuración por red en las opciones de desarrollador de la TV.
2. Conéctate e instala:

```bash
adb connect IP_DE_LA_TV:5555
adb install -r app/build/outputs/apk/full/debug/app-full-debug.apk
```

3. Abre el launcher y sigue los pasos de la campana de la barra superior para usarlo como inicio.

## Uso con el control remoto

| Tecla | Acción |
|---|---|
| Flechas | Moverse entre apps y opciones |
| OK | Abrir |
| Mantener OK | Menú de la app: mover, tamaño, sección, carpeta, quitar del inicio, desinstalar |
| Menú | Abrir los ajustes del launcher |
| Atrás | Cerrar el panel o salir del modo de reordenar |

En el modo de reordenar, OK toma una app, las flechas la mueven y otro OK la suelta. "Confirmar" o Atrás terminan.

## Estructura

```
app/src/main/java/com/example/launchermetro/
├── MainActivity.kt     Pantalla principal, teclas y estado de los paneles
├── data/               Apps instaladas, orden, secciones, carpetas, ajustes, tiempo y red
└── ui/
    ├── navigation/     Barra superior, menús, buscador, sonidos y botón Inicio
    ├── theme/          Colores, tipografía y fondos
    └── tiles/          Cuadrícula, mosaicos, widgets, arrastre y animaciones
app/src/main/res/       Textos traducidos, iconos y sonidos
assets/                 Originales del icono y el banner (no van dentro de la app)
```

El identificador de la app es `com.metroLauncher`; el `namespace` del código es `com.example.launchermetro`.

## Permisos y privacidad

La app no tiene cuentas, anuncios ni analítica.

| Permiso | Para qué |
|---|---|
| Internet y estado de la red | Consultar el tiempo y mostrar la conexión |
| Ubicación aproximada | Solo si eliges "Usar mi ubicación" para el tiempo; también puedes escribir la ciudad |
| Solicitar desinstalación | Abrir la confirmación del sistema al desinstalar una app |
| Servicio de accesibilidad (opcional, solo en Android TV) | Detectar el botón Inicio para volver a este launcher y abrir el panel rápido de Google TV. No lee el contenido de la pantalla |

Más detalles en la [política de privacidad](PRIVACIDAD.md) y en [Uso del servicio de accesibilidad](ACCESIBILIDAD.md).

Para el tiempo se envían a Open-Meteo la ciudad que buscas y las coordenadas del lugar elegido.

## Créditos

- Datos del tiempo: [Open-Meteo](https://open-meteo.com/) (CC BY 4.0).
- Iconos del tiempo: [Material Symbols](https://fonts.google.com/icons) de Google (Apache 2.0).
- Sonidos de navegación: adaptados de audios de [Pixabay](https://pixabay.com/).
- El fondo "Bosque" es un homenaje de fan al juego *Voices of the Void*, dibujado por código.

Proyecto independiente, sin relación con Microsoft, Google ni los autores de *Voices of the Void*. Las marcas pertenecen a sus dueños.

## Licencia

Todavía no se ha definido una licencia. Mientras tanto, se reservan todos los derechos sobre el código.
# MetroLauncher
