# Reddit Revival 0.1.12 para PROJECT:Legacy

Tweak independiente de solo lectura. Esta edición experimental da prioridad al APK original de Reddit **2.26.1 (207440)** en Android **4.4.2**, sin parche ni cambio de firma. Identificador del tweak `cl.revival.reddit`. La interfaz es la de Reddit de 2018.

Link del repositorio para PLE:
https://raw.githubusercontent.com/GatiasXD/ple-reddit-revival/main

## Twitter Revival para PLE

**Twitter Revival 0.1.3** corrige la cancelación de descargas lentas de Inicio y búsqueda. Los resultados públicos que llegan tarde se conservan y el Inicio se precarga en segundo plano; no se inventan publicaciones cuando el servidor devuelve una lista vacía.

- Importa una vez la nueva [TwitterRevival.pub](twitter/TwitterRevival.pub) en **Settings → Trusted signing keys** · huella `36b561b0cbd8d50d`. Esta clave firma ambos catálogos y la nueva edición de Twitter. Conserva [la clave anterior de Twitter](twitter/keys/TwitterRevival_0.1.0.pub) para los paquetes previos y las claves de Reddit.
- Actualiza desde **PLE → Browse → Refresh**, e instala Twitter Revival 0.1.3. No necesitas añadir otro repositorio. Las firmas y versiones de los paquetes de Reddit no cambian.
- Deja activada **Precargar Inicio**. Si la primera carga tarda, espera hasta un minuto y desliza para actualizar. El lector no puede insertar nuevas publicaciones en una pantalla que la app original ya dibujó. Requiere una red disponible y un proveedor que entregue posts.
- En Twitter 3.2.1, entra como invitado con usuario y contraseña `pleguest`. El acceso web oficial abre el navegador y no vincula la cuenta de X al cliente antiguo.
- [Instrucciones y descargas](twitter/README.md) · [Paquete 0.1.3](twitter/packages/cl.revival.twitter-0.1.3.ple).

El enlace anterior dedicado a Twitter sigue disponible por compatibilidad, pero no se necesita.

## Reddit Revival Web · 0.1.13-nightly.7

La [edición web de prueba](web/README.md) añade una vista oscura pensada para Reddit 2.26.1 y pantallas de 240 × 320. Busca `!cuenta` para abrir el acceso oficial, `!vivo` para leer y responder a un hilo o `!publicar r/Android` para elegir texto o enlace. Escribe y confirma en los formularios de Reddit. La sesión se queda en la ventana web y el lector nativo sigue como invitado. El acceso depende de la compatibilidad del navegador con Reddit.

Este canal usa [RedditRevivalWeb.pub](web/RedditRevivalWeb.pub) con huella `ff5ecdddb82dcaba`. Agrega la siguiente dirección en **Browse → Add repository** para recibir la .7 o [instala el paquete desde archivo](web/packages/cl.revival.reddit.nightly-0.1.13-nightly.7.ple). Conserva las claves de los demás canales.

```
https://raw.githubusercontent.com/GatiasXD/ple-reddit-revival/main/web
```

## Canal nightly para PLE

**0.1.13-nightly.6** añade la carga automática de la portada, la vista en vivo, iconos, fotos y videos. Si ya tienes la nightly, actualízala en **PLE → Browse** y vuelve a abrir Reddit. Deja **Usar Redlisten** y **Prueba sin conexión** desactivados. El lector funciona sin clave.

Para la primera instalación, desactiva el tweak estable e importa [TwitterRevival.pub](twitter/TwitterRevival.pub) (catálogo, huella `36b561b0cbd8d50d`) y [RedditRevivalNightly.pub](nightly/RedditRevivalNightly.pub) (paquete nightly, huella `07a7aad64c5dc6d1`) en **Settings → Trusted signing keys**. En **Browse → Add repository** pega la dirección del canal.

```
https://raw.githubusercontent.com/GatiasXD/ple-reddit-revival/main/nightly
```

