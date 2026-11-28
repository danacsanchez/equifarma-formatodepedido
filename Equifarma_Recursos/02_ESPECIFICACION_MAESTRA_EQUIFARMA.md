# EQUIFARMA | Sistema Web de Pedidos

**Especificación maestra de producto, reglas de negocio, arquitectura y criterios de aceptación**  
Versión: `1.0` — 23 de noviembre de 2026  
Stack objetivo: **Angular + Spring Boot + PostgreSQL**  
Clientes: vendedores de Equifarma y personal administrador.  
Propósito: captura rápida, validación previa al envío al almacén y exportación **obligatoria a PDF y Excel (.xlsx)** con la estructura **original** de Equifarma.

---

## 0. Cómo usar este documento

Este es el **contrato funcional principal** para Codex y la referencia para validar los diseños de Stitch. El desarrollo debe seguir también `03_PLAN_POR_ETAPAS_CODEX.md`; las imágenes originales se encuentran en `referencias/`.

**Convenciones**:

- **CONFIRMADO POR EL CLIENTE:** dato expresamente indicado en los mensajes o visible en los formatos de pedido.
- **PROPUESTA TÉCNICA:** decisión sugerida para implementar el MVP sin inventar reglas comerciales.
- **PENDIENTE DE VALIDAR:** negocio debe decidir antes de cerrar la etapa implicada.

Si hay diferencias, prevalecen: (1) reglas aprobadas por Equifarma, (2) este documento maestro actualizado, (3) criterios de cada etapa, (4) diseño visual de Stitch. Las **maquetas no modifican las reglas de negocio**.

## 1. Problema actual y objetivo

Equifarma captura pedidos en archivos de Excel. Ocasionalmente los vendedores envían un formato sin nombre de cliente o sin condición/método de pago, y almacén tiene que devolverlo para corregir. Las versiones recientes de Excel han dificultado el buscador de artículos. La empresa aún no cuenta con una base de datos centralizada.

**Resultado deseado:** aplicación web utilizable en computadoras y celulares que permita iniciar sesión, seleccionar únicamente clientes asignados al vendedor, buscar medicamentos por texto, agregar productos manuales cuando no estén catalogados, validar los datos exigidos y **exportar PDF y Excel (.xlsx) con el formato tabular de los ejemplos**.

### 1.1 Objetivos medibles del MVP

1. Ningún pedido puede confirmarse sin cliente válido, condición de pago, modo de envío, al menos un artículo y cantidad positiva. En contado, método de pago obligatorio.
2. Vendedor y fecha se completan desde sesión/servidor, no se dejan a escritura libre.
3. El vendedor ve y usa **solo sus clientes** (en interfaz y API).
4. La búsqueda de artículos por descripción, marca o código es inmediata y evita recorrer el Excel manualmente.
5. Se pueden agregar artículos **fuera de catálogo** sin crear automáticamente un nuevo registro maestro.
6. Un pedido confirmado se guarda en base de datos con su folio y puede exportarse tanto a PDF como a Excel (.xlsx), ambos fieles a la plantilla original.
7. Contraseñas y permisos son gestionados solamente por administradores autorizados.

### 1.2 Fuera de alcance del MVP

Inventario/stock, surtido, facturación fiscal CFDI, cobranza, cálculo de crédito, pagos en línea, integración con ERP, seguimiento de transporte, gestión de lotes por almacén, compra/abastecimiento, envío automático por WhatsApp, importación Excel masiva y editor visual de PDFs. Son extensiones posibles, **no compromisos actuales**. **La exportación XLSX sí es obligatoria en el MVP.**

## 2. Referencia del formato de exportación

**Dos imágenes proporcionadas por Equifarma**, guardadas como `referencias/formato_original_01.png` y `referencias/formato_original_02.png`.

Elementos que deben mantenerse como **estructura de impresión**:

- Encabezado: `FORMATO DE PEDIDO`, fecha y hora, `FOLIO`, `AUTORIZÓ`.
- Identificación: `CLIENTE` con número/nombre, `VENDEDOR`, `MODO DE ENVÍO`.
- Bloque operativo: `CONDICIONES: CONTADO | CRÉDITO`, `FACTURA`, `REMISIÓN`, `HR. RECEPC.`, `HR. CYC.`, `HR. FACT.`.
- Detalles: `CAN`, `CÓDIGO`, `DESCRIPCIÓN`, `MARCA`, `LOTE`, `CAD`, `P. LISTA`, `CANT. SOL.`, `TOTAL`. Las imágenes muestran anchos diferentes y partes parcialmente recortadas; la plantilla definitiva debe revisarse con una impresión real en la etapa de exportación PDF/XLSX.
- Inferior: `OBSERVACIONES`, `SUBTOTAL`, `IVA`, `TOTAL` en amarillo y espacios `SURTIÓ` / `GUARDÓ`.
- Presentación: cuadrícula negra, ancho horizontal, números alineados a la derecha; conservar el aspecto de documento operativo. No insertar filtros de Excel ni botones web.

