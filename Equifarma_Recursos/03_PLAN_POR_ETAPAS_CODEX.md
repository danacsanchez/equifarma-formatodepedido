# Equifarma — Plan de implementación incremental con Codex

**Hoja de ruta operativa**: construir Angular + Spring Boot + PostgreSQL **por etapas verificables**, sin programar todo de golpe.  
Versión: 1.0 | 23/11/2026  
Fuente de verdad: `02_ESPECIFICACION_MAESTRA_EQUIFARMA.md`  
Apoyo visual: `01_PROMPT_STITCH_EQUIFARMA.md` y `referencias/formato_original_01.png`, `formato_original_02.png`.  
Diagramas: `DIAGRAMAS_EQUIFARMA.pdf`.

## 0. Protocolo para colaborar con Codex

1. Crea un repositorio `equifarma` y añade `docs/` con los entregables de este paquete, incluidas las dos capturas originales; deja tu código en `frontend/` y `backend/`.
2. Inicia **una conversación/tarea de Codex por etapa**. Copia el prompt correspondiente de este archivo. Para empezar cada etapa, incluye: «Lee primero `docs/02_ESPECIFICACION_MAESTRA_EQUIFARMA.md` y las fases ya completadas».
3. **No aceptes una fase** si el código no compila, los tests de esa fase no pasan o está roto lo implementado antes.
4. Pide a Codex un resumen final: archivos creados, decisiones tomadas, comandos ejecutados, evidencia de pruebas, pendientes y siguiente etapa.
5. Registra cada finalización en `docs/PROGRESO.md` con estado `NO INICIADA / EN CURSO / TERMINADA` y criterios verificados. Los `TODO` o mocks NO cuentan como completado.
6. Mantén `docs/DECISIONES_PENDIENTES.md` para dudas de Equifarma; sigue los supuestos conservadores del documento maestro sin introducir reglas no validadas.
7. Usa ramas o commits pequeños por etapa (`feat/fase-03-catalogos`, etc.). Revisa las migraciones antes de aplicar cambios a una base productiva.
8. Nunca pegues credenciales reales, datos de clientes reales, tokens ni RFCs privados en prompts o commits.

### Instrucción global que conviene repetir al inicio de cada prompt

```text
Actúa como desarrollador senior full-stack de un sistema pequeño de pedidos
para Equifarma. Lee obligatoriamente docs/02_ESPECIFICACION_MAESTRA_EQUIFARMA.md,
docs/03_PLAN_POR_ETAPAS_CODEX.md y docs/PROGRESO.md antes de modificar código.
Respeta Angular + Spring Boot + PostgreSQL, seguridad por rol y filtros por
vendedor, validación server-side y exportación obligatoria PDF + Excel (.xlsx) fiel a las capturas.
Implementa SOLO la etapa que te pido. No inventes reglas de negocio;
si hay huecos, anótalos en docs/DECISIONES_PENDIENTES.md.
Entrega código real, migraciones y pruebas, no pseudocódigo. Ejecuta los
comandos de compilación/test disponibles y explica resultados. Antes de terminar,
actualiza docs/PROGRESO.md con los criterios cumplidos y pendientes.
No avances a la siguiente etapa sin que yo lo solicite.
```

## Mapa de dependencias

```text
ETAPA 0 Fundación
    |
    v
ETAPA 1 Base de datos -----------+
    |                             |
    v                             |
ETAPA 2 Login y seguridad        |
    |                             |
    v                             |
ETAPA 3 Admin y catálogos        |
    |                             |
    v                             |
ETAPA 4 Búsquedas -------+       |
    |                    |       |
    v                    v       |
ETAPA 5 Motor de pedidos <-------+
    |
    v
ETAPA 6 Angular captura
    |
    v
ETAPA 7 PDF + Excel fieles al original
    |
    v
ETAPA 8 QA integral y despliegue
    |
    +------> ETAPA 9 Importación de catálogos (OPCIONAL)
```

---

## ETAPA 0 — Inicialización y arquitectura

**Meta:** levantar frontend, backend y PostgreSQL desde cero, con estructura limpia y conexión comprobable.

**Implementar**

- Repositorio `frontend/` (Angular con TypeScript y routing) y `backend/` (Spring Boot con Java 21).
- Dependencias mínimas: Spring Web, Security, Validation, JPA, PostgreSQL, Flyway y pruebas; frontend formularios reactivos, rutas y pruebas base.
- `docker-compose.yml` para PostgreSQL local (opcional contenedor backend/frontend al principio).
- `.env.example`, `.gitignore`, configuración por perfiles dev/test/prod, README con comandos para instalar y ejecutar.
- Proxy local de Angular `/api` → Spring, error estándar JSON, endpoint de salud `/actuator/health` con exposición controlada o `/api/health`.
- Arquitectura modular por dominio y configuración de estilo/checks.

