# Navegador Web para Android TV con GeckoView (motor de Firefox)

Versión de `tv.browser.gemini` que usa **GeckoView** (el motor de Firefox) en lugar de WebView, con el mismo diseño y las mismas funciones:

- Barra superior con atrás, adelante, recargar, inicio, campo de URL / búsqueda e "Ir".
- Pestañas múltiples con selector en cuadrícula y miniaturas, estilo Chrome para Android.
- Puntero virtual manejado con la cruceta del control (OK para hacer clic).
- Modo PC activado por defecto (se puede alternar).
- Páginas que abren ventanas nuevas se abren como pestañas.
- Video en pantalla completa.
- **Enviar links desde el celular**: botón 📱 en la barra superior.

## Enviar un link del celular a la tele

1. En la tele, tocá el botón 📱. Aparece un código QR y la dirección (por ejemplo `http://192.168.1.50:8080`).
2. Con el celular en la misma wifi, escaneá el QR. Se abre una página: pegá el link (o escribí una búsqueda) y tocá "Enviar a la TV".
3. El link se abre en una pestaña nueva de la tele.

La app tiene que estar abierta en la tele para recibir el link. El código de acceso (`k=`) se genera una vez y queda guardado; cualquiera en tu wifi sin ese código no puede mandar links.

### Compartir desde cualquier app del celular

La dirección con el código acepta pedidos GET, así que se puede automatizar:

`http://IP-DE-LA-TV:8080/open?k=CODIGO&url=LINK`

Con una app como *HTTP Shortcuts* (Android) o un atajo de *Atajos* (iPhone) podés armar un acceso directo que aparezca en el menú "Compartir" y mande el link actual a esa dirección.

## Compilar

Subir el proyecto a GitHub: el workflow `.github/workflows/main.yml` compila el APK y lo deja como artefacto.

## Notas

- Requiere Android 8.0 (API 26) o superior.
- El APK incluye el motor completo de Firefox, por eso pesa bastante más que uno con WebView.
- Se instala como `com.tvbrowser.gecko`, así que puede convivir con el navegador con WebView.
- Para actualizar el motor, cambiar `geckoViewVersion` en `app/build.gradle.kts` por la última versión de https://maven.mozilla.org/maven2/org/mozilla/geckoview/geckoview/

## Pestañas

En el selector de pestañas, **OK** abre la pestaña y **mantener OK** abre un menú con: Abrir, Cerrar pestaña, Cerrar las demás y Cancelar.