**Regla clave:** la **pantalla de captura puede ser distinta** (y más cómoda) que la plantilla de exportación; tanto el PDF como el XLSX deben parecerse a las referencias de Excel, no a un dashboard moderno. El Excel debe conservar su formato al abrirse y al imprimirse, con celdas editables, combinaciones, bordes, anchos, estilos, importes y área de impresión.

## 3. Roles y autorizaciones

| Función | ADMIN | VENDEDOR | ALMACÉN (futuro) |
|---|---:|---:|---:|
| Iniciar sesión | Sí | Sí | No en MVP |
| Crear/editar usuarios y restablecer acceso | Sí | No | No |
| Crear/editar vendedores | Sí | No | No |
| Alta/edición de clientes y asignaciones | Sí | No | No |
| Alta/edición de medicamentos y precios | Sí | No | No |
| Ver pedidos de todos los vendedores | Sí | No | No |
| Ver/crear/editar sus propios pedidos | Sí, con trazabilidad | Sí | No |
| Confirmar pedidos | Según permisos, con trazabilidad | Sí, solo propios | No |
| Descargar PDF y Excel (.xlsx) | Sí | Sí, solo propios | No en MVP |

**Nota sobre «usuarios»:** el cliente indicó que Jorge y Óscar deben poder cambiar credenciales cuando un vendedor se retire. La interpretación es **administradores gestionan cuentas de todos**, no que solo administradores puedan iniciar sesión. Vendedores **sí necesitan una cuenta** para iniciar sesión.

Un usuario administrador se entrega mediante aprovisionamiento seguro; no habrá alta pública ni contraseñas incorporadas al repositorio.

## 4. Reglas de negocio

### RN-01 — Vendedor autenticado

- El servidor identifica al usuario activo y su `vendedor_id`; Angular muestra el nombre de vendedor como solo lectura.
- Nunca confiar en un `vendedorId` enviado por frontend al crear pedidos.
- ADMIN puede crear un pedido por otro vendedor solamente si el flujo de negocio lo habilita expresamente y se registra quién lo hizo; por defecto, crea como vendedor propio si lo tiene asociado.

### RN-02 — Clientes asignados

- El selector de cliente busca por **ID/número** o nombre.
- En sesiones VENDEDOR solo devuelve clientes con `clientes.vendedor_id = vendedor autenticado` y estado ACTIVO.
- Backend valida el mismo vínculo al guardar/confirmar; modificar el HTTP a mano no permite elegir otro cliente.
- Un vendedor no puede consultar pedidos ajenos por ID ni descargar sus archivos PDF/XLSX.
- ADMIN puede mantener clientes y reasignarlos con auditabilidad.

### RN-03 — Condición y método de pago

- `condicion_pago`: `CONTADO` o `CREDITO`; selección **obligatoria** al confirmar.
- Si `CONTADO`: `metodo_pago_id` obligatorio, activo y perteneciente a una de estas **cinco opciones**: EFECTIVO, TRANSFERENCIA, TARJETA_DEBITO, TARJETA_CREDITO, CHEQUE.
- Si `CREDITO`: `metodo_pago_id = NULL` y el backend **rechaza** cualquier valor distinto de `NULL` (o lo normaliza limpiándolo, de forma consistente y con prueba).
- Al cambiar de contado a crédito, la interfaz debe borrar el método anterior.
- `clientes.credito_habilitado` es **informativo** hasta que Equifarma establezca una regla de autorización; no bloquear crédito automáticamente.

### RN-04 — Datos generales

- `modo_envio`: texto libre, obligatorio al confirmar (trim, largo máximo configurable, p. ej. 150). No catálogo cerrado.
- `fecha_creacion` y `fecha_confirmacion`: generadas en servidor, almacenadas con zona horaria de forma coherente; PDF/XLSX en hora local operativa definida por Equifarma.
- `folio`: único, generado por servidor **al confirmar**; no editable. Propuesta: `PED-2026-000001` con secuencia persistente/transaccional (formato exacto pendiente de aprobar).
- `autoriza`, `factura/remision` y horas operativas: **no están definidos como obligatorios** para vendedores; reservarlos vacíos en PDF/XLSX hasta validar su flujo.

### RN-05 — Catálogo

- Cada artículo catalogado tiene **ID interno** no reutilizable.
- Obligatorios de administración: `descripcion`, `marca`.
- Opcionales: `codigo_barras` (no siempre presente), `lote`, `caducidad`, `precio_lista`.
- **PROPUESTA TÉCNICA:** añadir `tipo_iva`/`tasa_iva` configurable por artículo para poder calcular correctamente los totales; no asignar 16 % universal por defecto.
- El artículo puede estar activo/inactivo. Inactivo no aparece en nuevas búsquedas, pero permanece en el historial de pedidos.
- Para artículos de oferta/regalo con metadatos precargados, copiar todos los datos disponibles al renglón del pedido. **PENDIENTE DE VALIDAR:** quién autoriza precios especiales/importe cero y si existe precio distinto del precio lista.