**Criterios de aceptación:** Angular compila y abre; backend inicia sin errores; PostgreSQL inicia en Docker; conexión verificada; no hay passwords reales versionados.

**Prompt para Codex**

```text
Ejecuta la ETAPA 0 del plan. Construye el monorepo Angular + Spring Boot +
PostgreSQL desde cero siguiendo el documento maestro. Prioriza ejecutarlo
localmente y un README reproducible. Usa Java 21 y una versión estable
compatible de Spring Boot/Angular; documenta las versiones elegidas.
Configura Flyway sin inventar todavía tablas de negocio, y prepara scripts
para build y test de ambos proyectos. Incluye .env.example y .gitignore.
Prueba build frontend, build backend y conexión a PostgreSQL. Al cerrar,
actualiza docs/PROGRESO.md y muestra los comandos exactos ejecutados.
NO agregues login, CRUD ni pedidos todavía.
```

---

## ETAPA 1 — Modelo de datos, migraciones y semilla

**Meta:** crear la base de datos relacional real, sin depender de Excel.

**Implementar**

- Migraciones Flyway versionadas para `vendedores`, `usuarios`, `clientes`, `medicamentos`, `metodos_pago`, `pedidos`, `pedido_detalles`, `auditoria_eventos`.
- PK, FK, índices, nulos, únicos, checks y campos auditables según sección 7 del maestro.
- Semilla SQL de los **cinco métodos de contado**, nunca «crédito» en la tabla de métodos.
- Admin inicial por script seguro o bootstrap condicionado por secreto externo, que obligue a cambiar password; no incluir password en Git.
- Mapeos JPA y DTOs mínimos; pruebas de repositorio con PostgreSQL Testcontainers o un entorno de pruebas equivalente.
- Definir generación futura del folio transaccional (secuencia o tabla de contador); reservarla sin asignar folios a borradores.

**Criterios:** instalación limpia y migración repetible; reiniciar no duplica métodos; vendedor-cliente se relacionan; un artículo admite precio/lote/caducidad nulos; histórico no se borra en cascada.

**Prompt para Codex**

```text
Ejecuta SOLO la ETAPA 1. Lee el modelo de datos y las reglas RN-01 a RN-09
del maestro. Crea migraciones Flyway idempotentes mediante el historial de
migración, constraints, entidades JPA, repositorios e índices necesarios.
Si los borradores parciales requieren nulabilidad, justifica el diseño.
Inserta exactamente los cinco métodos de CONTADO como datos semilla.
Verifica integridad referencial e instalación desde una BD vacía con tests.
No desarrolles pantallas ni endpoints de pedidos en esta etapa.
```

---

## ETAPA 2 — Autenticación, usuarios y roles

**Meta:** asegurar que cada vendedor use su cuenta y no vea datos ajenos.

**Implementar**

- Inicio y cierre de sesión, `/auth/me`, hashes BCrypt/Argon2, cookies HttpOnly/Secure/SameSite en producción y CSRF apropiado.
- Roles `ADMIN` / `VENDEDOR`, configuración Spring Security, autorización server-side, errores 401/403 sin datos privados.
- VENDEDOR enlazado de forma obligatoria a su registro `vendedores`; si está inactivo, impedir login.
- Backend admin para cuentas: crear/desactivar/restablecer password; invalidación de sesiones aplicable.
- Login Angular, guards de navegación y sesión persistida correctamente sin usar tokens en localStorage.

**Criterios:** usuario inválido no entra; vendedor no puede llamar rutas admin; administrador puede desactivar acceso; al cerrar sesión la navegación protegida no muestra datos.

**Prompt para Codex**

```text
Ejecuta SOLO la ETAPA 2. Implementa autenticación basada en sesión y cookies
seguras con protección CSRF, /auth/login, /auth/logout, /auth/me, roles y
restricciones por servidor, con formulario Angular de login.
Un VENDEDOR debe estar vinculado a un vendedor activo; ADMIN administra
credenciales sin leer contraseñas previas. No uses localStorage para secretos.
Incluye pruebas positivas y negativas (401/403, desactivado, sesión cerrada).
No construyas todavía el formulario de pedidos.
```

---

## ETAPA 3 — Administrador: vendedores, clientes y medicamentos

**Meta:** permitir a Equifarma capturar y mantener datos antes de crear pedidos.

**Implementar**

