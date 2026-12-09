# Notas de la prueba en OPPO A5 2020 (ColorOS 7.1 / Android 10)

Este fork se ha probado en un **OPPO CPH1931 (A5 2020)**, Android 10, con AbueloOS
como *Device Owner*, lanzador y teléfono predeterminados.

## Lo que se añadió al fork

- Botones grandes para **Chrome, YouTube, Facebook y Galería**.
  Para que los seis botones principales no se hagan pequeños, Chrome/YouTube/Facebook
  viven en una segunda pantalla **MÁS APPS**; Galería y WhatsApp están en el inicio.
- **CONTACTOS** abre directamente la pestaña de contactos del teléfono, no el marcador
  (así no pregunta si quieres cambiar de app de llamada).
- **CÁMARA** abre la cámara normal del móvil, no la cámara simplificada de AbueloOS.
- El teclado ya **no dice los números en voz alta** al marcarlos.
- Los **botones de volumen** y el deslizador funcionan normalmente; ya no se fuerza el
  volumen al máximo cada 30 segundos.
- Se quitó el botón **FOTOS** (visor propio) y el botón **RADIO**; se usa la galería normal.
  También se desactivó el salvapantallas automático de fotos al cargar.
- **AYUDA** es una barra roja fija a pantalla completa; siempre llama al primer contacto.
- **Cuatro caras** de llamada rápida en el inicio (antes tres).
- **Rediseño del inicio**: foto grande arriba, 4 caras debajo y los 6 botones en una
  cuadrícula de 3x2; AYUDA sigue abajo a todo lo ancho. La foto se elige desde el panel
  familiar y se guarda como URI persistente de la galería.
- Facebook deja de ocultarse y las apps están permitidas dentro del kiosco.
- Editor local de las **4 caras de llamada** en el panel familiar.
- Interruptores en el panel familiar para ocultar WhatsApp, Chrome, YouTube, Facebook
  y Galería.
- Al activar Device Owner se conceden también los permisos de la cámara y contactos
  del sistema, para que no salgan diálogos al pulsar sus botones.
- Las políticas de Device Owner se aplican en un hilo aparte: en este OPPO el bucle de
  ~40 llamadas al `DevicePolicyManager` provocaba un ANR y el móvil se quedaba en gris.
- Tras reiniciar se reintenta el kiosco hasta que ColorOS termina de aplicar la lista
  de paquetes permitidos.
- El script de aprovisionamiento acepta `ABUELOOS_APK` y restaura Facebook desde
  `vendor/facebook/` si sus APK se guardaron antes del reset.

## Clave de firma para OPPO/Realme

ColorOS solo deja activar Device Owner a apps de su lista blanca o **firmadas con una
clave de prueba**. Con la clave normal del build (`android/keystore/abueloos.jks`) falla con:

```
java.lang.IllegalStateException: Unexpected @ProvisioningPreCondition 99
```

La solución usada fue firmar el APK con la **testkey pública de AOSP**:

```bash
mkdir -p android/keystore/testkey
cd android/keystore/testkey
curl -sL 'https://android.googlesource.com/platform/build/+/refs/heads/master/target/product/security/testkey.pk8?format=TEXT' | base64 -d > testkey.pk8
curl -sL 'https://android.googlesource.com/platform/build/+/refs/heads/master/target/product/security/testkey.x509.pem?format=TEXT' | base64 -d > testkey.x509.pem

cd ../..
bash android/build.sh
"$ANDROID_SDK_ROOT/build-tools/35.0.0/apksigner" sign \
  --key keystore/testkey/testkey.pk8 \
  --cert keystore/testkey/testkey.x509.pem \
  --out abueloos-testkey.apk abueloos.apk

adb install -r abueloos-testkey.apk
adb shell dpm set-device-owner org.abueloos.os/.AbueloDeviceAdminReceiver
```

El APK firmado con testkey **no se puede actualizar** con uno firmado con la clave normal:
hay que seguir firmando las actualizaciones de este móvil con testkey. La clave de prueba
es pública; para el móvil definitivo conviene valorar un dispositivo que acepte la clave
propia (Pixel/Samsung) o asumir esta limitación.

El teléfono quedó aprovisionado con:

```bash
ABUELOOS_APK=$PWD/android/abueloos-testkey.apk bash scripts/provision_phone.sh
```

## Comprobaciones realizadas

- [x] Device Owner activo, con restricciones `no_factory_reset`, `no_safe_boot`,
      `no_airplane_mode`, `no_config_locale`, `no_install_unknown_sources`.
- [x] AbueloOS es HOME y DIALER; Chrome es el navegador por defecto.
- [x] Kiosco `LOCKED`: Ajustes no se abre, Recientes no hace nada y la cortinilla
      de notificaciones no baja.
- [x] Chrome, YouTube, Facebook, WhatsApp, Contactos, Cámara y Galería abren desde sus
      botones dentro del kiosco, y el botón Inicio vuelve a AbueloOS.
- [x] Cámara abre la app normal del sistema y Contactos abre la pestaña de contactos.
- [x] El teclado marca sin voz y el volumen baja y se queda bajo (probado 35 s después).
- [x] Tras reiniciar, AbueloOS arranca solo y el kiosco se reactiva (con reintentos si
      ColorOS tarda en aplicar la lista de paquetes permitidos).
- [x] Wi-Fi conectado y hora sincronizada; ADB reautorizado tras el reinicio.
- [x] Cuatro favoritos configurados: Eneko (695551819), Maitane (611418508),
      Yolanda (657726844) y Fausto (629444123). Perfil “Ines”.
- [x] Rediseño probado con una foto de la galería: se ve arriba y los botones 3x2 siguen
      funcionando. La foto de prueba se borró después.
- [ ] Elegir en el móvil nuevo la foto real de los perros desde el panel familiar.
- [ ] Confirmar con la familia si el número de Fausto es el móvil o el fijo.
- [ ] Las caras ya están puestas; solo falta confirmar el número de Fausto.
- [ ] WhatsApp y Facebook piden iniciar sesión de nuevo tras el reset.
- [ ] YouTube del móvil viejo es la versión de sistema 14.49.51 (2021) y pide actualizar.
      Se deja para el móvil nuevo: después de aprovisionar, entrar al panel familiar,
      abrir Play Store con la cuenta Google y actualizar YouTube (un reset borraría la
      actualización y volvería a la versión de sistema).
- [ ] La nube familiar (Supabase) no se ha configurado; el móvil funciona sin ella.
- [ ] La hora se ajustó por ADB y con Wi-Fi; sin red, el reloj no se sincroniza solo.

## Copia de seguridad del móvil viejo

Antes del reset se guardó en:

`/home/eneko98/movil-abuelos-backup/2026-12-08/`

- `DCIM/` y `Pictures/` (fotos)
- `WhatsApp/` (media y bases `msgstore*.db.crypt14`)
- `contacts/phones.txt`, `sms/all.txt`, `calllog/calls.txt`
- `facebook-apk/` (APK y splits para reinstalar)

Las bases de WhatsApp están cifradas con una clave que vive en los datos privados de la
app; sin root no se puede extraer. La copia sirve para recuperar fotos/archivos, no para
restaurar chats sin la clave o sin la copia de Google Drive.

## Para quitar AbueloOS del móvil

Desde el panel familiar: **Liberar Device Owner (Desbloqueo total familiar)**. Después se
puede desinstalar. Si el móvil queda inaccesible, un reset desde recovery lo devuelve a
fábrica (el Device Owner no impide el reset desde recovery).
