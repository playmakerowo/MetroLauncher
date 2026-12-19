# Uso del servicio de accesibilidad

[English version below](#use-of-the-accessibility-service)

Metro Launcher TV incluye un servicio opcional que usa la API `AccessibilityService` de Android. Sirve para una sola cosa: que el botón Inicio del control remoto abra este launcher en los televisores donde la pantalla de inicio de Google tiene prioridad.

No es una herramienta de accesibilidad para personas con discapacidad, y la app no la presenta como tal.

## Por qué hace falta

En algunos televisores con Google TV, el botón Inicio abre siempre la pantalla de Google, aunque el usuario elija otro launcher. Desactivar la app de Google lo evita, pero también quita su panel rápido (Wi-Fi, Bluetooth y notificaciones). El servicio permite conservar ese panel y usar este launcher como inicio.

## Qué detecta y qué hace

| Detecta | Acción |
|---|---|
| Pulsación corta de Inicio | Abre Metro Launcher TV |
| Pulsación larga de Inicio | Abre el panel rápido de Google o, si no está disponible, los ajustes de la TV |
| Apertura de la pantalla de inicio de Google (`com.google.android.apps.tv.launcherx`) | Abre Metro Launcher TV en su lugar |

El panel rápido también se abre, cuando el usuario lo pide, desde el icono "Ajustes de la TV" y desde "Ajustes del dispositivo" en el menú.

## Qué no hace

- **No lee la pantalla.** Está declarado con `canRetrieveWindowContent="false"`.
- **No guarda ni registra teclas.** Android entrega al servicio las pulsaciones de teclas; solo actúa con Inicio, y las demás siguen su curso sin cambios.
- **No observa otras apps.** Solo recibe los cambios de ventana de la pantalla de inicio de Google.
- **No recopila, guarda ni comparte datos**, ni usa la red.
- **No pulsa botones ni escribe** por el usuario, y no cambia ajustes.

## Consentimiento y control

- Está apagado al instalar. La app explica su uso y pide aceptarlo antes de abrir los ajustes de accesibilidad, donde el usuario lo activa.
- Es opcional: sin él, el resto del launcher funciona igual.
- Se desactiva cuando se quiera en los ajustes de accesibilidad de la TV, en "Metro Launcher TV: botón Inicio".
- En dispositivos que no son Android TV, la app lo deshabilita y no aparece en los ajustes.

## Código

- Servicio: [`HomeKeyService.kt`](app/src/main/java/com/example/launchermetro/ui/navigation/HomeKeyService.kt)
- Configuración: [`home_key_service.xml`](app/src/main/res/xml/home_key_service.xml)

---

# Use of the accessibility service

Metro Launcher TV includes an optional service that uses Android's `AccessibilityService` API. It has a single purpose: making the remote's Home button open this launcher on TVs where Google's home screen has priority.

It is not an accessibility tool for people with disabilities, and the app does not present it as one.

## Why it is needed

On some Google TV devices the Home button always opens Google's home screen, even when the user chooses another launcher. Disabling Google's app avoids this, but also removes its quick panel (Wi-Fi, Bluetooth and notifications). The service lets the user keep that panel and use this launcher as home.

## What it detects and does

| Detects | Action |
|---|---|
| Short press of Home | Opens Metro Launcher TV |
| Long press of Home | Opens Google's quick panel or, if it is not available, the TV settings |
| Google's home screen opening (`com.google.android.apps.tv.launcherx`) | Opens Metro Launcher TV instead |

The quick panel also opens, at the user's request, from the "TV settings" icon and from "Device settings" in the menu.

## What it does not do

- **It does not read the screen.** It is declared with `canRetrieveWindowContent="false"`.
- **It does not store or log keys.** Android delivers key presses to the service; it acts only on Home, and all others pass through unchanged.
- **It does not watch other apps.** It only receives window changes of Google's home screen.
- **It does not collect, store or share data**, or use the network.
- **It does not press buttons or type** for the user, and does not change settings.

## Consent and control

- It is off when installed. The app explains its use and asks the user to agree before opening the accessibility settings, where the user turns it on.
- It is optional: without it, the rest of the launcher works the same.
- It can be turned off at any time in the TV's accessibility settings, under "Metro Launcher TV: Home button".
- On devices that are not Android TV, the app disables it and it is not listed in the settings.
