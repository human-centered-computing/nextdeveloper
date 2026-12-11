[English](README.md) · [Türkçe](README.tr.md) · [Deutsch](README.de.md) · [العربية](README.ar.md) · [Kurmancî](README.ku.md) · [Español](README.es.md) · [简体中文](README.zh-CN.md) · [日本語](README.ja.md)

# NextDeveloper — Fábrica de software centrada en las personas

![Dos personas desarrollan y revisan un prototipo de madera y cobre, del boceto a la prueba.](assets/module-cover.jpg)

> Resumen en español. Para las especificaciones completas, la tabla de roles detallada y las actualizaciones, consulta el [README canónico en inglés](README.md).

NextDeveloper coordina la entrega de software mediante colaboración entre personas e IA, verificación independiente y entrega de código abierto. No controla los repositorios ni los sistemas operativos de otros productos: cada producto conserva su repositorio, mantenedor, ciclo y licencia.

## Entrega de extremo a extremo

La [entrega vinculada a una revisión](docs/END-TO-END-DELIVERY.md) añade un checkout real, 12 controles humanos obligatorios, contribuciones humanas y de IA, publicación del commit exacto y operaciones configuradas de compilación, salud, despliegue y reversión. Se habilita de forma explícita por tarea con alcance definido; el piloto sintético sigue disponible. El despliegue institucional en vivo es una acción separada del operador.

Los [espacios especializados](docs/MODULE-WORKSPACES.md) conservan informes por función, decisiones humanas independientes e historial; incluye [ejemplos de identidad y permisos](config/module-access.example.json). Aprobar un informe local no autoriza publicar el producto.

## Versión candidata 0.1.0-rc.1 y límites

El piloto añade paquetes persistentes de varios archivos, exportación ZIP autenticada, validación estricta de rutas y pruebas, delegación y lectura autorizadas por proyecto, trabajadores internos sin acceso interactivo y recuento declarado de contribuciones humanas y de IA para la revisión actual. La interfaz disponible está en inglés, turco, alemán y árabe RTL. Consulte la [validación](docs/RELEASE-0.1.0-rc.1.md).

La línea base Git es sintética. La ejecución de pruebas generadas está desactivada por defecto y requiere un ejecutor desechable sin credenciales. La automatización no sustituye la revisión humana independiente. El candidato privado no es un despliegue en producción.

Fase A: Java 21 sin dependencias y 12 pruebas de aceptación en `core/`; Spring Boot 3.4.5 y PostgreSQL 17 en `service/`, con NextID OIDC JWT, reenvío opcional NextLog, Git aislado, autocorrección limitada, análisis del commit exacto y adaptadores de IA configurables con modo de prueba determinista. `ui/` funciona en `/nextdeveloper/`. Los servicios reales de IA requieren configuración del operador; no se proporcionan credenciales GitHub de escritura, autorización de producción, NextHuman fase B ni blockchain NextContribution (solo simulación).

```bash
mvn -B verify
python3 -m unittest discover -s tests -v
docker compose up -d --build
./scripts/docker-smoke-test.sh
```

## Roles y espacios

