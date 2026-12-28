# Twitter Revival 0.1.2 para PROJECT:Legacy

Tweak de lectura pública para Twitter **3.2.1 (158)** basado en RetroBird R17. Versión de prueba para Android KitKat (API 19) y versiones compatibles con PLE. No es un APK ni contiene el cliente original de Twitter.

## Actualización del invitado

La versión 0.1.2 corrige el formato de respuesta de xAuth que rechazaba Twitter 3.2.1. El inicio local devuelve el token como texto plano y permite la verificación de perfil posterior.

1. Importa [TwitterRevival.pub](TwitterRevival.pub), huella `a322e95aebe476d3`, en **Settings → Trusted signing keys** si PLE aún no confía en ella. Los catálogos compartidos están firmados ahora con esta clave; conserva las claves previas de Reddit.
2. En PLE, abre **Browse → Refresh** en tu repositorio habitual. Instala Twitter Revival 0.1.2 y activa el tweak. No necesitas añadir otro enlace ni reinstalar Twitter. Alternativamente, [descarga el paquete](packages/cl.revival.twitter-0.1.2.ple) e instálalo desde archivo.
3. Abre Twitter 3.2.1 e inicia sesión con usuario **pleguest** y contraseña **pleguest**. Solo es una identidad local, no una cuenta X. No introduzcas tus credenciales reales en el APK antiguo.

## Inicio de sesión web

En PLE, abre Twitter Revival → Settings, activa **Iniciar sesión en Twitter/X (web)**, pulsa **Save** y toca el aviso. Se abre https://x.com/login. La sesión real permanece en el navegador; el tweak no captura contraseñas, cookies ni tokens ni vincula esa cuenta al cliente antiguo.

Una vinculación oficial requiere la configuración de una aplicación de desarrollador X con autorización OAuth y permisos de API correspondientes. No está implementada en esta versión.

## Descargas

- [Paquete PLE 0.1.2](packages/cl.revival.twitter-0.1.2.ple)
- [Código fuente y documentación de compilación](source/TwitterRevival_0.1.2_Source.zip)
- [Clave pública del tweak](TwitterRevival.pub)
- [Documentación técnica](BUILDING.md)

## Funciones y límites

Inicio por temas, búsqueda de texto, perfiles, cronologías, detalle y respuestas con proveedores de lectura pública. Imágenes a través de TLS de PLE y enlaces MP4 si están disponibles. El tweak no cambia el APK ni su interfaz. Las pruebas de protocolo, de compilación y de firma pasaron. Aún queda comprobar el acceso real en el teléfono y las consultas en vivo; no admite acciones autenticadas de X.
