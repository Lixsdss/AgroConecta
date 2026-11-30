# Evidencia de pruebas

Resultado de `./mvnw -B clean verify` sobre la rama `develop` (commit `62e2b94`, 30/11/2026, duración 01:21 min). Las pruebas de integración corrieron contra MariaDB local (base `agroconecta_test`, perfil `test`, sin H2).

Se reproduce con:

```bash
export $(grep -E '^(DB_PASSWORD|JWT_SECRET)=' .env | xargs)
./mvnw -B clean verify
```

Informes: `target/surefire-reports/` (pruebas) y `target/site/jacoco/index.html` (cobertura).

## Resumen

| Indicador | Valor |
|---|---|
| Clases de prueba | 50 |
| Pruebas ejecutadas | **268** |
| Fallas / errores / omitidas | 0 / 0 / 0 |
| Arquitectura | 1 clase, 5 pruebas |
| Integración | 18 clases, 115 pruebas |
| Unitaria | 31 clases, 148 pruebas |
| Cobertura de líneas de todo el proyecto | 96,3 % (2995/3109) |
| Regla JaCoCo (≥ 70 % de líneas en cada paquete `aplicacion`) | Cumplida: "All coverage checks have been met." |
| Resultado | **BUILD SUCCESS** |
| Integración continua (GitHub Actions) | Job "Compilar y probar" en verde en los pull requests #4 a #9 |

## Cobertura por paquete `aplicacion`

| Paquete | Líneas cubiertas | Cobertura de líneas | Cobertura de ramas | Mínimo 70 % |
|---|---|---|---|---|
| `administracion.aplicacion` | 386/388 | 99,5 % | 90,9 % | Cumple |
| `catalogo.aplicacion` | 39/39 | 100,0 % | 100,0 % | Cumple |
| `demo.aplicacion` | 160/160 | 100,0 % | 100,0 % | Cumple |
| `mensajeria.aplicacion` | 161/165 | 97,6 % | 93,1 % | Cumple |
| `notificacion.aplicacion` | 31/31 | 100,0 % | 100,0 % | Cumple |
| `precio.aplicacion` | 173/181 | 95,6 % | 72,6 % | Cumple |
| `publicacion.aplicacion` | 270/272 | 99,3 % | 88,3 % | Cumple |
| `usuario.aplicacion` | 267/269 | 99,3 % | 93,3 % | Cumple |
| `venta.aplicacion` | 389/394 | 98,7 % | 86,1 % | Cumple |
| `ventaagrupada.aplicacion` | 102/104 | 98,1 % | 83,3 % | Cumple |

## Pruebas por clase

