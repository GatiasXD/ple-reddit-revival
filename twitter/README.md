# Twitter Revival 0.1.2 para PROJECT:Legacy

Tweak de lectura pública para Twitter **3.2.1 (158)** basado en RetroBird R17. Versión de prueba para Android KitKat (API 19) y versiones compatibles con PLE. No es un APK ni contiene el cliente original de Twitter.

## Actualización del invitado

La versión 0.1.2 corrige el formato de respuesta de xAuth que rechazaba Twitter 3.2.1. El inicio local devuelve el token como texto plano y permite la verificación de perfil posterior.

1. Descarga [Twitter Revival 0.1.2](packages/cl.revival.twitter-0.1.2.ple).
2. En PLE, instala desde archivo y activa el tweak. Conserva la clave [TwitterRevival.pub](TwitterRevival.pub), huella `a322e95aebe476d3`. Si PLE ya confía en ella, no hace falta importarla nuevamente.
3. Abre Twitter 3.2.1 e inicia sesión con usuario **pleguest** y contraseña **pleguest**. Solo es una identidad local, no una cuenta X. No introduzcas tus credenciales reales en el APK antiguo.

El catálogo común conserva 0.1.1 hasta que se recupere la clave de firma de ese catálogo. Quienes ya tenían el catálogo exclusivo de Twitter pueden actualizar desde él. Para todos los demás, la instalación desde archivo evita añadir otro repositorio y conserva la firma del tweak.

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
