# MDCR ANDROID EVOLVED

Port no oficial para Android de **Midnight Club 3: DUB Edition Remix** (Xbox original), por recompilación estática:
el código x86 del juego se traduce a C y se compila de forma nativa para ARM64. Sin emulador ni JIT.

> **Necesitas tu propia copia original del juego.** Este repositorio no contiene ni enlaza la ISO, el ejecutable,
> los datos ni el código generado a partir de ellos. No está afiliado a Rockstar Games, Take-Two ni Microsoft.

**Estado: en desarrollo.** Consulta el historial de commits y [docs/ANDROID.md](docs/ANDROID.md) para ver qué está probado.

## Capturas
Tomadas en un Redmi Note 8 (Snapdragon 665).

| | |
|---|---|
| ![Launcher](docs/screenshots/launcher.jpg) | ![Menú principal](docs/screenshots/menu.jpg) |
| ![Garaje](docs/screenshots/garaje.jpg) | ![Carrera con lluvia](docs/screenshots/carrera-1.jpg) |
| ![Carrera con lluvia](docs/screenshots/carrera-2.jpg) | ![Carrera con lluvia](docs/screenshots/carrera-3.jpg) |

## Jugar
Descarga el APK y sigue el tutorial en [Releases](https://github.com/codepdbh/mdcr-android-evolved/releases).

1. Consigue una imagen de tu disco de Xbox original, edición **Remix** de Europa o USA (la de PlayStation 2 no sirve).
2. Cópiala en cualquier carpeta del teléfono.
3. Abre la app, pulsa **Elegir carpeta de la ISO** y espera a que se descomprima. Solo se hace una vez (unos 4,8 GB).
4. Pulsa **JUGAR**.

Requisitos: Android 10 o superior, ARM64 y OpenGL ES 3.1 (recomendado 3.2).
También hay un APK de 32 bits experimental: compila, pero no se ha probado en ningún teléfono.

## Controles
Por defecto se conduce con **dos botones, izquierda y derecha**. En las opciones del launcher, o en el juego con el botón de ajustes, puedes cambiar a joystick o a inclinación, pasar la dirección al otro lado, y ajustar el tamaño, la transparencia y la vibración. También se puede mover u ocultar cada botón y elegir qué hace cada botón de un mando físico al conducir.

El minimapa sale arriba a la izquierda para que los dedos no lo tapen; la opción **Minimapa** lo devuelve a su sitio original.

## Reportar un problema
Pulsa **Reportar un problema** en el launcher. Se abre un issue de GitHub con los datos del teléfono y las líneas de error ya escritas: cuenta qué pasó y envíalo. El registro completo queda copiado, para pegarlo al final. Necesitas una cuenta de GitHub, y el reporte es público.

## Compilar
Ver [docs/ANDROID.md](docs/ANDROID.md).

## Créditos
- [mcdub3-nx](https://github.com/laureladastra/mcdub3-nx) de Laure Ladastra (MIT): la recompilación, el renderer OpenGL y la base de este port. Su README está en [docs/README-mcdub3-nx.md](docs/README-mcdub3-nx.md).
- [xboxrecomp](https://github.com/sp00nznet/xboxrecomp) de sp00nz (MIT): las herramientas de recompilación.
- [mc3port](https://github.com/SickSartori/mc3port) de Gabriel Sartori (MIT): port de PC; arte del launcher y referencia para los 60 FPS.
- [SDL2](https://github.com/libsdl-org/SDL) (zlib).
- Launcher y controles basados en [nfsu2-recompiled](https://github.com/codepdbh/nfsu2-recompiled) y [conker-android-evolved](https://github.com/codepdbh/conker-android-evolved).