| Rol | Espacio | Alcance |
| --- | --- | --- |
| Orquestador | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) | Coordina asignaciones, dependencias, entregas y escalaciones; enlaza revisiones exactas. No amplía permisos ni se aprueba. |
| Analista | [NextRoadmap](https://github.com/human-centered-computing/nextroadmap) | Revisa necesidades, requisitos, alternativas, reutilización, riesgos y aceptación. Mantiene el análisis y remite cambios a revisión, sin autorizar desarrollo. |
| Arquitecto de transformación centrada en las personas | [Next Human-Centered Transformation Architect](https://github.com/human-centered-computing/nexthumancenteredtransformationarchitect) | Incluye a las personas afectadas; compara cambios o no cambios y define indicadores de beneficio, daño y derechos. Coordina NextResult y NextAudit, sin sustituir la arquitectura técnica. |
| Arquitecto | [NextArchitecture](https://github.com/human-centered-computing/nextarchitecture) | Convierte requisitos revisados en límites de dominio, propiedad de datos, contratos, rendimiento y resiliencia; somete ADR y alternativas a revisión. |
| Diseñador UX/UI | [NextDesign](https://github.com/human-centered-computing/nextdesign) | Crea flujos, identidades y prototipos originales, con accesibilidad, localización y aprobación humana antes de implementar. No copia interfaces privadas. |
| Desarrollador | [NextDeveloper](https://github.com/human-centered-computing/nextdeveloper) · [NextCode](https://github.com/human-centered-computing/nextroadmap/tree/main/NextCode) | Implementa en el repositorio del producto dentro del alcance autorizado; conserva la procedencia y tramita PR con pruebas y límites. No aprueba ni publica sus cambios por sí solo. |
| Especialista en código abierto | [NextOpenSource](https://github.com/human-centered-computing/nextopensource) | Evalúa Core, versiones, licencias, dependencias, mantenimiento, seguridad y límites de adaptación. Conserva historia y créditos y somete su recomendación a revisión. |
| Especialista de pruebas | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Verifica funcionalidad, integración, regresión, rendimiento y accesibilidad de forma independiente; registra revisiones, procedimientos, resultados, fallos y repetición. |
| Especialista de seguridad | [NextSecurity](https://github.com/human-centered-computing/nextsecurity) | Modela amenazas y revisa privacidad, accesos y cadena de suministro dentro del alcance aprobado; documenta correcciones, pruebas depuradas y nueva verificación. No autoriza publicaciones. |
| Auditor | [NextAudit](https://github.com/human-centered-computing/nextroadmap/tree/main/NextAudit) | Revisa independientemente pruebas de revisiones concretas, licencias y gobernanza. Registra conflictos y límites; no modifica ni avala su propio trabajo. |
| DevOps | [NextDevOps](https://github.com/human-centered-computing/nextdevops) | Prepara compilaciones reproducibles, procedencia, despliegue y reversión, continuidad y copias. El despliegue y las credenciales requieren autorización separada. |
| Responsable humano de aprobación | [NextApproval](https://github.com/human-centered-computing/nextroadmap/tree/main/NextApproval) | Una persona autorizada revisa riesgos, pruebas, hallazgos y revisión exacta antes de decidir. Registra el motivo y repite la revisión cuando cambia la revisión. La IA no puede sustituirla. |

Todos los roles menos el responsable de aprobación pueden ser humanos, de IA o híbridos con autorización. NextDeveloper coordina sin duplicar registros; NextSecurity abarca pruebas y seguridad. Los módulos pendientes enlazan a análisis, no a integraciones operativas ni autorizaciones de producción.

## Arquitectura

Java/Spring Boot modular; Temporal es candidato. Ejecución por rol, revisión independiente y aprobación humana. Proveedores de IA intercambiables; desarrollo propio o adaptación que preserva el origen. Colaboración GitHub, continuidad local, experiencia original, accesibilidad, pruebas reproducibles, seguridad, licencias y pruebas de contribución e impacto.

La publicación de código abierto requiere revisión. AGPL-3.0 es la licencia por defecto y el código de origen conserva su licencia aplicable.

[Arquitectura](docs/ARCHITECTURE.md) · [Hoja de ruta](docs/ROADMAP.md) · [Roles](agents/README.md) · [Flujo de trabajo](workflows/README.md) · [Seguridad](security/README.md) · [Políticas HCC](https://github.com/human-centered-computing/.github/blob/main/POLICIES.md) · [Reparación del espacio](docs/PROJECT-WORKSPACE-REPAIR.md)

## Portal API y privacidad

El portal `/nextdeveloper/<module-id>` muestra guías y versiones de API; `/nextdeveloper/docs` lista los módulos institucionales. Muestra revisiones, idioma original de respaldo, descargas locales y avisos de contratos ausentes; no ejecuta ejemplos ni concede derechos. El enmascaramiento externo NextAI es obligatorio; el interno es configurable. Los controles de pausa, acceso y tamaño también afectan la asistencia heredada. [Uso de la API](https://github.com/human-centered-computing/nextai/blob/main/docs/API-USAGE.md).