| Módulo | Clase | Tipo | Pruebas | Fallas | Errores | Omitidas |
|---|---|---|---|---|---|---|
| `(raíz)` | `AgroconectaApplicationTests` | Integración (MariaDB) | 1 | 0 | 0 | 0 |
| `(raíz)` | `ArquitecturaTest` | Arquitectura (ArchUnit) | 5 | 0 | 0 | 0 |
| `administracion` | `AdministracionIntegracionTest` | Integración (MariaDB) | 11 | 0 | 0 | 0 |
| `administracion` | `ModeracionIntegracionTest` | Integración (MariaDB) | 9 | 0 | 0 | 0 |
| `administracion` | `ModeracionServiceTest` | Unitaria | 6 | 0 | 0 | 0 |
| `administracion` | `PanelServiceTest` | Unitaria | 2 | 0 | 0 | 0 |
| `administracion` | `ReclamoServiceTest` | Unitaria | 4 | 0 | 0 | 0 |
| `administracion` | `UsuarioAdminServiceTest` | Unitaria | 4 | 0 | 0 | 0 |
| `catalogo` | `CatalogoIntegracionTest` | Integración (MariaDB) | 4 | 0 | 0 | 0 |
| `catalogo` | `CatalogoServiceTest` | Unitaria | 8 | 0 | 0 | 0 |
| `compartido` | `ManejadorGlobalExcepcionesTest` | Unitaria | 14 | 0 | 0 | 0 |
| `compartido` | `MonitoreoIntegracionTest` | Integración (MariaDB) | 5 | 0 | 0 | 0 |
| `compartido` | `MonitoreoLogsTest` | Unitaria | 3 | 0 | 0 | 0 |
| `compartido` | `SeguridadUnitariaTest` | Unitaria | 2 | 0 | 0 | 0 |
| `demo` | `CargaDatosDemoServiceTest` | Unitaria | 1 | 0 | 0 | 0 |
| `demo` | `DatosDemoIntegracionTest` | Integración (MariaDB) | 1 | 0 | 0 | 0 |
| `demo` | `IniciadorDemoTest` | Unitaria | 3 | 0 | 0 | 0 |
| `mensajeria` | `ConversacionServiceTest` | Unitaria | 6 | 0 | 0 | 0 |
| `mensajeria` | `MensajeriaIntegracionTest` | Integración (MariaDB) | 8 | 0 | 0 | 0 |
| `notificacion` | `AvisosIntegracionTest` | Integración (MariaDB) | 2 | 0 | 0 | 0 |
| `notificacion` | `NotificacionServiceTest` | Unitaria | 2 | 0 | 0 | 0 |
| `precio` | `CargaPrecioServiceTest` | Unitaria | 1 | 0 | 0 | 0 |
| `precio` | `PrecioIntegracionTest` | Integración (MariaDB) | 7 | 0 | 0 | 0 |
| `precio` | `ReferenciaPrecioServiceTest` | Unitaria | 4 | 0 | 0 | 0 |
| `publicacion` | `BusquedaIntegracionTest` | Integración (MariaDB) | 8 | 0 | 0 | 0 |
| `publicacion` | `BusquedaServiceTest` | Unitaria | 5 | 0 | 0 | 0 |
| `publicacion` | `MisCosechasIntegracionTest` | Integración (MariaDB) | 6 | 0 | 0 | 0 |
| `publicacion` | `MisCosechasServiceTest` | Unitaria | 5 | 0 | 0 | 0 |
| `publicacion` | `PublicacionIntegracionTest` | Integración (MariaDB) | 13 | 0 | 0 | 0 |
| `publicacion` | `PublicacionServiceTest` | Unitaria | 11 | 0 | 0 | 0 |
| `usuario` | `AuthIntegracionTest` | Integración (MariaDB) | 17 | 0 | 0 | 0 |
| `usuario` | `EmisorTokenTest` | Unitaria | 1 | 0 | 0 | 0 |
| `usuario` | `GestionCuentasServiceTest` | Unitaria | 4 | 0 | 0 | 0 |
| `usuario` | `InicializadorAdministradorTest` | Unitaria | 5 | 0 | 0 | 0 |
| `usuario` | `LimiteIntentosLoginIntegracionTest` | Integración (MariaDB) | 4 | 0 | 0 | 0 |
| `usuario` | `LimiteIntentosLoginTest` | Unitaria | 5 | 0 | 0 | 0 |
| `usuario` | `PerfilServiceTest` | Unitaria | 8 | 0 | 0 | 0 |
| `usuario` | `RegistroDtoTest` | Unitaria | 3 | 0 | 0 | 0 |
| `usuario` | `RegistroServiceTest` | Unitaria | 8 | 0 | 0 | 0 |
| `usuario` | `ReglasUsuarioTest` | Unitaria | 9 | 0 | 0 | 0 |
| `usuario` | `SesionServiceTest` | Unitaria | 6 | 0 | 0 | 0 |
| `usuario` | `TriggersUsuarioIntegracionTest` | Integración (MariaDB) | 3 | 0 | 0 | 0 |
| `usuario` | `UsuarioConsultaServiceTest` | Unitaria | 3 | 0 | 0 | 0 |
| `venta` | `CalificacionIntegracionTest` | Integración (MariaDB) | 3 | 0 | 0 | 0 |
| `venta` | `CalificacionServiceTest` | Unitaria | 4 | 0 | 0 | 0 |
| `venta` | `HistorialVentasServiceTest` | Unitaria | 2 | 0 | 0 | 0 |
| `venta` | `VentaIntegracionTest` | Integración (MariaDB) | 7 | 0 | 0 | 0 |
| `venta` | `VentaServiceTest` | Unitaria | 6 | 0 | 0 | 0 |
| `ventaagrupada` | `RepartoTest` | Unitaria | 3 | 0 | 0 | 0 |
| `ventaagrupada` | `VentaAgrupadaIntegracionTest` | Integración (MariaDB) | 6 | 0 | 0 | 0 |
| **Total** | | | **268** | 0 | 0 | 0 |

## Notas

- Un `@ParameterizedTest` cuenta un caso por cada conjunto de datos.
- `ArquitecturaTest` verifica las 5 reglas de arquitectura de CLAUDE.md §5.3.
- Los casos de prueba por caso de uso están en [casos-de-prueba.md](casos-de-prueba.md).
- Las pruebas de seguridad están en [informe-pruebas-seguridad.md](informe-pruebas-seguridad.md).