Instala **Reddit Revival Nightly**, actívalo y abre **Popular**. Para volver al canal estable, desactiva primero la nightly.

### Ver las publicaciones a medida que llegan

**Cargar la portada automáticamente** viene activado. Al entrar en **Popular**, **Inicio** o una comunidad, Reddit recibe cada página en un solo bloque. Si la descarga se completa en los primeros 22 segundos, el bloque aparece sin deslizar para actualizar. Si tarda más, el lector recurre a una copia cuando la tiene y ofrece un enlace a la vista en vivo en la primera página. PLE no puede añadir elementos a una lista que la aplicación ya dibujó.

Para ver la carga por comunidades, busca `!vivo` en Reddit y toca **Abrir la vista en vivo**. Se abre una página local del tweak que muestra las publicaciones de las comunidades de **Popular** en cuanto llegan, sin cerrar los comentarios abiertos. Configura hasta tres comunidades en PLE. La página necesita que PLE esté activo y gestione las conexiones del navegador que la abre. Cuando termina la carga, deja de consultar.

**Iconos de comunidades y autores** viene activado. El lector usa la foto archivada cuando la tiene. Si falta, consulta el perfil público de Reddit al mostrar el icono. Si el perfil es inaccesible o tarda, muestra una inicial. Puedes desactivar las consultas de fotos en PLE. La aplicación de 2018 solo muestra iconos en algunas pantallas. La vista en vivo los coloca junto a la comunidad y el autor de cada publicación y junto al autor de cada respuesta.

La vista en vivo carga las miniaturas cerca de la pantalla. Toca una imagen para abrirla o usa los controles del video. También puedes probar **Abrir video**. Los archivos pueden contener solo la portada de una galería o carecer de un enlace reproducible. Algunos MP4 de Reddit guardan el sonido en una pista separada y se reproducen en silencio.

### Lectura y búsqueda en la nightly

En **Popular**, con el orden **Hot** y la carga de comentarios activada, el lector consulta en segundo plano las conversaciones de la primera comunidad configurada. Pueden aparecer hasta dos hilos con la etiqueta **Con comentarios · archivo** además de las publicaciones recientes. Al abrirlos puedes leer los comentarios ya recibidos mientras se consulta el resto del hilo. **New** conserva solo la lista reciente.

El lector consulta hasta 25 comentarios al abrir un hilo. Al expandir las respuestas, reutiliza las que ya tiene en memoria y pide solo las que faltan, en grupos de hasta 25. Ordena los comentarios para que cada respuesta aparezca después de su comentario padre. La cifra de comentarios de la publicación puede superar lo que tienen los archivos.

Si PullPush devuelve una lista vacía o falla la conexión, el lector intenta recuperar los datos desde Arctic Shift. Envía una solicitud a la vez a ese servicio. Un bucle de redirecciones suspende las consultas a Arctic Shift durante dos minutos. Las búsquedas y los comentarios de PullPush siguen disponibles durante ese intervalo.

Con **Buscar publicaciones en línea** activado, el lector envía la búsqueda confirmada a PullPush y, si hace falta, a Arctic Shift. Busca en la comunidad abierta o en las comunidades configuradas en **Popular** y muestra hasta 20 publicaciones. Escribe `r/Minecraft` para ver publicaciones de una comunidad concreta. El historial y las sugerencias mientras escribes se gestionan en el teléfono.

En los hilos y las búsquedas de la interfaz original, el lector espera hasta 1,7 segundos por consulta. Si la conexión tarda más, vuelve a abrir el hilo o repite la búsqueda pasados unos segundos. En la vista en vivo, el botón **Comentarios** espera automáticamente las respuestas que se están descargando.

Puedes consultar los paquetes anteriores en [nightly/oldversions](nightly/oldversions/).

## Versión estable 0.1.12

### Autores, imágenes y comentarios

