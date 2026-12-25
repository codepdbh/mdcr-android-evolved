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
