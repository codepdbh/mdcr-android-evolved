# Compilar para Android

Requisitos: SDK de Android (plataforma 36, CMake 3.31.6, NDK 28.2.13676358), JDK 21, Python 3 con `capstone`,
el código de SDL2 2.32.10 (`MC3_SDL_DIR`) y una terminal bash.

    # 1. extraer el disco propio
    cd xboxrecomp && python -m tools.xiso unpack <tu.iso> -o ../game-remix-eur && cd ..
    # 2. traducir default.xbe a C (work-remix/gen); en Windows, MSYSTEM=CLANG64
    GAME=remix EDITION=eur bash tools/regen.sh
    # 3. APK
    cd android && ./gradlew assembleRelease

El APK contiene el código traducido de tu copia: es para uso personal.

`tools/apk.sh debug install` compila la variante con símbolos y la instala por adb.

## Estado (2026-12-25)

Todo lo medido es en un Redmi Note 8 (Snapdragon 665, Adreno 610, Android 17), con los ajustes automáticos
(80 % de la resolución de Xbox, 30 FPS).

| Escena | FPS |
|---|---|
| Menús | 30 |
| Vídeos de introducción | 30; sonido idéntico a la pista del disco (`tools/audio_diff.py`) |
| Carrera de 6 coches con lluvia, 14 min seguidos | 30; tres muestras de 5 s a 28,7-28,8 |

En esos 14 minutos: unos 430 MB de memoria sin crecer, batería a 36 °C, sin cierres.

Probado: elegir la carpeta de la ISO, instalación única, guardado, español, carrera arcade, volver desde Inicio y
desde la pantalla apagada (en segundo plano el juego se congela), diálogo de salir, activar, calibrar y apagar la
inclinación. Los modos de 60 y 120 FPS funcionan, pero este teléfono se queda en unos 25-35 en carrera.

Sin probar: mando, girar inclinando el teléfono de verdad, disco USA, GLES 3.1 y cualquier GPU que no sea la
Adreno 610. Los perfiles de Mali, Immortalis, Xclipse y PowerVR salen de sus características, no de medidas.

**0.2.0, sin probar en ningún teléfono:** minimapa arriba a la izquierda, dirección con dos botones y sus opciones,
asignación de botones del mando, bloqueo en horizontal y "Reportar un problema". Compila en 64 y 32 bits, nada más.

## Cómo funciona en Android

- **Hilos.** Juego, lista de la GPU y OpenGL, en los núcleos rápidos (`android_perf.c`), con avisos ADPF donde existan.
  `MDCR_AFFINITY=0` y `MDCR_ADPF=0` los apagan.
- **60 y 120 FPS** (`MC3_FRAME_RATE`). Sólo en conducción: los menús avanzan por fotograma y siguen a 30. El paso del
  juego sigue al tiempo real, así que por debajo del objetivo no hay cámara lenta; el paso se graba en las repeticiones.
- **Segundo plano** (`android_pause.c`). El hilo de OpenGL suelta la superficie, otro toma el candado del juego y los
  relojes se paran hasta volver.
- **Audio.** Un limitador que baja la ganancia sin deformar la onda; el volumen es lineal.

- **Posición del HUD** (`MC3_HUD_POS=<elemento>:<x>,<y>;...`, en píxeles del juego, -1 la conserva). Sustituye a
  `sub_000B7080`; el 1 es el minimapa. Sólo con un jugador. `MC3_HUD_TRACE=1` escribe cada elemento y su sitio.

## Medir

Las variables van en `mcdub3remix_env.txt`, en la carpeta `files` de la app. `RECOMP_FPS_LOG=1` escribe los FPS cada
5 s y cuánto descansa el hilo de OpenGL; `MC3_PERF=5` da el reparto por hilos; `RECOMP_GL_PROF=1`, las fases del dibujo
(cuesta un 18 % de ese hilo). `tools/perf.sh` y `tools/perf_gl.sh` perfilan con simpleperf.