### RN-06 — Renglones del pedido

- Se admite tanto `CATALOGO` como `LIBRE` (solicitado no catalogado).
- `CATALOGO`: se selecciona desde el buscador; se copian descripción, marca, código, lote, caducidad, precio y configuración de IVA **como snapshot** al pedido; no depender del catálogo para reimprimir pedidos históricos.
- `LIBRE`: descripción libre obligatoria; `medicamento_id = NULL`; marca opcional si se desconoce. El sistema **no da de alta** el artículo maestro al guardar.
- `cantidad_solicitada`: número entero mayor que cero; al menos un renglón al confirmar. **PENDIENTE DE VALIDAR:** si se venden fracciones/unidades distintas; inicialmente piezas enteras.
- `precio_unitario`: puede ser `NULL`, porque el cliente indicó que el precio en catálogo es opcional y existen solicitudes no catalogadas. Un precio igual a `0.00` es distinto a «desconocido» y requiere tratamiento visible de regalo/oferta.
- `subtotal_linea = cantidad × precio_unitario` solo cuando hay precio; cálculo definitivo en servidor con `BigDecimal`.
- El vendedor no puede inventar o modificar precio por defecto; los valores de lista los suministra el catálogo. Precios libres o descuentos requieren autorización/política pendiente de negocio.

### RN-07 — Impuestos, subtotales y total

- No es válido calcular IVA como 16 % del subtotal completo. Las **capturas originales muestran importes IVA pequeños frente a subtotales altos**, por lo que puede haber renglones con tratamiento fiscal diferente.
- **PROPUESTA:** `tipo_iva` por artículo/renglón (`TASA_0`, `EXENTO`, `TASA_16`, `PENDIENTE`); se calcula por línea y se suma con estrategia de redondeo definida en backend (dos decimales por línea, `HALF_UP`, sujeto a validación contable).
- **Solo mostrar total definitivo** si todos los renglones tienen un precio definido y tratamiento fiscal suficiente. Si falta alguno: interfaz y exportaciones PDF/XLSX muestran `PENDIENTE` en totales (sin reemplazarlo por un total parcial que parezca definitivo); las líneas conocidas pueden mostrar sus importes.
- **No bloquear la confirmación solo por un precio o un IVA pendiente** hasta que el negocio decida lo contrario: el formato puede servir para solicitudes que el almacén/administración completa. Dejar indicador `importe_pendiente = true` claramente visible.
- Si Equifarma exige que todo pedido enviado lleve importe final, activar después una regla configurable de «precios/impuestos obligatorios al confirmar»; **no añadirla sin aprobar**.
- Tipo de importe: MXN, `DECIMAL(14,2)` para precios/importes; nunca `float`/`double` para dinero.

### RN-08 — Observaciones

- Campo **opcional** (`NULL` o cadena vacía, ambos admisibles).
- Al iniciar un pedido nuevo, precargar sugerencia: **`FACTURAS MENORES A $2,000.00`**.
- Se puede editar, sustituir o borrar; tras borrar NO se restablece de manera automática al cambiar otros campos o recargar un borrador.
- La observación de muestra no debe reinterpretarse como regla de impuestos, ni imponerse por un monto.

### RN-09 — Borrador, confirmación y exportaciones PDF/XLSX

- `BORRADOR`: puede tener datos incompletos y no tiene folio definitivo. Guardar con validaciones básicas de tipo/rango y sin perder información.
- `CONFIRMADO`: reglas RN-01 a RN-06 de obligatoriedad satisfechas; folio y fecha de confirmación asignados de forma atómica.
- `CANCELADO`: solo con permiso y motivo; jamás borrar físicamente pedidos confirmados.
- Solo pedidos **confirmados** se exportan como documento operativo oficial en PDF o XLSX. Si se implementa vista previa de borrador, marca de agua **BORRADOR — NO ENVIAR**.
- PDF y Excel (.xlsx) se generan en backend con los mismos datos persistidos/snapshots, no con HTML improvisado del DOM ni una captura de pantalla. XLSX debe usar celdas y estilos nativos (por ejemplo Apache POI), manteniendo columnas, merges y configuración de impresión.
- Se registran eventos mínimos (creación, confirmación, cancelación, cambios de catálogos y credenciales).

## 5. Matriz de validación de formulario