- CRUD de vendedores, clientes y medicamentos; validación/normalización y baja lógica (activo/inactivo).
- Asignación de clientes a vendedor con permisos solo de administrador.
- Artículos: descripción y marca obligatorias; barcode, lote, caducidad, precio, tipo IVA opcionales; 0.00 distinto de nulo.
- UI admin con tablas paginadas, alta/edición, búsqueda, errores inline, confirmación al desactivar, responsive.
- No manipular stock ni crear facturación.

**Criterios:** admin crea artículo sin barcode, lote, caducidad ni precio; puede asignar cliente; usuario vendedor no puede mutar catálogos mediante API.

**Prompt para Codex**

```text
Ejecuta SOLO la ETAPA 3. Construye backend y UI ADMIN para CRUD de
vendedores, clientes y medicamentos respetando permisos, validación y
baja lógica. La descripción y marca son los únicos campos obligatorios del
medicamento en el catálogo. Cliente tiene vendedor asignado; RFC/crédito son
opcionales. Usa formularios reactivos, paginación y estados de error.
Prueba permisos con sesiones ADMIN/VENDEDOR. No crees pedidos todavía.
```

---

## ETAPA 4 — Búsqueda rápida y filtrado por vendedor

**Meta:** resolver la fricción principal del Excel: hallar clientes/artículos rápidamente.

**Implementar**

- `GET /clientes?query=` busca por ID o nombre pero, para rol vendedor, restringe **siempre** al vendedor de la sesión.
- `GET /medicamentos?query=` busca descripción, marca o código de barras con paginación, orden predecible y exclusión de inactivos.
- `GET /metodos-pago` devuelve los cinco métodos activos.
- Componentes Angular de autocompletado: debounce 250–350 ms, cancelación de peticiones anteriores, teclado Enter/↑/↓/Escape, estado vacío/cargando/error.
- Opción visible «No está en catálogo: escribir artículo» sin crear medicamento al vuelo.
- Asegurar `LIKE` escapado/parametrizado y límite de resultados.

**Criterios:** cliente de otro vendedor NO figura por nombre ni por ID; API tampoco lo filtra mal; medicamentos aparecen al escribir parte de descripción; teclado usable en PC y touch usable en móvil.

**Prompt para Codex**

```text
Ejecuta SOLO la ETAPA 4. Construye endpoints paginados y componentes Angular
reutilizables para buscar clientes por nombre/ID y medicamentos por
descripción/marca/código. Los clientes visibles deben limitarse por
vendedor autenticado EN LA CONSULTA BACKEND, no solo Angular. Incluye la
opción visual de artículo manual. Prueba búsquedas vacías, acentos, datos
inactivos e intento de consulta de clientes ajenos. No implementes aún
confirmar pedido ni exportar PDF/XLSX.
```

---

## ETAPA 5 — Motor de pedidos y reglas de negocio (Spring)

**Meta:** persistir borradores, validar confirmación, calcular importes fieles y generar folio.

**Implementar**

- DTOs de pedido y detalle; servicios transaccionales; endpoints `POST`, `GET`, `PUT`, listar, `confirmar` y `cancelar`.
- `vendedor_id` viene de sesión, no del body; confirmar cliente activo y asignado.
- CONTADO exige método activo; CRÉDITO exige campo método vacío; modo de envío obligatorio, detalle mínimo 1, descripción y cantidad positiva.
- `CATALOGO`: copiar snapshot autorizado (nombre, marca, barcode, lote, caducidad, precio, IVA). `LIBRE`: aceptar descripción/quantidad sin insertar catálogo.
- Precio e IVA opcionales pueden producir `importe_pendiente`; jamás total ficticio. Cuando son completos, cálculos con BigDecimal/DECIMAL y prueba de líneas con impuestos diferentes.
- Observaciones con default solo en nuevo formulario y que permitan borrarse.
- Folio único y secuencial asignado atómicamente solo a confirmado; prevenir doble confirmación concurrente.
- Protección de propiedad: vendedor consulta sus pedidos y no otro; admin audita/cancela según permisos.

**Criterios:** tests AT-01 a AT-14 aplicables, incluido intento de falsificar vendedor, dobles confirmaciones y reimpresión con snapshots.

**Prompt para Codex**

```text
Ejecuta SOLO la ETAPA 5. Implementa el motor REST de borradores,
confirmación y cancelación de pedidos. Aplica las reglas RN-01 a RN-09 y
la matriz de validación. El servidor decide el vendedor y los datos de
catálogo; los renglones LIBRE no modifican medicamentos. La confirmación
asigna folio en transacción y no acepta otro cliente/vendedor. No calcules
IVA universal ni total falso si falta precio/tipo fiscal. Usa BigDecimal.
Incluye pruebas de integración AT-01 a AT-14, especialmente las negativas.
NO hagas todavía las plantillas PDF/XLSX ni la pantalla final Angular.
```