Inicio y Popular consultan primero el listado reciente de Arctic Shift, con hasta ocho publicaciones por comunidad. Al mostrar la lista, el lector anticipa la carga del primer hilo que indica tener comentarios. Para completar otras vistas, consulta Arctic Shift por ID público para completar las tarjetas con el autor, la miniatura y la primera imagen de una galería cuando están disponibles. Al abrir el hilo solicita hasta 25 comentarios y organiza las respuestas bajo su comentario padre. La opción viene activada en PLE. Si la primera carga solo muestra el extracto, actualiza la lista o vuelve a abrir el hilo tras unos segundos.

## Historial de búsquedas

El tweak recuerda en el teléfono las últimas 20 búsquedas confirmadas. Escribe `!historial` para consultarlas y `!borrarhistorial` para eliminarlas. Los comandos se procesan localmente. Buscar el nombre de una comunidad combina sus publicaciones públicas con resultados del lector. Al expandir respuestas, el tweak consulta sus identificadores públicos. La foto de un perfil depende de que Reddit entregue su dirección.

## Versiones anteriores

En cada actualización, mueve los paquetes anteriores a [oldversions](oldversions/) y vuelve a firmar el catálogo de PLE conservando la versión vigente de cada tweak independiente. No elimines la entrada de Twitter Revival al actualizar Reddit.

## Actualización desde la 0.1.4 con Magisk

1. En los ajustes de Android abre **Aplicaciones → Reddit → Forzar detención**. No borres los datos.
2. En **PLE → Tweaks** apaga **Reddit Revival** y espera a que aparezca en *Disabled*. Al actualizar la versión anterior encendida, una de las pruebas produjo un error de puerto ocupado.
3. Toca **Install from file…** y elige el archivo **RedditRevival.ple** del ZIP extraído o el archivo individual **RedditRevival_0.1.12.ple**. Ambos son idénticos. La firma sigue siendo **52d64ebb2d5b4821**. Si ya tienes la clave pública, omite su importación.
4. Comprueba que aparezca **0.1.12**. Al tocar el nombre, deja la clave opcional vacía y *Prueba sin conexión* apagada. Para la primera prueba deja *Popular* en `aww,Android,technology` y activa *Probar primero la red de Android*. Si cambias ajustes, pulsa **Save**. Vuelve a la lista y activa el tweak.
5. En el APK original de Reddit 2.26.1, toca **SKIP FOR NOW** si se ofrece y entra en **Popular**. Si ves *Reddit Revival · Descargando*, espera unos segundos y desliza hacia abajo desde el primer elemento. Si la red está lenta, vuelve a intentar el gesto después de un minuto. La aplicación de 2018 requiere actualizar la vista para ver el resultado de la descarga en segundo plano.

Si **System** indica **Root mode** con Magisk, el estado *VPN · Not set up* es normal. Deja el modo actual. El tweak respeta el sistema de red que ya elegiste en PLE. No hay que activar la VPN ni regenerar certificados para instalar la actualización.

## Buscar en Reddit 2.26.1

Abre la lupa de Reddit y pulsa **Ir** o **Go** en el teclado después de escribir. Prueba primero con `android`. La pantalla combinada muestra hasta tres comunidades y debajo las publicaciones. Cuando hay más comunidades, pulsa **View all** o el botón equivalente para abrir la lista completa. Para buscar una comunidad concreta escribe `r/aww`. Las sugerencias que solicite el APK durante la escritura se generan en el teléfono. Algunas pantallas solo consultan al pulsar **Ir**.

