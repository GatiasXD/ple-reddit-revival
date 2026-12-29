# Twitter Revival 0.1.3 — Project Legacy Engine (PLE)
Autor: TheLegacy31_07. Basado en los parsers públicos suministrados de RetroBird R17.
Cliente objetivo: Twitter 3.2.1, paquete `com.twitter.android`, versionCode 158.
Android objetivo: API 19 (KitKat 4.4.x, incluida la Galaxy Pocket 2 ARMv7) y las versiones compatibles de PLE. No es un APK ni contiene código, recursos o interfaz de Twitter.
## Instalación
1. Instalar el APK de Twitter 3.2.1 que ya tienes. En este desarrollo se analizó el APK **Twitter 3.2.1 patched(1).apk**, que utiliza http://twb.preloading.dev. No hace falta instalar el APK independiente RetroBird R17.
2. En Project Legacy Engine, Configuración / Settings, añadir una clave de firma de confianza e importar `TwitterRevival.pub`. Identificador: `36b561b0cbd8d50d`. Es una clave de prueba del tweak, no una clave oficial de PLE ni un certificado CA de red.
3. En la pantalla principal de PLE, opción instalar desde archivo (Install from file), escoger `TwitterRevival_0.1.3.ple`, verificar el autor/firmante, instalar y activar el tweak. Mantener el motor de PLE iniciado y su configuración de certificado completada.
4. Abrir Twitter. Si pide iniciar sesión, introducir **exclusivamente** usuario **pleguest** y contraseña **pleguest**. Esta identidad de invitado existe solamente dentro del tweak; no corresponde a ninguna cuenta de Twitter/X. No usar credenciales reales. Si había una cuenta guardada, cerrar sesión antes de iniciar el lector local.
5. Si falla, consultar PLE > Logs y enviar las líneas del tweak y los códigos HTTP. No enviar contraseñas, cookies o tokens.
## Inicio de sesión
Desde la versión 0.1.2 se corrigió el fallo en el acceso de invitado: el cuerpo de respuesta OAuth sigue codificado por parámetros, pero ahora se entrega como text/plain, MIME aceptado por Twitter 3.2.1. Se comprueba también la consulta xAuth en la URL y la verificación posterior del perfil.
En PLE, abre Twitter Revival → Settings, activa **Iniciar sesión en Twitter/X (web)** y pulsa Save. Toca el aviso para abrir https://x.com/login en el navegador. El inicio web es oficial, pero la cuenta queda en el navegador y no se vincula al cliente de 2012. No se capturan contraseñas, cookies o tokens de esa sesión. Para repetir el aviso, apaga el ajuste y guarda, luego enciéndelo y guarda; PLE limita la frecuencia de avisos.
Para el APK de Twitter, el inicio de sesión sigue siendo local: usuario **pleguest**, contraseña **pleguest**. No introduzcas tu cuenta real de X en el cliente antiguo. El SDK de PLE ofrece interruptores, no botones de inicio de sesión personalizados.
## Función
- Traducción de cronología de inicio a JSON v1. La selección rotativa de temas públicos de RetroBird no usa listas obligatorias de @usuarios. Usa tendencias públicas cuando están disponibles en caché.
- Búsqueda global por texto de tweets, con exclusión de coincidencias por nombre de autor solamente; consulta API Linka y opcionalmente RSS global de Nitter. Paginación basada en max_id/since_id cuando el cliente las solicita; conserva resultados públicos de la sesión y evita duplicados.
- Perfiles, cronologías con respuestas, detalle y estructura related_results para conversaciones públicas con FxEmbed; usa cursores del proveedor si el cliente solicita página adicional.
- Puente de imágenes y avatares a través del cliente TLS de PLE. Descriptors de multimedia conocidos se conservan en el almacenamiento privado y acotado del tweak. Se envía un enlace MP4 de bajo peso cuando la fuente entrega una variante compatible; las miniaturas se exponen como foto para el cliente de 2012.
- Las acciones autenticadas no se implementan: publicar, enviar DM, seguir, retuitear y dar me gusta se rechazan. El tweak no inicia sesión ante X, no transmite credenciales ni cookies del cliente ni evade contenido privado.
## Cambios de 0.1.3
La descarga de Inicio continúa en un ejecutor independiente hasta 65 segundos; la petición al APK espera hasta 22 segundos sin cancelar el trabajo. Publica lotes parciales si llegan, conserva una caché acotada de posts públicos y espera que el cliente vuelva a consultar. La búsqueda usa trabajadores compartidos, sin duplicar peticiones pendientes. HTTP 402 de RSS activa una pausa de una hora. Cuando Linka entrega una lista vacía, no se generan posts falsos. Los fallos de DNS/ENETUNREACH requieren restablecer la conexión del dispositivo.
## Límites de la versión
PLE opera sobre peticiones; no modifica la interfaz, iconos, esquinas, el reproductor ni comportamiento de desplazamiento del APK. El cliente original decide si carga más páginas automáticamente, cómo representa entidades y si abre enlaces MP4; no se garantiza que reproduzca vídeo dentro de Twitter. El algoritmo de Inicio no es el de X. Los datos públicos dependen de los servidores configurados, de sus permisos y sus límites. Se observaron respuestas vacías del servidor de Linka y errores de otros proveedores; las mejoras de concurrencia no crean datos cuando los servidores no los entregan. El APK no se ejecutó en un Pocket 2 desde este entorno.
Los proveedores a los que se puede conectar son Linka https://patient-hall-2915.luizsgustavo76.workers.dev, RSS https://nitter.gq, FxEmbed https://api.fxtwitter.com, y los CDN públicos permitidos pbs.twimg.com, video.twimg.com y unavatar.io (con conversión de imagen pública wsrv.nl cuando hace falta).
## Construcción
Requiere JDK 17, Android SDK platform 33, build-tools 33.0.1, Python 3 con cryptography, y el JAR SDK 1 de ProjectLegacy, obtenido del proyecto https://github.com/Basket5125/ProjectLegacy (commit de árbol a1d669540e79a2dd91770d5988806bb87d7bd26e, sdk/src/main/java).
```sh
export JAVA_HOME=/path/jdk17
export ANDROID_SDK_ROOT=/path/android-sdk
export PLE_SDK_JAR=/path/ple-sdk.jar
export PLE_SIGNING_KEY=/path/private-signing.key
./build.sh
```
El JAR SDK es una dependencia de compilación, no se incluye en classes.dex. La clave privada NO se distribuye en el ZIP fuente. Para firmar con una nueva identidad de desarrollo, ejecutar tools/package.py --generate --key ruta.key --output build/TwitterRevival_0.1.3.ple --pub ruta.pub después de compilar DEX. La clave pública incluida corresponde al binario entregado.
## Verificación
- Compilación Java 7 y D8 min-api 19, formato DEX 035.
- Manifest validado con el JSON Schema del proyecto PLE; CHECKSUMS y firma Ed25519 verificados.
- BridgeTest ejecutado con el SDK 1 y una implementación JVM de org.json compatible con Android. Simula API pública, perfiles, medios y conversaciones: 196 rutas registradas, aviso de inicio web opcional, reintento, deduplicación de notificaciones, inicio y max_id, búsqueda basada en texto, invitado local, rechazo de escrituras/credenciales no locales, avatares, imágenes, cronología de perfil, post, vídeo MP4, respuestas, persistencia de URLs multimedia, bloqueo de hosts no permitidos. Regresiones adicionales: respuesta lenta que llega después del plazo de la petición, no duplicación de workers, caché persistente y expiración, búsqueda lenta, HTTP 402 y ausencia de contenido inventado. No es una prueba del render de la aplicación ni una garantía de que los proveedores tengan posts.
