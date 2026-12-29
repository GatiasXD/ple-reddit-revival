# Twitter Revival 0.1.4 para PROJECT:Legacy

Tweak para Twitter 3.2.1 (158), Android KitKat API 19. No contiene ni reemplaza el APK original.

## Nuevo proveedor: Weir

Linka devolvía listas vacías y Nitter no entregaba RSS. Weir ofrece una [API documentada de búsqueda de publicaciones públicas de X](https://docs.weirapp.io/quickstart) y [2.000 créditos mensuales gratis para cuentas nuevas, sin tarjeta](https://weirapp.io/pricing). La cuenta de Weir no es una cuenta de Twitter.

1. Crea una cuenta gratuita en [Weir](https://weirapp.io/) y genera tu propia clave desde [API keys](https://weirapp.io/dashboard/keys).
2. En tu repositorio habitual de PLE, Browse → Refresh; instala Twitter Revival 0.1.4.
3. Abre los ajustes del tweak, pega la clave en **Clave API Weir (gratuita)** y pulsa Guardar. Mantén **Precargar Inicio** activo.
4. Abre Twitter 3.2.1 y, si solicita acceso, usa solo `pleguest` / `pleguest`. Desliza para actualizar Inicio.
5. En PLE → Logs busca **Weir: N publicaciones públicas recibidas.** HTTP 401/403 significa revisar la clave y sus permisos; 402 significa créditos agotados; 429 indica un límite temporal. No compartas la clave.

La firma sigue siendo `36b561b0cbd8d50d`. Si importaste la clave pública de 0.1.3 no necesitas importarla otra vez.

## Cambios y límites

- Inicio consulta diversos temas juntos en una sola búsqueda, sin definir cuentas manualmente. La búsqueda compara el texto de las publicaciones, no solamente los nombres de usuarios. Las cronologías de perfil consultan la búsqueda por autor.
- Se conserva el cursor de Weir para cargar más publicaciones cuando el APK pide otra página. Inicio precarga y conserva la caché real recibida, con una renovación de 15 minutos por defecto; búsquedas repetidas usan una caché de tres minutos.
- Para evitar consumir todo el plan, reserva como máximo 21 créditos por página y limita la suma de reservas por mes UTC a 1.800 créditos en el almacenamiento de PLE. No compra créditos ni reintenta llamadas POST ambiguas. Una respuesta HTTP 402 suspende la fuente temporalmente. Este límite es local, no representa el saldo real de Weir ni controla otros clientes.
- La clave se guarda en un campo secreto del SDK de PLE, se usa solo para la API HTTPS de Weir y nunca se reenvían las credenciales del APK. Los términos de búsqueda se envían a Weir.
- Con el campo vacío se conservan Linka y el respaldo RSS anterior, cuya disponibilidad no está garantizada. Al configurar Weir no se duplican las búsquedas en Linka/RSS.
- El resultado de Weir puede omitir imágenes, vídeos y avatares; para perfiles y conversaciones siguen existiendo los caminos anteriores. No se garantiza que estos medios o respuestas estén disponibles.
- Lectura pública, no inicio de sesión de X ni feed personalizado. Las acciones de escritura siguen deshabilitadas.

## Descargas

- [PLE 0.1.4](packages/cl.revival.twitter-0.1.4.ple)
- [Fuente y compilación](source/TwitterRevival_0.1.4_Source.zip)
- [Clave pública](TwitterRevival.pub)
- [Documentación técnica](BUILDING.md)

Pruebas locales del SDK 1: 196 rutas, JSON de Inicio/búsqueda/detalle, paginación de Weir simulada, restricción de credenciales, caché y límites. La API real de Weir requiere la clave personal; no fue comprobada con una cuenta autenticada ni en un teléfono físico. No hay contenido de prueba en el DEX distribuido.
