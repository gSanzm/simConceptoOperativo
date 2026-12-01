# Simulador de Concepto Operativo

Sandbox para configurar misiones y desplegar estaciones sensoras, estaciones centrales
y drones en un mapa cuadrado de 64 × 64. No incluye emisores, señales, detecciones ni
simulación EW.

## Requisitos

- JDK 21
- Maven 3.9 o posterior

## Ejecución

```shell
mvn javafx:run
```

La base SQLite se crea en `~/.simconceptooperativo/simulator.db`. Las misiones y su
configuración sobreviven al reinicio de la aplicación.

Al pulsar **Comenzar**, introduce los datos generales, selecciona al menos una estación
central y dos sensoras, y configura cada recurso. El orden jerárquico es propio de cada
misión. En el mapa, haz clic en una estación para seleccionarla y luego en una casilla
libre para moverla. Haz clic en otra estación para cambiar la selección; pulsa **Esc** o
usa **Cancelar selección** para cancelar.

## Estructura

- `domain`: mapa, posiciones, estaciones, drones, receptores y reglas de despliegue,
  sin dependencias de UI o SQLite.
- `application`: casos de uso de misión y contratos de repositorio.
- `infrastructure.persistence.sqlite`: esquema y adaptadores SQLite.
- `ui`: pantalla de inicio, formulario de creación y mapa JavaFX.

SQLite guarda la misión completa dentro de una transacción. Las migraciones están
versionadas con `PRAGMA user_version`; la primera migración conserva las tablas y
asignaciones anteriores y copia su orden inicial de forma determinista por ID de
estación. La tabla de asignaciones anterior se conserva como respaldo de los datos
migrados.
