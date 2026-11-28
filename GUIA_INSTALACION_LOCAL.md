# Guía para instalar Equifarma en otra computadora

Esta guía sirve para Windows 10/11 de 64 bits. Equifarma se ejecuta en esa computadora: el frontend abre en el navegador y el backend y la base de datos se quedan en localhost.

## 1. Programas que debe instalar

| Programa | Versión recomendada | ¿Para qué se usa? |
|---|---|---|
| Java **JDK** | 21 | Compilar y ejecutar Spring Boot. Instalar JDK, no solo JRE. Eclipse Temurin 21 es una distribución recomendada. |
| Apache Maven | 3.9.16 recomendado; mínimo 3.6.3 | Compilar y arrancar el backend. Este proyecto no incluye `mvnw.cmd`, así que Maven debe instalarse aparte. |
| Node.js | 24 LTS (24.22.3 al preparar esta guía) | Ejecutar Angular. Angular 21 admite Node 20.19+, 22.12+ o 24+. |
| npm | 11.19.1 indicado en `frontend/package.json` | Instalar las dependencias exactas guardadas en `package-lock.json`. Node.js incluye npm; verificar la versión instalada. |
| Navegador | Edge, Chrome o Brave actualizado | Abrir el formulario en `http://localhost:4200/`. |

Enlaces oficiales: [Eclipse Temurin JDK 21](https://adoptium.net/temurin/releases/?version=21), [Apache Maven](https://maven.apache.org/download.cgi), [requisitos de Spring Boot 3.5.16](https://docs.spring.io/spring-boot/3.5/system-requirements.html), [Node.js LTS](https://nodejs.org/en/download/) y [compatibilidad de Angular](https://angular.dev/reference/versions).

**No necesita instalar** PostgreSQL, Docker, Angular CLI global ni una base de datos aparte. El proyecto usa H2 local y `npm ci` instala Angular CLI dentro del proyecto.

## 2. Python: solo si se regenerará la carga inicial

Python no es necesario para arrancar la app si se entrega `runtime-data/seed.json`. Solo hace falta si se va a volver a extraer la información del Excel y el PDF:

- Python 3.11 o posterior.
- PyMuPDF, instalado por el archivo `requirements.txt`.

Instalador oficial: [Python para Windows](https://www.python.org/downloads/windows/). PyMuPDF recomienda instalarse con `pip` desde un entorno virtual; los comandos están abajo.

## 3. Qué incluir cuando se envíe el proyecto

La opción recomendada para que la otra persona vea los mismos clientes y medicamentos es enviar:

- Todo el código fuente y documentación del proyecto.
- `frontend/package-lock.json`.
- **`runtime-data/seed.json`**, incluido en la rama `prototipo` para precargar la cartera y el catálogo. El `.gitignore` permite este archivo e ignora los archivos de base H2.

No hace falta enviar `frontend/node_modules/`, `frontend/dist/`, `backend/target/` ni la base `runtime-data/equifarma-db.mv.db`; se recrean en la computadora receptora. El archivo `seed.json` es lo que permite cargar los datos al crear la base por primera vez.

El `seed.json` contiene datos identificables de clientes (incluidos RFC) y catálogo/precios, aunque omite las columnas de usuario y contraseña del Excel. Se autorizó incluir esta semilla en el repositorio indicado para esta entrega; mantengan el repositorio privado antes de usarlo con más personas. El Excel original sí contiene columnas de credenciales y está excluido de Git. Si se necesita regenerar el seed, hay que transferir también `EQUIFARMA.xlsx` y `CATALOGO EQUIFARMA_2026_101126_PL.pdf` de forma privada; el importador ignora las credenciales al generar el seed, pero no las elimina del Excel original.

Extraer el paquete en una carpeta local escribible, por ejemplo `C:\Equifarma`. Evitar carpetas de red y, para la base H2, es preferible no ejecutarlo dentro de una carpeta sincronizada como OneDrive.

## 4. Configuración de Windows

1. Durante la instalación de Java, habilitar `JAVA_HOME` y añadir el `bin` del JDK al `PATH`. Si el instalador no lo hizo, configurar `JAVA_HOME` con la carpeta del JDK 21 y añadir `%JAVA_HOME%\bin` al `PATH`.
2. Añadir la carpeta `bin` de Maven al `PATH` (por ejemplo, `C:\Tools\apache-maven-3.9.x\bin`). `MAVEN_HOME` es opcional.
3. Confirmar que Node.js y npm estén en el `PATH`.
4. Dejar libres los puertos locales **4200** (Angular) y **8080** (Spring Boot).
5. No cambiar la URL del proxy: `frontend/proxy.conf.json` apunta a `http://127.0.0.1:8080`.

No se requiere `.env` ni usuario/contraseña de base de datos: H2 está configurado localmente. El API escucha solo en `127.0.0.1`; no cambiarlo para exponer la aplicación a la red.

## 5. Comprobar las instalaciones

Abrir PowerShell y ejecutar:

```powershell
java -version
javac -version
mvn -version
node --version
npm --version
```

Se debe ver Java/Javac 21, Maven 3.6.3 o posterior y Node 24 LTS. Para igualar la configuración registrada en `package.json`, usar npm 11.19.1.

Si también se regenerará el seed:

```powershell
py --version
```

Debe indicar Python 3.11 o posterior.

## 6. Preparar y arrancar la aplicación

### Si se entregó `runtime-data/seed.json`

1. Copiar el proyecto a `C:\Equifarma` y confirmar que exista `C:\Equifarma\runtime-data\seed.json`.
2. En PowerShell, instalar las dependencias Angular una vez:

```powershell
cd C:\Equifarma\frontend
npm ci
```

3. Abrir una terminal PowerShell para Spring Boot:

```powershell
cd C:\Equifarma\backend
mvn spring-boot:run
```

4. Abrir otra terminal PowerShell para Angular:

```powershell
cd C:\Equifarma\frontend
npm start
```

5. Abrir [http://localhost:4200/](http://localhost:4200/) en el navegador.

La primera ejecución crea `runtime-data/equifarma-db.mv.db` y carga el seed. En la terminal del backend debe aparecer que se importaron clientes, agentes y artículos. Las siguientes ejecuciones reutilizan la base local.

### Si no se entregó `runtime-data/seed.json` y se cuenta con las fuentes

Colocar el Excel y el catálogo PDF en la raíz del proyecto. Desde PowerShell:

```powershell
cd C:\Equifarma
py -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe scripts/import_sources.py
```

Después, ejecutar los pasos 2–5 de arriba. Este procedimiento requiere conexión a Internet para descargar dependencias desde npm, Maven Central y PyPI.

## 7. Confirmar que quedó listo

- La página abre en `http://localhost:4200/`.
- En el formulario aparecen agentes, clientes y el conteo del catálogo.
- El API responde en `http://127.0.0.1:8080/api/health` con `"status":"ok"`.
- La verificación por el proxy de Angular está en `http://localhost:4200/api/health`.

## 8. Notas para no perder información

- Cada computadora tiene su propia base local H2. Los pedidos de una máquina no se sincronizan con otra.
- La carga `seed.json` se importa cuando la base se crea vacía. Si ya hay clientes, el backend conserva la base existente y no aplica un seed nuevo automáticamente.
- No borrar `runtime-data/equifarma-db.mv.db` después de empezar a usar pedidos: se perdería la base local de esa computadora. Antes de actualizar fuentes o reiniciar una base, hacer respaldo y revisar si ya contiene pedidos.
- El prototipo no tiene inicio de sesión ni permisos por usuario y debe seguir usándose solo en la computadora local.
