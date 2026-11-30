# GestorPharma

Proyecto final de Aplicativos Móviles. Continúa la aplicación de farmacia con Kotlin, Jetpack Compose, Material 3, Room y Retrofit. Las compras y la administración tienen pantallas y permisos diferentes.

## Cuentas de prueba

| Perfil | Usuario | Contraseña |
|---|---|---|
| Administrador | `admin` | `Farmacia123!` |
| Cliente | `cliente` | `Cliente123!` |

También se puede crear una cuenta desde **Crear una cuenta de cliente**. El registro siempre asigna el perfil Cliente. Cada cuenta conserva su dirección, carrito e historial. Las contraseñas se guardan con PBKDF2 y sal. Al cerrar el proceso se solicita iniciar sesión otra vez; la rotación conserva la sesión.

El administrador tiene **Inicio, Inventario, En línea y Perfil**. No tiene acciones de compra. El cliente tiene **Catálogo, Carrito, Precios y Perfil**, sin acceso a registrar, editar o eliminar productos. Estas restricciones también se comprueban en las operaciones de datos.

## Funciones y prueba rápida

| Función | Pasos |
|---|---|
| Inventario local | Entrar como administrador, abrir **Inventario > Nuevo Producto**, completar el formulario y guardar. El lápiz permite editar y la papelera pide confirmación antes de eliminar. |
| Catálogo remoto | Como administrador, abrir **En línea**. Consultar, registrar, editar y eliminar un producto. Los cambios se guardan realmente en MockAPI. |
| Usar un producto remoto en la tienda | En **En línea**, pulsar **Guardar en inventario**. Se crea una copia local; si ya existe el mismo nombre, se actualizan sus datos conservando la foto. Después aparece en el catálogo del cliente. No se realiza sincronización automática. |
| Compras por usuario | Entrar como cliente, buscar un producto, filtrar por categoría y agregarlo al carrito. Cambiar cantidades y confirmar un pedido. En Perfil se consulta el historial y se cambia la dirección. El pedido es una demostración, sin cobros. |
| Separación de cuentas | Agregar un producto con `cliente`, cerrar sesión y registrar otra cuenta. Su carrito e historial deben estar vacíos. Al volver a `cliente`, sus datos siguen guardados. |
| Estadísticas | Abrir Inventario y revisar los contadores de productos, ofertas y categorías. |
| Segunda API | Como cliente, abrir **Precios**, elegir un medicamento y consultar su equivalente orientativo en USD. Se muestran la tasa, la fecha original del proveedor y si el dato está guardado. El precio de venta permanece en COP. |
| Sensor de luz | En el catálogo del cliente, activar **Lectura adaptable** y cubrir el sensor del teléfono. Por debajo de 40 lux se aplica fondo oscuro y alto contraste; al superar 70 lux se recupera el tema habitual. Si no hay sensor, la aplicación informa y conserva el tema. |
| Cámara | Como administrador, abrir Inventario y pulsar la acción de fotografía de un producto. Conceder el permiso, tomar la foto y aceptarla. Volver al catálogo y comprobar la imagen. Cancelar conserva la fotografía anterior; también se puede quitar con confirmación. |

Nombre obligatorio, precio entero positivo y categoría válida se comprueban en los formularios. Las operaciones remotas muestran carga, errores y reintento; se bloquean envíos repetidos. Las cantidades del carrito se actualizan en una transacción y el pedido se calcula desde los datos guardados, no desde un total recibido de la pantalla.

## APIs