---

## ETAPA 6 — Captura de pedidos Angular + responsividad

**Meta:** transformar las reglas backend en una experiencia sencilla para vendedores.

**Implementar**

- Pantalla Nuevo pedido: vendedor autocompletado solo lectura; cliente por combobox; condición pago y método condicional; envío libre.
- Repetidor de líneas con selección catálogo (relleno de datos) y alta de solicitud libre, cantidad, importe o estado pendiente, botón agregar/eliminar.
- Observaciones precargadas en creación y opcionales: si se vacían se mantienen vacías.
- Guardar borrador, recuperar, validar en cliente, confirmar en servidor; feedback claro y foco al primer error.
- «Mis pedidos», detalle, paginación, filtros, avisos de estado y accesos a PDF/XLSX en etapa 7.
- Diseños Stitch como referencia estética, no como fuente de reglas. Layout 1440px y 375px; tarjetas por artículo en móvil.

**Criterios:** se completa pedido en móvil sin scroll horizontal del formulario; cambio CONTADO→CRÉDITO limpia método; vendedor no puede alterar nombre; doble clic confirmar no genera duplicados; error backend se refleja por campo.

**Prompt para Codex**

```text
Ejecuta SOLO la ETAPA 6. Implementa la captura real en Angular conectada a
los endpoints de la etapa 5. Usa como guía el diseño de Stitch, pero valida
que todas las reglas del maestro prevalezcan. Debe ser usable en móvil de
375 px; buscadores accesibles; CONTADO exige método, CRÉDITO lo borra;
artículo LIBRE, cantidad, borrador y observaciones editables.
Incluye pruebas de formularios y responsive (o E2E si ya están configuradas).
No cambies la semántica de los endpoints ni desarrolles exportaciones PDF/XLSX aún.
```

---

## ETAPA 7 — Exportación PDF y Excel de formato original

**Meta:** que **ambos archivos descargables, PDF y Excel (.xlsx)**, mantengan el orden, campos y apariencia tabular del formato facilitado.

**Implementar**

- Endpoints `/pedidos/{id}/pdf` y `/pedidos/{id}/excel` con control de propiedad/autorización; solo confirmados.
- Template horizontal con encabezado `FORMATO DE PEDIDO`, fecha, folio, autorizó, cliente, vendedor, modo de envío y casillas pago.
- Rejilla con nueve columnas: CAN, CÓDIGO, DESCRIPCIÓN, MARCA, LOTE, CAD, P. LISTA, CANT. SOL., TOTAL.
- Observaciones, resumen `SUBTOTAL/IVA/TOTAL` amarillo y espacios de almacén (`SURTIÓ`, `GUARDÓ`, horas...).
- Repetición del encabezado en página adicional, sin cortar renglones ni números; impresión legible.
- PDF y XLSX generados desde los mismos registros/snapshots en DB. Crear XLSX con Apache POI, celdas editables y estilos nativos: fusiones, bordes, tamaños, formatos de moneda, impresión apaisada, área de impresión y TOTAL amarillo. No renombrar HTML ni crear imágenes como sustituto de hojas de cálculo. Opcional vista previa de borrador con marca de agua, jamás exportable como documento oficial.
- Pruebas en ambos formatos con uno, cuatro, veinte y más artículos; nombres/descripciones largos; campos vacíos; cantidades e impuestos. Verificar apertura real del XLSX, área de impresión, contenido editable y paridad con PDF.
- Comparación visual renderizada con **ambas capturas** en `/docs/referencias`; especificar desviaciones aceptadas por falta de plantilla Excel editable original.

**Criterios:** AT-15, AT-17 y AT-21 a AT-23; ambos archivos respetan folio y montos, no inventan importes ni cortan información; la impresión PDF/XLSX se parece mucho a la referencia. Excel se abre sin errores y conserva celdas/estilos.

**Prompt para Codex**

```text
Ejecuta SOLO la ETAPA 7. Antes de programar inspecciona ambas capturas
docs/referencias/formato_original_01.png y formato_original_02.png.
Implementa en Spring las DOS exportaciones obligatorias: PDF y Excel (.xlsx)
de pedidos confirmados, con la estructura visual de las referencias. PDF no
debe ser una vista HTML rediseñada. XLSX debe ser hoja real usando Apache POI
(celdas editables, combinaciones, bordes, ancho de columnas, formato de moneda,
TOTAL amarillo, configuración y área de impresión horizontal). Ambos formatos
deben tomar los MISMOS snapshots y reglas de impuestos desde la base de datos.
Cuida saltos de página y texto largo; solo propietario/admin puede descargar.
Si falta un importe, muestra PENDIENTE y nunca un total parcial engañoso.
Prueba archivos, autorizaciones y paridad PDF/XLSX y compara visualmente su
impresión con las capturas. Integra DOS botones Angular: PDF y Excel.
```

