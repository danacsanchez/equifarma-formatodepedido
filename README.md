# Equifarma — Captura local de pedidos

Prototipo local para avanzar el MVP por etapas. El formulario ya consulta la cartera del Excel, busca los artículos del PDF, guarda borradores y valida pedidos al confirmarlos. Los datos se quedan en una base H2 en esta computadora.

## Requisitos locales

- Java JDK 21 y Maven 3.6.3 o posterior.
- Node.js 24 LTS y npm.
- Python 3.11 o posterior, solo para regenerar la importación desde las fuentes.

Para preparar otra computadora, consulta la [guía de instalación local](GUIA_INSTALACION_LOCAL.md). No se necesita instalar PostgreSQL ni Docker.

## Primera ejecución

Si se entregó `runtime-data/seed.json`, omite este paso. Si se va a regenerar desde los archivos fuente, coloca el Excel y el PDF en la raíz e instala el extractor:

```powershell
py -m pip install -r requirements.txt
py scripts/import_sources.py
```

La importación lee las hojas `CLIENTES` y `AGENTES`, enlaza los clientes con `AGENTES.NO.` y extrae los renglones de producto del PDF. Ignora por completo las columnas de usuario y contraseña. El resultado se guarda en `runtime-data/seed.json`; esa semilla de datos se incluye en la rama `prototipo` para que el proyecto cargue el mismo catálogo y cartera. La base H2 local no se incluye.

En una terminal inicia Spring Boot:

```powershell
cd backend
mvn spring-boot:run
```

En otra terminal inicia Angular:

```powershell
cd frontend
npm ci
npm start
```

Abre <http://localhost:4200>. El API se enlaza solo a `127.0.0.1:8080`; Angular usa un proxy local para `/api`. No expongas este prototipo a una red compartida.

## Qué funciona

- Busca clientes por clave, nombre o RFC, filtrados por el agente seleccionado.
- Busca el catálogo por código, descripción o marca.
- Permite artículos manuales que no se agregan al catálogo.
- Captura modo de envío, contado/crédito y método condicional; al pasar a crédito limpia el método.
- Guarda y reabre borradores localmente.
- Al confirmar, el servidor valida cliente asignado, condición y método, modo de envío, descripción manual y cantidades enteras positivas; asigna folio al pedido válido.
- Descarga PDF y XLSX editable para pedidos confirmados desde la lista de pedidos. La plantilla es una primera implementación basada en las capturas; falta su aceptación visual por Equifarma.
- Conserva importes como pendientes mientras los artículos no tengan precio o clasificación fiscal suficiente.

## Límites actuales

Este prototipo no tiene inicio de sesión ni control de roles, administración de catálogos, cancelación, exportaciones aprobadas como formato oficial ni PostgreSQL. La lista de agente es un selector de demostración; el backend filtra clientes por ese código, pero todavía no lo vincula a una sesión autenticada. Por eso solo debe usarse en localhost con datos de prueba y personal autorizado.

Los impuestos no se infieren del PDF: el listado incluye precios y etiquetas comerciales, pero no una clasificación fiscal estructurada por artículo. Los pedidos confirmados muestran importes pendientes hasta que esa decisión se configure. La primera plantilla de exportación se basó en las capturas disponibles y todavía requiere la aceptación visual del equipo antes de uso oficial.

Para reiniciar la base de datos de desarrollo, detén Spring y elimina solo los archivos de base local `runtime-data/equifarma-db.mv.db` y `runtime-data/equifarma-db.trace.db`. Conserva el archivo fuente y vuelve a ejecutar `python scripts/import_sources.py` si cambian los datos.

## Fuente de requisitos y avance

La especificación funcional y el plan originales siguen en `Equifarma_Recursos/`. Consulta `docs/PROGRESO.md` y `docs/DECISIONES_PENDIENTES.md` para el estado de las etapas y supuestos que faltan por validar.