1. **MockAPI, catálogo propio:** `https://6b0da56a895470b8a160a708.mockapi.io/Medicamentos`. Se utiliza GET, POST, PUT y DELETE. El recurso distingue la mayúscula inicial. Los campos son `id`, `nombre`, `descripcion`, `precio` (pesos enteros), `categoria` y `enOferta`. El endpoint está configurado en `app/build.gradle.kts` como `URL_CATALOGO`; no necesita credenciales en la app. Se prepararon diez productos de demostración. La separación de perfiles es local; MockAPI es un servicio académico público y no sustituye un backend de producción con autorización.
2. **[ExchangeRate-API](https://www.exchangerate-api.com/docs/free):** `https://open.er-api.com/v6/latest/USD`. Consulta independiente GET de la tasa USD/COP para comparar precios de referencia. Se conserva la fecha del proveedor y se guarda una copia hasta su siguiente actualización, con un máximo de 24 horas. Si falla una consulta posterior, se informa el error y se conserva el último dato disponible con su fecha.

No se envían usuarios, contraseñas, direcciones ni fotografías a estas APIs.

## Organización

Se mantiene la creación manual de dependencias en `MainActivity` y las Factory de los ViewModel. El flujo es **pantalla Compose → ViewModel → Repository → Room o Retrofit**, con Flow/StateFlow para observar los cambios.

- `model`: medicamentos, categorías, usuarios, roles, pedidos y rutas.
- `data/local`: entidades, DAO y base Room.
- `data/remote`: servicios Retrofit, respuestas y repositorios de las dos APIs.
- `viewmodel`: estados, validaciones de sesión y operaciones de la aplicación.
- `ui/screens` y `ui/components`: pantallas que reciben estados y acciones, formularios y tarjetas reutilizables.
- `dispositivo`: lectura del sensor y manejo de archivos de fotografía.
- `util`: protección de contraseñas.

Room está en la versión 5. Guarda medicamentos, usuarios, carritos por usuario, pedidos, fotos asociadas y el indicador de carga inicial. Las migraciones **1 → 3 → 4 → 5** conservan las instalaciones anteriores. El carrito compartido de las versiones anteriores se conserva bajo `admin`; no se copia a las nuevas cuentas de cliente. Los campos antiguos de imagen se mantienen por compatibilidad.

Las fotos se guardan en archivos privados dentro de `filesDir/fotos_productos` y su URI queda asociada al medicamento en Room. FileProvider permite que la aplicación de cámara escriba la imagen sin exponer el resto de los archivos. El sensor sólo se escucha mientras el catálogo está en primer plano y se detiene al salir.

## Persistencia y casos de error

1. Registrar un producto local, editar otro, eliminar uno y asociar una foto.
2. Entrar como cliente, guardar cantidades en el carrito y confirmar un pedido.
3. Forzar la detención de la aplicación desde los ajustes de Android y abrirla de nuevo.
4. Iniciar sesión con cada cuenta y comprobar sus datos. La foto debe seguir visible, los cambios del inventario deben mantenerse y los usuarios no deben compartir carritos o pedidos.
5. Eliminar todo el inventario y reiniciar: los productos de ejemplo no deben reaparecer.
6. Desactivar Internet y abrir **En línea**: comprobar el error y el botón de reintento. El inventario local y los datos de las cuentas siguen disponibles. En Precios puede consultarse la última tasa guardada con su fecha.
7. Denegar cámara o cancelar una captura: debe mostrarse una explicación y conservarse la foto anterior. En un equipo sin sensor de luz se mantiene el catálogo normal.

Actualizar con la misma firma y `adb install -r` conserva los datos. Desinstalar la aplicación o borrar su almacenamiento los elimina.

## Compilar y ejecutar

Abrir el proyecto en Android Studio y sincronizar Gradle. Se necesita el SDK indicado en el proyecto y Android 7.0/API 24 o superior. Se conservan el catálogo de versiones y el wrapper incluidos.

```powershell
.\gradlew.bat :app:assembleDebug :app:testPruebasUnitTest :app:lintDebug
```

APK instalable: `app/build/outputs/apk/debug/app-debug.apk`.

```powershell
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
adb shell am start -n com.example.sistemafarmacia/.MainActivity
```

Las pruebas del teléfono usan una instalación independiente, **GestorPharma pruebas**, con identificador `com.example.sistemafarmacia.pruebas`. No deben ejecutarse contra la aplicación que contiene datos personales. Gradle puede retirar la instalación de pruebas al terminar; sus datos son temporales.

```powershell
.\gradlew.bat :app:connectedPruebasAndroidTest
```

## Verificación del proyecto final

El 30 de noviembre de 2026 se completaron la compilación del APK y cinco pruebas unitarias de contraseñas. En un Honor NLA-LX3 con Android 15 pasaron las catorce pruebas instrumentadas: tres de navegación y cuentas, siete de persistencia y migraciones, dos de archivos de fotografía y dos de conexión real con las APIs. Las operaciones de prueba en MockAPI eliminan únicamente el registro temporal que crean.

Lint terminó con cero errores y once advertencias. Las pruebas de fotografía comprueban FileProvider, formato y recuperación desde Room; la captura con la cámara y el cambio de iluminación deben demostrarse físicamente siguiendo la tabla de funciones.

## Presentación y referencias

- [Pitch en PDF](presentacion/GestorPharma-pitch.pdf).
- [Pitch editable en PowerPoint](presentacion/GestorPharma-pitch.pptx), con guion en las notas para menos de cinco minutos.
- [SensorLab del profesor](https://github.com/JCEspitia/SensorLab): SensorManager, mediciones y ciclo de vida.
- [TaskFlow del profesor](https://github.com/JCEspitia/TaskFlow): Room, Repository, ViewModel, Factory y consultas Retrofit.
- [ElectroStoreApp del profesor](https://github.com/JCEspitia/ElectroStoreApp): catálogo, categorías, carrito y navegación Compose.
- [Repositorio de SistemaFarmacia](https://github.com/Kratos0996/SistemaFarmacia).

Para la entrega se deben adjuntar el APK, el enlace al repositorio y la presentación. El teléfono debe estar preparado para demostrar las dos cuentas, sensor, cámara, persistencia y operaciones con Internet.