| Campo | Borrador | Confirmación | Responsable | Mensaje sugerido |
|---|---|---|---|---|
| Cliente | Puede faltar | **Obligatorio** y asignado al vendedor | Vendedor | Selecciona un cliente válido |
| Vendedor | Automático | **Obligatorio** por sesión | Sistema | Sesión sin vendedor asignado |
| Condición de pago | Puede faltar | **Obligatorio** | Vendedor | Elige contado o crédito |
| Método de pago | Opcional | **Obligatorio si contado**; vacío si crédito | Vendedor | Selecciona el método de pago |
| Modo de envío | Puede faltar | **Obligatorio** | Vendedor | Indica el modo de envío |
| Artículos | Puede estar vacío | **Mínimo 1** | Vendedor | Agrega al menos un artículo |
| Descripción artículo libre | Puede faltar en fila no guardada | **Obligatoria** en LIBRE | Vendedor | Escribe la descripción |
| Marca artículo catálogo | Valor del catálogo | **Obligatoria** en CATALOGO | Sistema | Verifica marca del catálogo |
| Cantidad | Puede faltar en fila incompleta | **Entero positivo** | Vendedor | La cantidad debe ser mayor a cero |
| Código de barras, lote, caducidad | Opcionales | **Opcionales** | Almacén / catálogo | — |
| Precio e IVA | Opcionales | Pendiente permitido con aviso | Catálogo / autorizados | Importe pendiente de definir |
| Observaciones | Opcionales | **Opcionales** | Vendedor | — |
| Datos de almacén (surtió, guardó, horas) | No exigidos | No exigidos | Almacén | — |

**Validar dos veces**: Angular guía de inmediato, Spring Boot aplica la decisión real antes de confirmar. No confiar en `required` de HTML.

## 6. Pantallas y experiencia de uso

1. **Login**: usuario/contraseña, recuperación o restablecimiento por administrador; sin registro público.
2. **Mis pedidos**: tabla en desktop; tarjetas en móvil; paginación, búsqueda, filtros, estados y acciones según permiso.
3. **Crear/editar pedido**: cliente con autocomplete por número/nombre; pago condicional; modo de envío libre; buscador de artículo; filas repetibles; artículo manual; cantidad; observaciones; resumen; guardar borrador; confirmar.
4. **Detalle/vista previa**: representación fiel al formato original y botones Descargar PDF y Descargar Excel. En móvil, permitir vista de documento horizontal con zoom/descarga; no forzar la captura horizontal.
5. **Clientes (admin)**: CRUD, búsqueda y asignación de vendedor, desactivación lógica.
6. **Medicamentos (admin)**: CRUD, búsqueda, precios y clasificación de IVA; importación futura.
7. **Usuarios y vendedores (admin)**: CRUD limitado, roles, cambio/reinicio de contraseña, activo/inactivo.

**Prioridades móviles:** completar todo el formulario desde ancho 360–390 px; una tarjeta por renglón de pedido; footer fijo con acciones primarias sin tapar contenido; navegación por teclado en desktop.

## 7. Modelo de datos propuesto (PostgreSQL)

Todas las tablas incluyen `created_at`, `updated_at` cuando aplique; nombres físicos en `snake_case`. Todas las contraseñas son hashes robustos, nunca texto claro. Campos de referencia deben preservar consistencia referencial.

### 7.1 Tablas de MVP

| Tabla | Campos principales | Relaciones/observaciones |
|---|---|---|
| `vendedores` | `id PK`, `nombre`, `activo` | Un vendedor tiene N clientes y N pedidos |
| `usuarios` | `id PK`, `nombre`, `username UNIQUE`, `password_hash`, `rol ADMIN/VENDEDOR`, `vendedor_id FK NULL`, `activo` | VENDEDOR debe tener `vendedor_id`; ADMIN puede no tenerlo |
| `clientes` | `id PK`, `nombre`, `rfc NULL`, `credito_habilitado NULL`, `vendedor_id FK`, `activo` | Se filtran por vendedor autenticado |
| `medicamentos` | `id PK`, `codigo_barras NULL`, `descripcion`, `marca`, `lote NULL`, `caducidad NULL`, `precio_lista NULL`, `tipo_iva NULL`, `activo` | Opcionales salvo descripción y marca. Barcode: almacenar como texto, preservar ceros |
| `metodos_pago` | `id PK`, `codigo UNIQUE`, `nombre`, `activo` | Solo 5 métodos de CONTADO; tabla semilla |
| `pedidos` | `id PK`, `folio UNIQUE NULL`, `vendedor_id FK`, `cliente_id FK NULL`, `condicion_pago NULL`, `metodo_pago_id FK NULL`, `modo_envio NULL`, `observaciones NULL`, `estado`, `fecha_confirmacion NULL`, `subtotal NULL`, `iva NULL`, `total NULL`, `importe_pendiente` | `folio` solo en confirmado; snapshots opcionales de nombre de cliente/vendedor para impresión histórica |
| `pedido_detalles` | `id PK`, `pedido_id FK`, `orden`, `tipo_origen CATALOGO/LIBRE`, `medicamento_id FK NULL`, `descripcion`, `marca NULL`, `codigo_barras NULL`, `lote NULL`, `caducidad NULL`, `cantidad`, `precio_unitario NULL`, `tipo_iva NULL`, `importe_linea NULL`, `iva_linea NULL` | Valores snapshot. Restricción de relación según origen |
| `auditoria_eventos` | `id PK`, `actor_usuario_id FK`, `tipo_evento`, `entidad`, `entidad_id`, `fecha`, `detalles_sanitizados` | Sin passwords, tokens ni información sensible innecesaria |