- **Búsqueda local** funciona de fábrica con las publicaciones abiertas y las copias disponibles de Android, aww y technology. Reconoce varias palabras e ignora las tildes. Al buscar desde una comunidad filtra las publicaciones de esa comunidad.
- **Búsqueda por Internet** viene activada y se puede desactivar en **PLE → Tweaks → Reddit Revival → Buscar en Redlisten → Save**. Las consultas confirmadas salen del teléfono y se envían a Redlisten. La vista pública por tema aporta hasta diez muestras y se combina con las coincidencias locales. Prueba con `samsung` o `playstation`. No requiere una clave. La fuente puede tardar en calcular un tema nuevo, devolver pocos resultados o no tener datos.
- **Si aparece “Buscando”**, espera unos segundos, vuelve a la lupa y repite la búsqueda. Para un tema que la fuente todavía está calculando espera al menos un minuto. Si ya había coincidencias locales se muestran mientras se descarga la consulta en segundo plano. La pantalla antigua no vuelve a pedir por sí sola los resultados nuevos.
- **Límites**. Los nombres se obtienen de una lista corta de comunidades, de las comunidades configuradas y de publicaciones y vistas previas. Un nombre escrito con `r/` permite intentar abrirlo y no garantiza que exista o que la fuente lo tenga. El buscador público no ofrece un directorio completo de usuarios ni de todos los hilos de Reddit.

## Acceso a la cuenta en el navegador de la versión estable y hasta la nightly.6

Con el tweak activo, abre **PLE → Tweaks → Reddit Revival**, enciende **Iniciar sesión en Reddit web** y pulsa **Save**. Toca la notificación y elige un navegador externo de confianza. En modo root deja ese navegador fuera de las aplicaciones seleccionadas en PLE. También puedes buscar `!login` o `!cuenta` en la lupa de Reddit. Esos comandos se resuelven localmente aunque esté activada la búsqueda por Internet.

