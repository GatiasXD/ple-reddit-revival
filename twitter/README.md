# Twitter Revival 0.1.5 para PROJECT:Legacy

Tweak para Twitter 3.2.1 (158), Android KitKat API 19. No contiene ni reemplaza el APK original.

## 0.1.5: corrección de conexión y comprobación
La versión 0.1.5 consulta el endpoint gratuito de identidad de Weir antes de descargar. Comprueba que la clave tenga permiso read:x o read:social. Prueba HTTPS normal de Android 4.4 con TLS 1.2 y la validación de certificado y host intacta; si falla la comprobación gratuita por red, usa la conexión segura de PLE. No repite una consulta de búsqueda que podría haber consumido créditos. Ahora indica en Logs el número recibido, el número válido y el número de tweets enviados a Twitter. La pantalla de cronología vacía es un mensaje genérico del APK cuando no tiene datos; no se modifica su interfaz ni se inventan seguidores.

Si la red del teléfono sigue sin funcionar, descarga [Actualizar_Twitter_PC.zip](../twitter/pc/Actualizar_Twitter_PC.zip), extrae ambos archivos y pon adb.exe en la misma carpeta o PATH. Conecta el teléfono con depuración USB autorizada y ejecuta el BAT. Introduce tu clave Weir en la consola: se solicita de forma oculta y no se guarda ni se copia al teléfono. Enter elige temas variados; el campo opcional permite buscar por texto. El script verifica permiso y obtiene hasta 20 publicaciones reales (hasta 21 créditos) y copia el JSON público por ADB. En PLE deja habilitado **Permitir copia de publicaciones desde PC** y actualiza Inicio. Se importa la copia de hasta siete días y se combina con el contenido real llegado por red. La búsqueda sin red sólo puede encontrar publicaciones ya descargadas. El script no cambia las opciones de seguridad del sistema, necesita Windows PowerShell y ADB.

## Proveedor: Weir

Linka devolvía listas vacías y Nitter no entregaba RSS. Weir ofrece una [API documentada de búsqueda de publicaciones públicas de X](https://docs.weirapp.io/quickstart) y [2.000 créditos mensuales gratis para cuentas nuevas, sin tarjeta](https://weirapp.io/pricing). La cuenta de Weir no es una cuenta de Twitter.

1. Crea una cuenta gratuita en [Weir](https://weirapp.io/) y genera tu propia clave desde [API keys](https://weirapp.io/dashboard/keys).
2. En tu repositorio habitual de PLE, Browse → Refresh; instala Twitter Revival 0.1.5.
3. Abre los ajustes del tweak, pega la clave en **Clave API Weir (gratuita)** y pulsa Guardar. Mantén **Precargar Inicio** activo.
4. Abre Twitter 3.2.1 y, si solicita acceso, usa solo `pleguest` / `pleguest`. Desliza para actualizar Inicio.
5. En PLE → Logs busca **Weir búsqueda: HTTP 200 · N recibidos, N válidos** y **Twitter Inicio: HTTP 200 · N tweets enviados al APK**. HTTP 401/403 significa revisar la clave y sus permisos; 402 significa créditos agotados; 429 indica un límite temporal. No compartas la clave.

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

- [PLE 0.1.5](packages/cl.revival.twitter-0.1.5.ple)
- [Fuente y compilación](source/TwitterRevival_0.1.5_Source.zip)
- [Clave pública](TwitterRevival.pub)
- [Documentación técnica](BUILDING.md)

Pruebas locales del SDK 1: 196 rutas, JSON de Inicio/búsqueda/detalle, paginación de Weir simulada, comprobación gratuita de clave y permisos, restricción de credenciales, caché, copia PC y límites. El BAT requiere prueba con Windows, un dispositivo ADB y una clave real. La API real de Weir requiere la clave personal; no fue comprobada con una cuenta autenticada ni en un teléfono físico. No hay contenido de prueba en el DEX distribuido.