### 7.2 Índices y restricciones

- `usuarios(username) UNIQUE`; `metodos_pago(codigo) UNIQUE`; `pedidos(folio) UNIQUE` cuando no nulo; `pedido_detalles(pedido_id, orden)`.
- `clientes(vendedor_id, activo, nombre)` y `pedidos(vendedor_id, fecha_creacion DESC)` para seguridad/búsquedas.
- `medicamentos(descripcion)`, `medicamentos(marca)`, `medicamentos(codigo_barras)`; búsqueda combinada `ILIKE` en MVP; usar `unaccent`/`pg_trgm` **solo si** las mediciones lo justifican y la extensión está disponible.
- `CHECK cantidad > 0` para detalles confirmables, `CHECK precio_unitario >= 0 OR IS NULL`, `CHECK subtotal >= 0 OR IS NULL`.
- `CHECK` del estado y tipo origen, más constraints/tipo enums SQL o `VARCHAR` con validación para migraciones seguras.
- Borradores incompletos no deben tener detalle de cantidad nula persistido si la tabla exige cantidad; mantener la edición de renglón incompleto en cliente hasta que pueda persistirse o modelar cuidadosamente estado incompleto. **PROPUESTA:** solo persistir renglones con descripción y cantidad válidas; guardar el resto del borrador general.
- **No eliminar en cascada** clientes/medicamentos usados; desactivación lógica. En detalles, mantener snapshot aunque el artículo se desactive.

### 7.3 Semillas

- `metodos_pago`: `EFECTIVO`, `TRANSFERENCIA`, `TARJETA_DEBITO`, `TARJETA_CREDITO`, `CHEQUE`.
- Un usuario ADMIN inicial mediante variable/secreto de despliegue, forzando cambio de credenciales.
- Datos ficticios exclusivamente para desarrollo y pruebas: `Vendedor Ejemplo`, `Cliente Demo`, `Medicamento Demo`. **No ingresar información de las imágenes como datos reales sin consentimiento y revisión.**

### 7.4 Normalización y escalabilidad

El modelo simplifica la asignación a **un vendedor por cliente**, según requerimiento. Si se confirma la necesidad de múltiples vendedores por cliente, migrar a `cliente_vendedores(cliente_id, vendedor_id, activo)`; no agregar complejidad sin necesidad.

## 8. Arquitectura sugerida

```text
[Angular SPA (responsive)]
          |
          | HTTPS + cookie segura /api
          v
[Spring Boot REST + Spring Security]
     |         |         |
  Auth/RBAC  Pedidos    Catálogos
     |         |         |
     +---------+---------+
               |
      [Servicio de dominio]
         /            \
[PostgreSQL+Flyway]  [Generador PDF/XLSX]
                          |
                   Archivo descargable
                          |
                       Almacén
```

### 8.1 Tecnologías de referencia

- **Frontend:** Angular con TypeScript, formularios reactivos tipados, lazy-loaded routes, componentes reutilizables, controles de accesibilidad y pruebas de componentes. CSS adaptable a móvil.
- **Backend:** Java 21 LTS, Spring Boot (versión estable compatible con Java y dependencias elegidas al iniciar), Spring Web, Validation, Security, Spring Data JPA, Flyway, OpenAPI opcional, JUnit/MockMvc/Testcontainers para pruebas.
- **BD:** PostgreSQL, índices y migraciones versionadas con Flyway. Desarrollo local vía Docker Compose.
- **Autenticación:** para un proyecto pequeño con UI/API del mismo origen, sesión de servidor con cookie **HttpOnly, Secure (en HTTPS), SameSite** y protección **CSRF**; cerrar sesión/invalidez de sesiones al desactivar usuario. No guardar tokens ni contraseñas en `localStorage`.
- **Exportación PDF/XLSX:** generador backend de plantilla fija horizontal para PDF (p. ej., OpenPDF o PDFBox) y hoja Excel nativa con Apache POI. Ambas salidas comparten datos y cálculos; el HTML de la pantalla **no** es el diseño fuente de los archivos.
- **Infraestructura:** producción bajo un solo dominio con HTTPS y proxy inverso; `/api` dirigido a Spring; base de datos no expuesta públicamente; backups y secretos separados del repositorio.

