# Notas de la prueba en OPPO A5 2020 (ColorOS 7.1 / Android 10)

Este fork se ha probado en un **OPPO CPH1931 (A5 2020)**, Android 10, con AbueloOS
como *Device Owner*, lanzador y teléfono predeterminados.

## Lo que se añadió al fork

- Botones grandes para **Chrome, YouTube, Facebook y Galería**.
  Para que los seis botones principales no se hagan pequeños, Chrome/YouTube/Facebook/RADIO
  viven en una segunda pantalla **MÁS APPS**; Galería y WhatsApp están en el inicio.
- **AYUDA** es una barra roja fija a pantalla completa; siempre llama al primer contacto.
- Facebook deja de ocultarse y las cuatro apps están permitidas dentro del kiosco.
- Editor local de las **3 caras de llamada** en el panel familiar (antes solo se podían
  configurar desde la nube).
- Interruptores en el panel familiar para ocultar WhatsApp, Chrome, YouTube, Facebook,
  Galería, Radio y Banco.
- Las políticas de Device Owner se aplican en un hilo aparte: en este OPPO el bucle de
  ~40 llamadas al `DevicePolicyManager` provocaba un ANR y el móvil se quedaba en gris.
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
- [x] Chrome, YouTube, Facebook, WhatsApp y Galería abren desde sus botones dentro del
      kiosco, y el botón Inicio vuelve a AbueloOS.
- [x] Tras reiniciar, AbueloOS arranca solo y el kiosco se reactiva (con reintentos si
      ColorOS tarda en aplicar la lista de paquetes permitidos).
- [x] Wi-Fi conectado y hora sincronizada; ADB reautorizado tras el reinicio.
- [x] Contacto 1 configurado como Eneko (695551819) y perfil “Ines”.
- [ ] Las caras 2 y 3 siguen sin número: se configuran desde el panel familiar.
- [ ] WhatsApp y Facebook piden iniciar sesión de nuevo tras el reset.
- [ ] La nube familiar (Supabase) no se ha configurado; el móvil funciona sin ella.
- [ ] La hora se ajustó por ADB; sin Wi-Fi, Android no la sincroniza solo.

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
