# Reddit Revival Web · 0.1.13-nightly.7

**TheLegacy31_07** · Reddit 2.26.1 · Android 4.4 a 5.1

Abre la portada, los hilos y el selector de comunidad en una vista oscura inspirada en Reddit 2.26.1. El navegador integrado puede mantener la lectura y los formularios en la misma ventana. Reddit se encarga del acceso a la cuenta y del envío. El lector nativo permanece como invitado.

## Instalar en PLE

1. Cierra Reddit. En **PLE → Tweaks** desactiva las otras versiones de Reddit Revival antes de instalar.
2. Descarga [RedditRevivalWeb.pub](RedditRevivalWeb.pub) e impórtala en **Settings → Trusted signing keys**. Comprueba la huella `ff5ecdddb82dcaba`.
3. En **Tweaks → Install from file** elige [el paquete de la nightly.7](packages/cl.revival.reddit.nightly-0.1.13-nightly.7.ple). También puedes usar **Browse → Add repository** con la dirección de abajo.
4. Comprueba la versión y activa **Reddit Revival Nightly**. Para usar la portada en vivo, deja apagados **Usar Redlisten** y **Prueba sin conexión**. Deja apagado **Aviso para navegador externo** y habilita la apertura de enlaces dentro de Reddit si la aplicación ofrece esa opción.

```
https://raw.githubusercontent.com/GatiasXD/ple-reddit-revival/main/web
```

Esta edición usa el identificador `cl.revival.reddit.nightly` y una firma nueva. El canal `nightly` conserva la .6 y Twitter Revival. Puedes conservar las claves de esos paquetes. La edición web se distribuye por separado.

## Usar la misma ventana

| En la lupa de Reddit | Qué hacer |
| --- | --- |
| `!cuenta` | Toca **Abrir mi cuenta de Reddit → Iniciar sesión en Reddit**. Comprueba que estás en Reddit. Tras identificarte, vuelve con **Atrás**. |
| `!vivo` | Toca **Abrir la vista en vivo**. Pulsa **Comentar** en una publicación o abre el hilo y toca **Responder** en el comentario que corresponda. |
| `!publicar` | Elige la comunidad y **Texto** o **Enlace**. También puedes escribir `!publicar r/Android` para preseleccionar una comunidad. |

En un hilo de la aplicación original también puedes abrir **Comentar en Reddit**, **Responder en Reddit** o **Publicar en r/…**. Usa los enlaces del tweak para llegar al formulario. Los botones nativos de envío pertenecen al cliente de 2018.

Escribe el contenido en Reddit, revisa el hilo o la comunidad y confirma allí con **Save** o **Submit**. Un hilo cerrado o archivado puede quedar en modo de lectura. Las fuentes de lectura pueden tardar en reflejar un envío. Comprueba el resultado en Reddit antes de volver a enviarlo.

## Si la aplicación abre otro navegador

Instala [RevivalWeb_0.1.13-nightly.7.apk](RevivalWeb_0.1.13-nightly.7.apk) y reinicia el motor de PLE para que reconozca el visor. Elige **Revival Web** cuando Android pregunte cómo abrir un enlace del lector o usa el icono del visor. Pulsa **Cuenta** para identificarte en esa misma ventana. **Inicio** vuelve a la portada.

El visor es una aplicación auxiliar independiente. En el acceso a la cuenta se muestra la página oficial. En hilos y formularios compatibles de Old Reddit adapta el tamaño y los colores para pantallas pequeñas. Si cambias de navegador, su sesión puede ser distinta. No pegues contraseñas, cookies ni identificadores de sesión en PLE.

## Compatibilidad y pruebas

- Con PLE apagado, el dominio local `reddit-revival.invalid` no está disponible. Si el visor pide activar PLE, revisa que el motor esté iniciado y que la .7 esté activa.
- El acceso y los formularios dependen del sitio de Reddit y de la versión del navegador. Un WebView antiguo puede fallar al cargar el acceso, el desafío de verificación o el editor. No se omiten errores de certificado.
- Se comprobó la instalación del visor en Android 4.4.2 ARM. Las pruebas con datos locales cubren la navegación, las respuestas anidadas, la selección de comunidad y las rutas de ambos formularios. La red de pruebas no permitió verificar una sesión o un envío real a Reddit.
- [Código del lector](../src/main/java/cl/revival/reddit/) · [Código del visor](viewer/) · [Pruebas del lector](../src/test/java/cl/revival/reddit/WebCheck.java) · [Pruebas del visor](viewer/tests/PolicyCheck.java).