PLE admite un aviso por tweak cada diez minutos. Para solicitar otro desde el interruptor, apágalo, guarda, espera el intervalo y vuelve a activarlo. También puedes abrir [el inicio de sesión oficial](https://www.reddit.com/login/) directamente en un navegador actualizado. Si el navegador de KitKat no carga el sitio, usa otro navegador compatible.

La sesión queda en el navegador. Cierra la sesión desde la web de Reddit si lo necesitas. Apagar el interruptor solo controla el aviso. El botón LOG IN de la aplicación de 2018 no inicia una sesión nativa. Usa SKIP FOR NOW en esa aplicación. No introduzcas contraseñas, cookies ni datos de Reddit en PLE. La función de cuenta del tweak de YouTube depende de una pantalla específica del gestor. Este paquete no importa sesiones. Para acceder a la API de Reddit con una cuenta hace falta una aplicación autorizada por Reddit según su [política de desarrollo](https://support.reddithelp.com/hc/en-us/articles/42728983564564-Responsible-Builder-Policy).

## Cómo reconocer dónde falla

| Lo que ves en Popular | Qué significa y cómo seguir |
|---|---|
| Tarjetas de r/Android, r/aww o r/technology | La lista se cargó. Las copias del PC y las copias de más de una hora llevan una etiqueta con fecha y hora local de guardado. |
| Reddit Revival · Descargando | El APK llega al tweak. Desliza hacia abajo para comprobar si terminó. |
| Fuente no disponible | El lector respondió, pero faltan datos. Revisa la hora del teléfono e Internet. Con 429, espera antes de actualizar. Si no se resuelve, prueba la opción de PC. |
| We had some trouble getting to Reddit | Toca el nombre de Reddit Revival en PLE, activa **Prueba sin conexión**, guarda, cierra Reddit por completo y vuelve a entrar en Popular. Si tampoco aparece la tarjeta de prueba, revisa el APK original y si el contador **Requests** del tweak aumenta al actualizar. Después apaga la prueba. |
| Pantalla de bienvenida en Home | En modo invitado Reddit 2.26.1 muestra esa pantalla fija. Toca **Popular**. |

En **PLE → Logs**, la línea **Solicitud de portada recibida** indica que el tweak recibió la lista. **Descarga pública lista** indica que ya puedes actualizar. **UnknownHostException** indica un problema para resolver el nombre. Comparte solo las líneas de Reddit Revival que no contengan información privada.

## Primera instalación

1. Usa [PROJECT:Legacy](https://github.com/Basket5125/ProjectLegacy/releases/latest) y el [APK original de Reddit 2.26.1](https://www.apkmirror.com/apk/redditinc/reddit/reddit-2-26-1-release/reddit-top-news-trending-memes-crypto-updates-2-26-1-android-apk-download/). Un APK modificado para apuntar a localhost no usa las direcciones que espera el tweak. Si Android detecta otra firma, resguarda antes los datos que quieras conservar. El paquete no desinstala nada.
2. Termina el asistente de PLE. Si ya usas Root mode, continúa con el paso 3. El modo VPN local necesita la autorización de Android y el certificado que crea PLE en el dispositivo. En KitKat, Android puede pedirte un bloqueo de pantalla. Si elegiste VPN, revisa en **System** que figure **Running** al activar el tweak. El botón **Allow VPN** solo aparece si ese modo necesita permiso.
3. Extrae el ZIP y copia **RedditRevival.pub** y **RedditRevival.ple** a una carpeta del teléfono. Si tienes ADB en Windows, el archivo **Copiar_al_telefono.bat** te permite copiar ambos por USB a **Download/RedditRevival**. La copia manual funciona igual.
4. En PLE abre **☰ → Settings → Trusted signing keys → Add key from .pub file…**. Selecciona **RedditRevival.pub** y ponle el nombre **Revival**. Comprueba que el identificador sea **52d64ebb2d5b4821**. Es una firma independiente. El archivo público no contiene una clave para consultar Redlisten ni una cuenta de Reddit.
5. Abre **☰ → Tweaks → Install from file…**, selecciona **RedditRevival.ple** y activa **Reddit Revival**. Si el selector de KitKat solo muestra archivos recientes, entra en **⋮ → Settings → Display advanced devices** y selecciona el almacenamiento en el menú lateral.
6. Cierra Reddit por completo y vuelve a abrirlo. Toca **SKIP FOR NOW → Popular**. **Home** puede mostrar solo la bienvenida en modo invitado. En la primera carga, descarta el aviso azul de ubicación. Si tienes una cuenta abierta, usa la instalación sin sesión para esta prueba. No introduzcas credenciales de Reddit.

## Qué se puede leer

- **Sin clave** se consultan las vistas públicas de [Redlisten](https://redlisten.com/docs), un servicio externo. Cada comunidad ofrece hasta diez hilos destacados de la semana y diez recientes. El lector elimina duplicados. Los títulos, puntuaciones y extractos dependen de la fuente. Cuando la fuente omite el autor o el texto, el lector deja constancia o muestra solo el enlace. La cifra de comentarios corresponde al hilo original.
- **Popular** ofrece la selección configurada en PLE, inicialmente Android, aww y technology. En la vista pública cada página corresponde a una comunidad. Al llegar al final de la selección no se vuelven a repetir las páginas. **Hot** da prioridad a los destacados y **New** a los recientes. Las otras clasificaciones usan la aproximación semanal. El campo **Inicio** se utiliza solo en clientes que solicitan el inicio por red.
- **Opcional**. Si ya tienes una clave propia de [Redlisten](https://app.redlisten.com/), puedes introducirla en el campo secreto de PLE. Se utiliza solo con la API de lectura de ese proveedor. Está implementada la consulta de listas paginadas, búsquedas, usuarios e hilos. Esta opción está sujeta a los límites del proveedor y se probó con respuestas simuladas.
- El APK se mantiene como invitado. No permite votos, envío de comentarios, suscripciones, publicaciones, chat ni mensajes. Tampoco se promete reproducción de vídeo. La vista pública no da acceso al hilo completo, a fotos ni al ranking mundial de Reddit. Algunas versiones anteriores usan rutas similares, pero solo se examinó el APK 2.26.1.

## Conexión y copias

El lector inicia la consulta de la primera comunidad de Popular al recibir el arranque de invitado o el directorio inicial. La descarga continúa mientras PLE siga funcionando. El lector espera hasta 650 ms para la portada y hasta 1,75 s en la búsqueda por tema antes de dejar la descarga en segundo plano. El arranque de Reddit y el dibujo de las tarjetas pueden tardar más en teléfonos antiguos.

Con **Probar primero la red de Android** se usa el DNS y la conexión HTTPS normal del teléfono para las comunidades públicas. En KitKat esta vía solicita TLS 1.2. Si el teléfono no consigue conectarse se intenta con el cliente de PLE. Ambas rutas conservan la verificación del certificado. Si desactivas esa opción solo se utiliza el cliente de PLE. Una respuesta HTTP de error del servidor no se vuelve a solicitar por otra vía. Las búsquedas por tema admiten ambas rutas. Las solicitudes con clave pasan siempre por PLE.

Las vistas públicas de Android, aww y technology que se descargan desde el teléfono se guardan en el almacenamiento privado del tweak si ocupan como máximo 32 000 caracteres. Se consideran frescas durante una hora. Al abrir la comunidad después de esa hora se intenta renovar la copia y se puede seguir leyendo la anterior, identificada por la fecha de guardado. Una copia de siete días o más deja de usarse. Las copias privadas vencidas se retiran al consultar de nuevo la comunidad. Las búsquedas, las comunidades personalizadas y las respuestas con clave quedan fuera de esa copia persistente.

## Alternativa desde Windows por USB

En Windows 10 moderno u 11 conecta un teléfono con ADB autorizado y ejecuta **Actualizar_desde_PC.bat**. Usa curl.exe para descargar las vistas públicas de Android, aww y technology desde Redlisten. El BAT copia los tres archivos a **Android/data/net.ple.manager/files/RedditRevival** del almacenamiento compartido del teléfono y reemplaza las copias con el mismo nombre. Con la clave opcional vacía y el modo de prueba apagado, abre **Popular** y desliza hacia abajo. También puedes colocar los tres archivos desde un PC sin ADB. Guarda cada enlace como archivo con el nombre indicado, sin añadir la extensión .txt.

- [android.json](https://redlisten.com/r/android?format=json)
- [aww.json](https://redlisten.com/r/aww?format=json)
- [technology.json](https://redlisten.com/r/technology?format=json)

Las vistas del PC llevan la etiqueta *Copia del PC*. El lector usa la más nueva entre la copia privada y la del PC, según el reloj del teléfono y la fecha del archivo. Pasada una hora intenta renovar los datos desde el teléfono. Ignora archivos de siete días o más. Los del PC permanecen en la carpeta hasta que los borres o reemplaces y otras aplicaciones con permiso de almacenamiento podrían leerlos.

## Privacidad y desinstalación

PLE puede procesar HTTPS en los hosts declarados. Confía solo en claves que hayas verificado. El código reconoce el arranque anónimo, responde con una etiqueta fija local que no permite entrar en Reddit y rechaza otros tipos de cuenta en esa ruta. No reenvía a Redlisten cabeceras, contraseñas, cookies, identificadores de teléfono ni credenciales de Reddit. Las consultas a Redlisten incluyen la comunidad solicitada y, si se habilita, el texto de búsqueda. Las imágenes de las rutas declaradas en modo passthrough conservan sus propios servidores. La aplicación original y PLE pueden hacer otras conexiones independientes. En modo VPN en KitKat los demás programas que usen los mismos hosts también pueden verse afectados.

Para retirarlo, desactiva Reddit Revival en **Tweaks**, desinstálalo desde sus detalles y retira la clave **Revival** en **Settings** si ya no la usarás. Si retiras el gestor, sigue su [guía de desinstalación](https://github.com/Basket5125/ProjectLegacy/blob/main/docs/wiki/using-ple/uninstall.md).
