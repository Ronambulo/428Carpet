# Desarrollo

## Ramas

- Rama principal: la de la versión de Minecraft del servidor (ahora `26.3`). Es la rama por defecto y donde se desarrolla.
- Ramas de versiones anteriores (`1.21.6`): se quedan como están. En principio no hay retrocompatibilidad: lo nuevo no se pasa a versiones anteriores.
- `feature/…` y `fix/…`: salen de la principal, vuelven por PR y se borran al fusionar.

Las ramas de versión no se pueden borrar ni recibir push forzado (ruleset «Proteger rama principal», que cubre `1.21.6` y `26*` a `30*`).

Cuando el servidor cambie de versión, se crea la rama nueva desde la principal y pasa a ser la principal.

## Versión nueva de Minecraft

1. `git switch -c 26.4 26.3`
2. En `gradle.properties`: `minecraft_version`, `loader_version`, `loom_version`, `fabric_api_version`, `carpet_core_version`.
3. Arreglar lo que no compile y pasar `./gradlew test` antes de probar en el juego.

### Port a 26.3: qué cambió

Nombres de Mojang (sin mappings), Java 25, Loom sin remapeo. Trampas que conviene recordar:

- **Botones del ratón y teclas** cambiaron de número. Usar siempre `MouseButtons428` e `InputConstants.KEY_*`, nunca números sueltos.
- **Pantallas:** `extractRenderState` en vez de `render`; la pantalla abierta está en `minecraft.gui`.
- **3D:** cajas y rutas con `Gizmos` (`PerimeterGuide`, `ChestGuide`).
- **Mundos:** regiones en `dimensions/<ns>/<dim>/region`; la paleta de chunks son strings.
- **Lo `static` del servidor** sobrevive al cambiar de mundo en un jugador: vaciarlo en `SERVER_STOPPED`.

## Releases

1. Subir `mod_version` en `gradle.properties` (el jar sale como `carpet428-<mod>+<minecraft>.jar`).
2. `git tag v2.3.0+26.3 origin/26.3` y `git push origin v2.3.0+26.3`.
3. Release en GitHub con el jar, y el mismo jar a Modrinth.

Ramas con las mismas funciones comparten número de mod; solo cambia lo que va tras el `+`.

## Compilar y probar

```powershell
./gradlew build
```

- Java 25. Tests con `./gradlew test`. El CI compila cada push y cada PR.
- Probar en el perfil «428 - 26.3» de Modrinth (mundo «Testing»).

## Convenciones

- Commits en español: `feat:`, `fix:`, `docs:`, `chore:`, `refactor:`.
- Lo que no se puede usar se oculta, no se pone en gris.
- Todas las pantallas del menú usan `computeStandardPanel()` para tener el mismo tamaño.
- Las reglas heredadas de Aeternum mantienen sus valores por defecto.
- Reglas: las que activan o configuran piezas del mod (dock, HUD, menús, comandos de herramientas) van en `Settings428` (categoría `428`); las que cambian el comportamiento de Minecraft van en `Carpet428Settings` (AECarpet, categoría `CARPET428`). `SettingsSplitTest` comprueba el reparto. No renombres reglas: `carpet.conf` guarda los valores por nombre.