---

## ETAPA 8 — Integración final, pruebas y despliegue

**Meta:** entregar un MVP estable a los usuarios de Equifarma.

**Implementar**

- Ejecutar y completar casos AT-01 a AT-23; pruebas E2E en desktop y móvil, seguridad 401/403/IDOR, regresiones de pago, PDF/XLSX y concurrencia.
- Validación responsive, accesibilidad, carga del catálogo, paginación, manejo de errores, textos de confirmación claros.
- Entornos dev/prod: variables de entorno, HTTPS, proxy mismo origen, cookies seguras, CORS reducido, CSRF, logs sin secretos, backups/restore.
- Scripts de instalación y despliegue, migración a BD vacía, alta inicial de admin y registro ficticio para demo.
- Miniguía vendedores/admin; checklist de capacitación. Prueba con uno o dos vendedores y una impresión real aprobada.
- Política de respaldo y restauración; sin prometer inventario, CFDI ni gestión de almacén.

**Criterios:** build/test sin errores, AT-01..AT-23 verificados o pendientes explicados por decisión de negocio, PDF y Excel aprobados por Equifarma, demo funcional en celular y PC.

**Prompt para Codex**

```text
Ejecuta SOLO la ETAPA 8. Integra todo el MVP y ejecuta la matriz AT-01 a
AT-23; reporta PASS/FAIL/SKIPPED con evidencia, no marques como PASS lo que
no ejecutaste. Corrige regresiones, privilegios de acceso, concurrencia,
observaciones, IVA, impresión y móvil 375 px. Documenta despliegue HTTPS,
variables, copias de seguridad, restauración, administración inicial y guías
de operación. No incorpores funcionalidades fuera de alcance.
```

---

## ETAPA 9 — Opcional posterior: importar catálogos desde Excel/CSV

**NO ES MVP.** La exportación PDF/XLSX del pedido ya debe estar terminada en la ETAPA 7. Esta etapa solo se ejecuta si Equifarma aprueba la **importación de datos**.

**Implementar si se aprueba**

- Importación de clientes y artículos desde CSV/XLSX con previsualización, comprobación de columnas, filas inválidas, duplicados, rollback, logs y permisos ADMIN.
- Evitar que importación reescriba precios o asociaciones sin confirmación explícita.

**Prompt para Codex**

```text
Equifarma aprobó una importación de catálogos opcional. Desarrolla un
flujo ADMIN de importación CSV/XLSX con previsualización, validaciones,
prevención de duplicados, rollback y logs. No modifiques la exportación
PDF/XLSX obligatoria de pedidos ya implementada en la ETAPA 7.
Agrega pruebas para importaciones correctas y para archivos con errores.
```

---

## Lista de control de hitos

| Etapa | Entregable verificable | Estado inicial |
|---|---|---|
| 0 | App y DB arrancan local | NO INICIADA |
| 1 | Esquema/migraciones/semilla | NO INICIADA |
| 2 | Login, RBAC y sesión | NO INICIADA |
| 3 | CRUD admin y relación cliente/vendedor | NO INICIADA |
| 4 | Búsqueda funcional y segura | NO INICIADA |
| 5 | API de pedidos y folio | NO INICIADA |
| 6 | Captura Angular escritorio/móvil | NO INICIADA |
| 7 | PDF y Excel (.xlsx), fieles al original y seguros | NO INICIADA |
| 8 | E2E, despliegue y documentación | NO INICIADA |
| 9 | Importación Excel/CSV opcional | FUERA DE MVP |

### Primera acción recomendada

1. Pide a Stitch el diseño con `01_PROMPT_STITCH_EQUIFARMA.md` (puede hacerse en paralelo con etapas 0 a 5).
2. Inicia Codex **solo con ETAPA 0** y verifica que la app y BD arranquen.
3. Continúa etapa por etapa. Integra el diseño Stitch en ETAPA 6; valida la impresión de PDF y Excel con la empresa en ETAPA 7.

**No olvides:** los problemas que se van a eliminar son **cliente faltante, condición/método de pago faltante y dificultad para buscar artículos**. Antes de añadir funciones nuevas, asegúrate de que esos tres casos estén resueltos extremo a extremo.