### 8.2 Estructura orientativa de repositorio

```text
equifarma/
  frontend/            # Angular
  backend/             # Spring Boot
    src/main/java/.../
      auth/
      usuarios/
      vendedores/
      clientes/
      medicamentos/
      pedidos/
      exportacion/  # PDF + XLSX
      auditoria/
    src/main/resources/db/migration/
  docs/
    01_PROMPT_STITCH_EQUIFARMA.md
    02_ESPECIFICACION_MAESTRA_EQUIFARMA.md
    03_PLAN_POR_ETAPAS_CODEX.md
    DIAGRAMAS_EQUIFARMA.pdf
    referencias/
  docker-compose.yml
  .env.example
  README.md
```

## 9. Contratos de API orientativos

Base `/api/v1`; paginación en listados y formato uniforme de errores `{code, message, fieldErrors, traceId}`. Verificar autorización en TODOS los endpoints. El frontend nunca determina el vendedor efectivo a través de un campo libre.

| Método | Endpoint | Acceso | Propósito |
|---|---|---|---|
| `POST` | `/auth/login` | Público con controles | Iniciar sesión; establecer cookie segura |
| `POST` | `/auth/logout` | Autenticado | Cerrar sesión |
| `GET` | `/auth/me` | Autenticado | Usuario, rol y vendedor |
| `GET` | `/clientes?query=&page=` | Auth | Vendedor: solo asignados; admin: todos |
| `GET` | `/medicamentos?query=&page=` | Auth | Buscar por descripción/marca/código |
| `GET` | `/metodos-pago` | Auth | Cinco métodos activos |
| `GET` | `/pedidos?estado=&page=` | Auth | Propios o todos según rol |
| `POST` | `/pedidos` | Vendedor | Crear borrador |
| `GET` | `/pedidos/{id}` | Propietario/admin | Detalle |
| `PUT` | `/pedidos/{id}` | Propietario/admin | Editar borrador |
| `POST` | `/pedidos/{id}/confirmar` | Propietario/admin | Validar y asignar folio transaccional |
| `GET` | `/pedidos/{id}/pdf` | Propietario/admin | PDF de pedido confirmado |
| `GET` | `/pedidos/{id}/excel` | Propietario/admin | Excel (.xlsx) de pedido confirmado |
| `POST` | `/pedidos/{id}/cancelar` | Permiso definido | Cancelar con motivo |
| `POST/PUT` | `/admin/clientes` y `/{id}` | Admin | CRUD y asignación |
| `POST/PUT` | `/admin/medicamentos` y `/{id}` | Admin | CRUD catálogo |
| `POST/PUT` | `/admin/vendedores` y `/{id}` | Admin | CRUD vendedores |
| `POST/PUT` | `/admin/usuarios` y `/{id}` | Admin | Gestión accesos |
| `POST` | `/admin/usuarios/{id}/reset-password` | Admin | Restablecimiento seguro |

**Ejemplo de cuerpo para guardar borrador** (el backend obtiene el vendedor por sesión):

```json
{
  "clienteId": 144,
  "condicionPago": "CONTADO",
  "metodoPagoId": 2,
  "modoEnvio": "REPARTIDOR",
  "observaciones": "FACTURAS MENORES A $2,000.00",
  "detalles": [
    { "tipoOrigen": "CATALOGO", "medicamentoId": 37, "cantidad": 2 },
    { "tipoOrigen": "LIBRE", "descripcion": "ARTÍCULO SOLICITADO POR EL CLIENTE", "marca": null, "cantidad": 1 }
  ]
}
```

**No enviar precios oficiales ni tasa de IVA para artículos de catálogo desde el cliente como valores de autoridad**: Spring resuelve y guarda el snapshot desde BD. Para artículo libre los precios se dejan `NULL` a menos que exista un flujo autorizado.

## 10. Casos de uso principales

**CU-01 Crear pedido válido:** vendedor inicia sesión → nuevo pedido → busca y selecciona cliente propio → contado y método o crédito → modo de envío → busca artículos y/o escribe artículo libre → indica cantidad → guarda/valida → confirma → backend valida de nuevo → folio → vista de formato → descarga PDF o Excel → almacén recibe documento.

**CU-02 Error de pago:** vendedor elige CONTADO sin método → la interfaz resalta «Método de pago» → backend rechaza confirmar con código de negocio `PAYMENT_METHOD_REQUIRED` → pedido queda BORRADOR.

**CU-03 Cliente ajeno:** vendedor manipula request con ID de un cliente de otro vendedor → backend rechaza con respuesta apropiada sin revelar información ajena.

**CU-04 Artículo no catalogado:** selector → «Agregar no catalogado» → descripción/cantidad → pedido válido si los demás datos están completos → PDF y XLSX imprimen/muestran descripción y valores desconocidos en blanco; si falta precio/IVA, los totales aparecen PENDIENTE.

