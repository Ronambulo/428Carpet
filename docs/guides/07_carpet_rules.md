# Reglas de Carpet (`/rules`)

Interfaz visual para buscar, filtrar y modificar en vivo todas las reglas de **Fabric Carpet**, **428 Carpet** y otras extensiones instaladas, con soporte para guardar valores por defecto en `carpet.conf`.

![Reglas de Carpet](../images/07_carpet_rules.png)

---

## 1. Requisitos y Permisos

| Elemento | Valor |
| --- | --- |
| **Comando** | `/rules` |
| **Permisos** | Requiere **OP nivel 2** y ejecutarse desde el juego. |
| **Equivalente CLI** | `/carpet <regla> <valor>` y `/carpet setDefault <regla> <valor>` |

---

## 2. Navegación y Filtros

### Barra Lateral Izquierda
- **Todas:** Lista completa de reglas cargadas en el servidor.
- **Modificadas:** Muestra únicamente las reglas cuyo valor actual difiere del default.
- **Por Manager / Mod:** Agrupa por `428`, `Carpet`, `Carpet Extra`, `Carpet Org`, `Chronos`, `TIS Addition`, etc.
- **Subcarpetas de 428** (reglas que activan piezas del propio mod):
  - `Syncmatica` (`syncmaticaSync`)
  - `HUD y menú` (`quickDock`, `todoList`, `joinMotd`, `explorationManager`, `mapShowAllPlayers`)
  - `Comandos` (`commandStats`, `commandPerimeters`, `commandProjects`, `commandFinder`, `commandActions`, `commandGuide`, `commandViewInventory`, `commandWaypoints`)
- **Subcarpetas de Aeternum** (AECarpet: reglas que cambian el comportamiento de Minecraft):
  - `Bots` (`reloadFakePlayers`, `editBotInventory`)
  - `HUD y menú` (`allowPlayerExploration`)
  - `Comandos` (`commandDimension`, `commandHat`)
  - `Mundo y mecánicas` (`cameraMode`, `carefulBreak`, `updateSuppressionCrashFix`, `phantomSpawning`, `endermanGriefing`, `aeStackableShulkersFixes`)
  - `Feature` (`instamineDeepslate`, `allowUnlimitedPlayerSpeed`, `naturalIceFormation`)

### Buscador Superior
Filtra instantáneamente por **nombre de regla** o **descripción**.

---

## 3. Edición y Persistencia (`Guardar Default`)

- **Guardar Default: SÍ / NO (botón superior derecho):**
  - En **`SÍ`** (recomendado para configuración permanente): cada cambio que hagas actualiza la regla en vivo **y** la guarda en `carpet.conf` para que se mantenga tras reiniciar el servidor.
  - En **`NO`**: el cambio se aplica solo en la sesión actual hasta el próximo reinicio.
- **Reglas booleanas:** Haz clic en el botón `TRUE` / `FALSE` para alternarlas al instante.
- **Reglas con opciones o texto (`cameraMode`, `phantomSpawning`, `endermanGriefing`, `updateSuppressionCrashFix`, etc.):** Haz clic en el botón del valor para abrir el editor inline en la parte inferior, escribe o selecciona el valor y pulsa **Aplicar**.
- **Botón `↺` (Reset):** Aparece en las reglas modificadas para restaurarlas a su valor por defecto.
