# Progreso de Equifarma

Actualizado: 26 de noviembre de 2026 (hora de Ciudad de México).

| Etapa | Estado | Evidencia / faltante |
|---|---|---|
| 0. Fundación local | EN CURSO | Angular y Spring Boot compilan e inician; API local y proxy de Angular responden. H2 sustituye provisionalmente a PostgreSQL; faltan Docker, perfiles y pruebas automatizadas. |
| 1. Base de datos y datos iniciales | EN CURSO | Esquema relacional H2 y carga inicial repetible desde las fuentes. PostgreSQL/Flyway y revisión completa de calidad quedan pendientes. |
| 2. Login y seguridad | NO INICIADA | No se importan credenciales del Excel. Falta sesión, RBAC, CSRF y controles de propiedad ligados al usuario autenticado. |
| 3. Administración | NO INICIADA | Clientes y artículos se consultan; falta CRUD de administración. |
| 4. Búsqueda | EN CURSO | Autocomplete local para clientes por cartera y catálogo por descripción/marca/código; falta paginación, prueba de acentos y accesibilidad final. |
| 5. Motor de pedidos | EN CURSO | Guardado de borrador, snapshots de catálogo, validación server-side al confirmar y folio local. El flujo se comprobó con un pedido de muestra en la BD local. Falta cancelación, auditoría y pruebas de concurrencia. |
| 6. Captura Angular | EN CURSO | Formulario responsivo con pago condicional, envío, líneas manuales y mensajes de validación; se revisó en escritorio y móvil. Falta revisión de accesibilidad. |
| 7. PDF y Excel | EN CURSO | Descargas básicas de pedidos confirmados generadas en backend (PDF y XLSX editable), con columnas/campos y sumas pendientes reflejadas. Falta revisión de impresión con Equifarma para declarar fiel el formato. |
| 8. QA integral y despliegue | NO INICIADA | Falta seguridad, pruebas de aceptación, despliegue y manual operativo. |
| 9. Importar catálogos | FUERA DE MVP | Importación de fuentes para el prototipo no equivale a un flujo de carga desde interfaz; etapa opcional. |

## Datos de fuentes

- Excel: 1,459 clientes importados sin duplicados de clave; 15 filas de agente incluyendo una fila `POR CLASIFICAR`; se ignoraron columnas de usuario/contraseña. El vínculo de cartera usa `AGENTES.NO.`.
- PDF: 487 renglones con descripción extraídos; un código aparece dos veces y se conserva como dos renglones de origen. Seis candidatos de código sin descripción se omitieron. La clasificación de IVA no se importó.
- `runtime-data/seed.json` y la base local contienen datos de clientes y precios; ambos se excluyen de Git.

## Evidencia local (25 de noviembre de 2026)

- `npm.cmd run build` terminó correctamente.
- `mvn.cmd -q -DskipTests package` terminó correctamente.
- `/api/health` reporta 1,459 clientes, 14 agentes con nombre, 487 artículos y 0 pedidos activos en la base local después de retirar el registro temporal de comprobación.
- Se comprobó la consulta de clientes por agente, búsqueda del catálogo, guardado de borrador y confirmación; la confirmación incompleta devuelve errores HTTP 422. El flujo se ejercitó con un pedido temporal y luego se limpió. El total queda pendiente por falta de clasificación fiscal.
- La interfaz abre en `http://127.0.0.1:4200/` y muestra validaciones al pulsar **Validar pedido**. El backend responde en `http://127.0.0.1:8080/`.
- PDF y XLSX se generan para pedidos confirmados y se muestran como enlaces en la lista. PDFBox produjo un PDF de una página en horizontal para el pedido de prueba; Apache POI produjo un XLSX válido con celdas combinadas, estilos y área de impresión. Se revisaron la salida visual y los campos pendientes.

El pedido se creó únicamente para la comprobación de descargas y después se borró; los archivos PDF/XLSX de esa prueba también se retiraron de `runtime-data/`.

La base H2 conserva los datos de clientes y catálogo de este equipo, pero no tiene pedidos de comprobación. No se envió ningún dato a un sistema externo.