**CU-05 Cambio a crédito:** selector CONTADO+transferencia → cambia a CRÉDITO → método se limpia → confirmación no exige método; PDF y XLSX marcan únicamente CRÉDITO.

**CU-06 Reimpresión histórica:** admin actualiza precio del catálogo → PDF y XLSX de pedido anterior conservan el precio snapshot original y el importe original (si existía).

## 11. Entregables PDF y Excel (contrato visual y técnico)

1. Formato horizontal, dimensiones y márgenes acordados en prueba de impresión real (propuesta inicial: A4 apaisado o carta apaisada; priorizar legibilidad). Reproducir proporciones/bloques de las capturas.
2. Título, fecha/hora, folio, autorización, cliente con código, vendedor, modo de envío, selección de contado/crédito; conservar casillas y campos operativos.
3. Tabla con las **nueve columnas** de los ejemplos, alineaciones y bordes; descripción envolvente sin truncar, importes MXN con dos decimales, guiones o blancos cuando no haya dato.
4. Observaciones reales del pedido; si se borraron, bloque sin texto. Pie con subtotal/IVA/total amarillo o `PENDIENTE` si el importe no es final.
5. Página 2+: repetir título abreviado, folio, encabezados de columnas y paginación; totales solo en la última página.
6. Descargar como `Equifarma_Pedido_<FOLIO>.pdf` con `Content-Type: application/pdf` y `Content-Disposition: attachment`; no exponer rutas internas de archivos.
7. **Prueba de regresión visual** comparando PDF renderizado con las dos capturas originales y lista de elementos obligatorios. Verificaciones de texto, montos, selección de pago, desbordamiento y saltos de página.
8. **Excel (.xlsx) obligatorio desde el MVP:** generar una hoja de cálculo real en backend mediante Apache POI, desde una plantilla de celdas y estilos nativos. Conservar encabezado, nueve columnas, datos del pedido, bordes, filas y columnas dimensionadas, celdas combinadas, formatos numéricos MXN, observaciones, casillas de pago y TOTAL amarillo. No usar captura de pantalla ni HTML renombrado como .xlsx.
9. Configurar orientación horizontal, márgenes, escala/ajuste y área de impresión para que al imprimir desde Excel conserve el mismo formato. El archivo debe poder abrirse en Microsoft Excel y LibreOffice sin reparaciones, con celdas utilizables. Para descripciones largas, ajustar filas y configuración de impresión sin perder información.
10. Descargar como `Equifarma_Pedido_<FOLIO>.xlsx`, `Content-Type: application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` y `Content-Disposition: attachment`. Aplicar exactamente las mismas comprobaciones de propietario/admin y estado confirmado que al PDF.
11. **Pruebas de paridad PDF/XLSX:** comparar cliente, vendedor, folio, condición y método de pago, cantidades, precios, impuestos, totales, observaciones y artículos sin catálogo. Verificar apertura del XLSX, estructura de celdas y vista de impresión.

## 12. Seguridad, datos y operación

- Password hash BCrypt/Argon2 mediante Spring Security, sin exponerlo en DTOs, logs, audit trail o mensajes.
- RBAC en controladores y servicio; restringir clientes/pedidos por vendedor en consultas SQL, no únicamente en filtros Angular.
- Validar y limitar cadenas libres; escapado de salida en HTML, contenido no ejecutable en PDF, límite de páginas/ítems/archivos.
- Rate limiting/bloqueo temporal para login, registro mínimo de intentos, cierre de sesión, protección CSRF y anti-IDOR.
- Consultas paginadas; evitar traer todo el catálogo al navegador. Debounce del buscador y cancelación de búsquedas anteriores.
- Base de datos con usuario de mínimos privilegios; backup probado, migraciones versionadas, secretos por variables de entorno.
- Retención y uso de RFC/datos personales según políticas de Equifarma; los ejemplos con nombres reales **no** deben convertirse en fixtures públicos.
- Auditoría operativa: quién creó, confirmó, canceló y descargó; qué administrador reasignó cliente o restableció acceso.

## 13. Pruebas de aceptación obligatorias

