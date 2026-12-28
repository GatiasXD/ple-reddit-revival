# Twitter Revival 0.1.0 para PROJECT:Legacy

Tweak de lectura pública para Twitter **3.2.1 (158)**, basado en RetroBird R17. Versión inicial de prueba para Android KitKat (API 19) y las versiones de Android compatibles con PLE. No es un APK ni contiene el cliente original de Twitter.

## Instalar desde PLE

1. Importa [TwitterRevival.pub](TwitterRevival.pub) en PLE → Settings → Trusted signing keys si aún no confías en la clave. Comprueba la huella `a322e95aebe476d3`. El catálogo común está firmado por [RedditRevivalNightly.pub](../nightly/RedditRevivalNightly.pub), huella `07a7aad64c5dc6d1`; impórtala solo si aún no está en las claves de confianza.
2. Si ya tienes Reddit Revival o Reddit Revival Nightly en PLE, entra en Browse → Refresh. Twitter Revival aparece en el mismo catálogo. **No es necesario añadir otro enlace.** Si es tu primera instalación del repositorio, usa el enlace principal:

```
https://raw.githubusercontent.com/GatiasXD/ple-reddit-revival/main
```

3. Instala **Twitter Revival**, activa el tweak y abre Twitter 3.2.1. Si pide iniciar sesión, utiliza solamente `pleguest` / `pleguest`. Es un invitado local, no una cuenta de X. No introduzcas tus credenciales reales.

El enlace exclusivo anterior de Twitter queda disponible para quienes ya lo agregaron, pero no es necesario.

## Descargas

- [Paquete PLE 0.1.0](packages/cl.revival.twitter-0.1.0.ple)
- [Código fuente y documentación de compilación](source/TwitterRevival_0.1.0_Source.zip)
- [Clave pública del canal](TwitterRevival.pub)

## Funciones y límites

Inicio mediante búsquedas públicas de temas, búsqueda por texto, perfiles, cronologías de usuarios, detalle y respuestas. Avatares y medios conocidos se solicitan a través del TLS de PLE. Se ofrecen enlaces MP4 compatibles cuando el proveedor los entrega. La UI y el reproductor del cliente original no se modifican.

Las pruebas de protocolo y compilación locales pasaron. Queda probar la conexión a los proveedores reales y el render en el teléfono. El lector no admite publicaciones, mensajes privados, likes ni otras acciones de cuenta de X. El acceso a las fuentes públicas depende de su disponibilidad y límites.
