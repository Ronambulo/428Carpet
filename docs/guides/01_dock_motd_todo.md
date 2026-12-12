# Dock Rápido, Banner MOTD y Notas To-Do

El sistema de **Dock Rápido** centraliza los accesos a las interfaces de 428 Carpet, cambios rápidos de dimensión, modos personales y notas sobre la hotbar, sin escribir comandos.

![Dock de Tab con tareas, notas y waypoints fijados](../images/13_dock_and_motd.png)

| Ajustes del dock | Tareas del MOTD |
| :---: | :---: |
| ![Ajustes del dock](../images/16_dock_settings.png) | ![Editor de tareas del MOTD](../images/14_motd_tasks.png) |

---

## 1. Requisitos y Reglas Configurables

`quickDock`, `joinMotd` y `todoList` son reglas de **428** (categoría `428`); `cameraMode`, `carefulBreak` y `commandDimension` son de **AECarpet** (categoría `CARPET428`, «Aeternum» en `/rules`). Todas se configuran con `/carpet <regla> <valor>` o desde `/rules`:

| Regla | Default | Valores | Qué habilita |
| --- | --- | --- | --- |
| `quickDock` | `true` | `true`, `false` | Activa la barra rápida sobre la hotbar al mantener la tecla **428 Dock**. |
| `joinMotd` | `true` | `true`, `false` | Muestra el banner MOTD de 428 al entrar al servidor (5 segundos) y dentro del Dock. |
| `todoList` | `true` | `true`, `false` | Habilita las notas personales **To-Do** en el Dock y su modo pineado en pantalla. |
| `cameraMode` | `"on"` | `"off"`, `"on"`, `"restrictive"` | Muestra el botón rápido de `/cs` en el Dock si es distinto de `"off"`. |
| `carefulBreak` | `true` | `true`, `false` | Muestra el botón rápido de `/carefulbreak` en el Dock. |
| `commandDimension` | `true` | `true`, `false` | Muestra los botones de Overworld, Nether y End en el Dock (solo en Creativo o Espectador). |

> [!TIP]
> Si quieres que estas reglas persistan tras reiniciar el servidor, usa `/carpet setDefault <regla> <valor>` o activa **Guardar Default: SÍ** en `/rules`.

---

## 2. Controles y Tecla Configurable

- **Tecla por defecto:** `Left Alt` (`key.carpet428.quick_dock`).
- **Cómo cambiarla:** Ve a **Opciones → Controles → Asignación de teclas → categoría `428 Carpet`** y reasigna la tecla del Dock.
- **Funcionamiento:** El Dock es **por pulsación sostenida** (*hold-to-open*). Mientras mantienes `Alt`, el cursor se desbloquea para hacer clic en cualquier botón; al soltar `Alt`, el Dock se cierra automáticamente.

---

## 3. Secciones del Dock

1. **Banner MOTD (`joinMotd`)**
   - Aparece automáticamente durante **5 segundos** al conectarte al servidor y permanece accesible dentro del Dock.
   - Muestra el logo de 428, tiempo activo y la lista de tareas globales del servidor.
   - Botón **Tareas** (OPs): abre el editor `Tareas del MOTD` para agregar, reordenar (`▲` / `▼`), eliminar y dar formato a las tareas.
   - Botones de red/servidor (`SMP`, `CMP`, `MMP`, `PMP`) cuando estén configurados.
2. **Accesos a Interfaces**
   - Botones directos a **Acciones** (`/actions`), **Guías** (`/guide`), **Proyectos** (`/projects`), **Perímetros** (`/perimeter`), **Mapa** (`/exploration`), **Stats** (`/stats`) y **Rules** (`/rules`).
   - Cada botón solo aparece si la regla correspondiente está activa y tienes permiso para usarlo.
3. **Botones de Dimensión y Modos**
   - **Overworld / Nether / End:** Equivalen a `/overworld`, `/nether` y `/end` (requieren `commandDimension=true` y estar en Creativo o Espectador).
   - **Cámara (`/cs`):** Alterna entre tu modo supervivencia y espectador sin perder tu posición.
   - **CarefulBreak:** Alterna el modo de recolección directa al inventario (`off` / `sneak` / `always`).
4. **Notas Personales (`todoList`)**
   - Botón **Notas** en la esquina inferior derecha del Dock para desplegar/colapsar tu lista personal o crear una nota rápida (`+ Nota`).
   - Puedes **pinear** la lista para que permanezca visible en pantalla aunque cierres el Dock (la preferencia de colapsado/pineado se guarda en `config/carpet428/hud.json` en tu cliente).

---

## 4. Formato de Colores en Tareas del MOTD

El editor de tareas del MOTD soporta marcado con barra invertida (`\token`):

- **Colores:** `\black`, `\dark_blue`, `\dark_green`, `\dark_aqua`, `\dark_red`, `\dark_purple`, `\gold`, `\gray`, `\dark_gray`, `\blue`, `\green`, `\aqua`, `\red`, `\light_purple`, `\yellow`, `\white`
- **Estilos:** `\bold`, `\italic`, `\underline`, `\strikethrough`, `\obfuscated`, `\reset`

**Ejemplo:**
```text
\gold\bold[Evento]\reset \whiteTerminar la granja de Raids en \aquaOverworld
```
