# Twitter Revival 0.1.3 para PROJECT:Legacy

Tweak para Twitter 3.2.1 (158), Android KitKat API 19. No contiene el APK original.

## Corrección de Inicio y búsqueda

- Las peticiones de Linka pueden tardar 20–37 segundos. La descarga ahora continúa en segundo plano cuando vence la espera del cliente; se guardan las respuestas válidas y se reutilizan al actualizar.
- La precarga de Inicio se activa por defecto. El primer intento puede necesitar esperar hasta 65 segundos y deslizar para refrescar. PLE no puede forzar la UI de Twitter a insertar los datos después de cerrar una petición.
- Hasta 120 publicaciones públicas recibidas quedan en una caché acotada, válida hasta siete días después de la última actualización de la caché. No se crean datos falsos.
- Búsquedas lentas compartidas sin peticiones duplicadas. Cuando RSS devuelve HTTP 402, la fuente queda suspendida durante una hora.
- Los errores de DNS o red desconectada y las respuestas vacías del servidor no se resuelven mediante una modificación local. La conexión y la disponibilidad de fuentes siguen siendo requisitos.

## Actualizar

1. Importa la nueva [TwitterRevival.pub](TwitterRevival.pub) (huella `36b561b0cbd8d50d`) en Settings → Trusted signing keys. Conserva las claves anteriores de Reddit y [Twitter](keys/TwitterRevival_0.1.0.pub).
2. En tu repositorio habitual, Browse → Refresh; instala la versión 0.1.3 y mantén **Precargar Inicio** activo.
3. Abre Twitter y, si solicita acceso, usa solo `pleguest` / `pleguest`. El invitado es local; no introduzcas la contraseña de X.
4. Si Inicio sigue vacío, verifica el Wi‑Fi y la hora del teléfono, espera un minuto y desliza para actualizar. Consulta PLE → Logs: el registro indica cuántas publicaciones llegaron de Linka/RSS y si la descarga está pendiente o terminó. No compartas tokens ni contraseñas.

El inicio oficial web sigue separado del cliente antiguo. No admite acciones autenticadas.

## Descargas

- [PLE 0.1.3](packages/cl.revival.twitter-0.1.3.ple)
- [Fuente y compilación](source/TwitterRevival_0.1.3_Source.zip)
- [Clave pública](TwitterRevival.pub)
- [Documentación técnica](BUILDING.md)

Pruebas locales del SDK 1: 196 rutas, inicio de invitado, protocolo, descarga lenta que termina tras vencer el handler, caché persistente, búsqueda lenta y cooldown HTTP 402. El resultado de red en el Galaxy Pocket 2 todavía requiere prueba.