| ID | Prueba | Resultado esperado |
|---|---|---|
| AT-01 | Confirmar sin cliente | No confirma, error visible y backend valida |
| AT-02 | Confirmar contado sin método | No confirma, error específico |
| AT-03 | Confirmar crédito sin método | Confirma si resto válido |
| AT-04 | Cambiar contado con método a crédito | Método eliminado, no persiste uno inválido |
| AT-05 | Vendedor busca ID de cliente ajeno | No aparece en búsqueda ni se acepta en API |
| AT-06 | Seleccionar artículo catalogado | Snapshot de descripción, marca y metadatos completos cuando existan |
| AT-07 | Artículo fuera de catálogo | Puede escribirse, persistirse en detalle y exportarse sin alta automática de catálogo |
| AT-08 | Observaciones borradas | Permanece vacío tras guardar y reabrir |
| AT-09 | Guardar borrador parcial | Funciona sin folio definitivo; no se puede exportar como PDF ni XLSX oficial |
| AT-10 | Confirmar un pedido | Folio único e inmutable, fecha servidor |
| AT-11 | Dos confirmaciones simultáneas | Folios diferentes, no duplicados |
| AT-12 | Reimpresión tras cambio de precio catálogo | PDF/XLSX históricos no cambian |
| AT-13 | Falta precio o régimen IVA | Se señala PENDIENTE, no se inventa total |
| AT-14 | IVA mixto por renglón | Total = subtotal + impuestos calculados correctamente |
| AT-15 | PDF con 1 artículo, muchos artículos y texto largo | No hay cortes ni texto superpuesto, estructura original visible |
| AT-16 | Pantalla en ancho 375 px | Creación completa sin scroll horizontal de formulario |
| AT-17 | Vendedor intenta ver `/pedidos/otro/pdf` | 403/404 seguro, sin documento ajeno |
| AT-18 | Desactivar vendedor | No permite nuevas sesiones; datos históricos permanecen |
| AT-19 | Admin cambia contraseña | Contraseña anterior deja de funcionar, no se revela el hash |
| AT-20 | Cancelación | Pedido confirmado no se borra y permanece auditable |
| AT-21 | Descargar Excel de pedido confirmado | XLSX válido, editable y fiel al formato original: encabezados, columnas, bordes, totales amarillos, área de impresión |
| AT-22 | Paridad de PDF/Excel | Mismo folio, cliente, vendedor, renglones, cantidades y cálculos (o PENDIENTE cuando corresponda) |
| AT-23 | Vendedor intenta descargar Excel ajeno o Excel de borrador | 403/404 seguro o rechazo por estado; nunca se filtran pedidos ajenos |

## 14. Decisiones pendientes con Equifarma

> No bloquear la arquitectura por estas dudas; documentar y mantener una opción conservadora hasta que la empresa la apruebe.

| Prioridad | Pregunta | Propuesta por defecto |
|---|---|---|
| **Alta** | ¿Una solicitud sin precio o sin dato fiscal puede enviarse al almacén? | Sí, con `PENDIENTE` muy visible; no inventar total |
| **Alta** | ¿Qué regla define IVA 0 %, exento o 16 % por artículo? ¿Existe información fiscal en el Excel? | Clasificación por artículo configurada por admin; nada universal |
| **Alta** | ¿Cuál es el tamaño de impresión y se requiere idéntica plantilla/celdas? | Comenzar A4 horizontal; cotejar contra impresión de empresa |
| **Media** | ¿Condición de crédito depende de permiso del cliente? | Campo informativo, no restringir por ahora |
| **Media** | ¿Quién puede modificar precio/descuento u otorgar regalos? | Solo admins, o flujo posterior autorizable |
| **Media** | ¿Quién y cuándo llena `AUTORIZÓ`, `FACTURA`, `REMISIÓN`, tiempos, `SURTIÓ` y `GUARDÓ`? | Reservar campos sin validar en MVP |
| **Media** | ¿Folio necesita estructura específica de Equifarma? | `PED-año-secuencia` transaccional |
| **Baja** | ¿Clientes pueden pertenecer a más de un vendedor? | Un vendedor por cliente |
| **Baja** | ¿Cantidad admite decimales o cajas? | Piezas enteras |
| **Baja** | ¿Se necesita **importar** catálogos desde Excel desde la primera versión? | No; la importación queda opcional. **La exportación XLSX es obligatoria junto al PDF.** |

## 15. Definición global de terminado (DoD)

- Código Angular + Spring ejecutable desde README con Docker Compose para BD; migrations funcionan en instalación limpia.
- Frontend responsive, búsquedas paginadas, autenticación, permisos, admin catálogos/clientes, captura y confirmación de pedido.
- Validación real en backend: al menos AT-01 a AT-23 implementadas según alcance y decisiones aprobadas.
- PDF y Excel (.xlsx) preservan orden y bloques de los ejemplos, se pueden imprimir y volver a descargar; XLSX conserva celdas editables y formato de impresión.
- Sin contraseñas en claro, sin CORS abierto indiscriminado, sin consultas a clientes ajenos, sin números inventados en totales.
- Variables de entorno documentadas, pruebas automatizadas, scripts de backup y guía breve para vendedores y administradores.

---

**Regla para Codex:** antes de escribir código de una etapa, leer este archivo y las pruebas de aceptación pertinentes; ante una duda que cambie el negocio, no inventar requisitos: documentar en `docs/DECISIONES_PENDIENTES.md`, adoptar el valor por defecto indicado y continuar solo hasta donde sea seguro.
