# Decisiones pendientes de Equifarma

1. **Agentes y roles:** la hoja contiene 14 agentes con nombre, una fila `POR CLASIFICAR` y el código 1, que los documentos asocian con administración pero que también tiene clientes. La hoja permite identificar 13 candidatos a vendedor al excluir el código 1 y `POR CLASIFICAR`, pero falta que Equifarma confirme los nombres/códigos, qué usuarios son ADMIN y cómo se atenderán los dos clientes asignados a `99999`.
2. **Impuestos:** definir el tratamiento fiscal por producto y si el precio `P. L.` del PDF es neto o incluye impuestos en cada sección. El prototipo no calcula IVA universal y marca los totales como pendientes.
3. **Folio oficial:** aprobar prefijo y secuencia. El prototipo propone `PED-año-secuencia` solo para confirmados.
4. **Impresión:** se implementó una primera plantilla PDF/XLSX horizontal tomando las dos capturas como guía. Equifarma debe confirmar tamaño de papel, márgenes y los campos que almacén completa antes de declararla formato oficial.
5. **Precios:** confirmar quién puede cambiar precio, descuento, importe cero y clasificación fiscal; los vendedores no pueden escribir precio en artículos libres.
6. **Reglas no incluidas:** cancelación y motivo, crédito por cliente, cantidades fraccionarias y flujos de facturación/almacén.

## Supuestos temporales de la versión local

- `AGENTES.NO.` es la clave de enlace con `CLIENTES.AGENTE`; `AGENTES.CVE` es una clave interna distinta.
- Las credenciales que aparecen como columnas de la hoja de agentes no se importan ni se usan para autenticar.
- Los 13 agentes de venta se obtienen excluyendo el agente administrativo y la fila `POR CLASIFICAR`; el selector local conserva las filas con nombre para no ocultar clientes existentes mientras se confirman roles.
- La columna final de precio en el catálogo se conserva como precio de lista de origen. El tipo de IVA permanece sin definir.
