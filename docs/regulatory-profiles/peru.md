# Perfil regulatorio: Perú

Correspondencia entre las reglas y la configuración del módulo eMAR y la normativa peruana. El código y los
metadatos del módulo son neutrales; las referencias normativas viven **solo aquí**. Las citas se trasladaron sin
cambios desde la versión 0.1.0 del módulo (código, descripciones de metadatos y README), donde se escribieron contra
la norma; este documento no las reinterpreta. Antes de una auditoría, contrastarlas con el texto vigente de cada norma.

Leyenda: ✅ cubierto por el módulo · ⚙️ cubierto por configuración · ⏳ pendiente (fuera del alcance actual) ·
🔒 depende de un tercero.

## 1. Reglas del módulo → norma

| Regla / función del módulo | Dónde está | Norma |
|---|---|---|
| Registro administrada / no administrada contra una orden vigente | `EmarServiceImpl.record` | ✅ Directiva 373, N1.CEX.04.09-10 y N2.HOS.03.03 |
| «No administrada» exige motivo codificado (+ detalle) | `EMAR_NOT_DONE_REASON_REQUIRED`; concepto `…111` | ✅ Directiva 373, N2.HOS.03.03 |
| Tipo de administración (programada, dosis única, PRN, ad hoc) | concepto `…118` | ✅ Directiva 373, N2.HOS.03.04 |
| Ad hoc (indicación verbal o de urgencia) con médico indicante y regularización | `EMAR_AD_HOC_*`, `emar.regularizationDeadlineHours` | ⚙️ sin norma específica: criterio institucional (plazo de 24 h por defecto) |
| Registro tardío: motivo obligatorio fuera de la ventana; `date_created` no editable | `EmarRules.isLate`, `emar.lateEntryWindowMinutes` | ⚙️ NTS 139, 4.3.3 a; DS 009-2017-SA, art. 47 c; Directiva 343, 6.2.4 (ventana de 30 min por defecto: criterio institucional) |
| Correcciones: nueva versión con motivo y «dato corregido»; la anterior se anula, nunca se borra | `EmarServiceImpl.correct` | ✅ DS 009-2017-SA, arts. 46-47 (art. 47 c: «precisando la ubicación del error») |
| Una omisión no se corrige: se registra como registro tardío | API §5.4 | ✅ DS 009-2017-SA, art. 47 c |
| Cerrojos: obs y encuentros del registro solo se escriben desde el módulo | `RecordLockAdvice`, `RecordLockInterceptor` | ✅ DS 009-2017-SA, arts. 46-47 |
| Purga siempre rechazada (conservación de la historia clínica) | `RecordLockInterceptor.onDelete` | ✅ NTS 139, 4.3.2 (conservación de 20 años) |
| Refrendo: técnico, interno o estudiante → «pendiente de refrendo»; refrenda otro profesional | `eMAR: Record With Countersignature`, `eMAR: Countersign` | ✅ NTS 139, 5.3.2 d; Ley 27669, art. 7 b |
| Registrar sin refrendo exige atributos del proveedor (colegio, colegiatura, profesión según IEDS 007, vínculo) | `emar.requiredProviderAttributeTypes` | ⚙️ Directiva 343, 6.1.4 (vacío por defecto: la institución define los tipos de atributo) |
| «Rechazo del paciente» → avisar al médico tratante para documentar la negativa | `reasonsNotGiven[].notifyPrescriber` | ✅ DS 027-2015-SA, art. 17 (solo aviso en pantalla; sin notificación activa) |
| Sospecha de reacción adversa registrada desde la administración | `/emar/administration/{uuid}/suspected-adr` | ✅ NTS 139, 4.2.10; Ley 29459, art. 36 |
| Plazo del **profesional** para avisar al responsable de farmacovigilancia: grave 24 h, leve y moderada 72 h | `emar.adrSevereReportingDeadlineHours` = 24, `emar.adrNonSevereReportingDeadlineHours` = 72 (valores por defecto) | ⚙️ NTS 123 (RM 539-2016-MINSA), num. 6.10 b |
| Plazos del establecimiento (24 h / 15 días) y de la farmacia (7 / 30 días) | — | ⏳ fuera del módulo (RM 810-2024 para farmacia) |
| Confidencialidad reforzada (VIH, salud mental): nombre oculto y `meta.security` = `R` | `emar.restrictedMedicationConcepts`, `eMAR: View Restricted Medications` | ⚙️ Ley 26626, art. 5; Ley 30947, art. 4.4 (el conjunto `…170` viene vacío: cargar antirretrovirales y psicofármacos) |
| Auditoría de lecturas, escrituras, denegaciones y rechazos | logger `org.openmrs.module.emar.AUDIT` | ✅ DS 009-2017-SA, arts. 31 f y 32; DS 016-2024-JUS, art. 46.3 (almacenamiento y retención: capa transversal 🔒) |
| Aviso «Registro sin firma digital» (historia clínica informatizada) | frontend: `showUnsignedNotice` = `true` | ⚙️ NTS 139 (historia informatizada vs. electrónica); firma digital: Ley 27269 e IOFE 🔒 |
| Hoja de Control imprimible con colegiatura | — | ⏳ NTS 139, 5.2.2 3 |
| Controlados: cantidad desechada y testigo | — | ⏳ DS 023-2001-SA |

## 2. Configuración recomendada para un establecimiento peruano

Valores que reproducen el comportamiento de la versión 0.1.0 (todos coinciden con los valores por defecto del
módulo, salvo los que dependen de la institución):

| Propiedad global | Valor | Nota |
|---|---|---|
| `emar.lateEntryWindowMinutes` | 30 | criterio institucional |
| `emar.regularizationDeadlineHours` | 24 | criterio institucional |
| `emar.requireActiveVisit` | true | |
| `emar.adrSevereReportingDeadlineHours` | 24 | NTS 123, 6.10 b |
| `emar.adrNonSevereReportingDeadlineHours` | 72 | NTS 123, 6.10 b |
| `emar.restrictedMedicationConcepts` | `5c1bac4d-4152-4000-8000-000000000170` (con miembros) o un conjunto propio | Ley 26626; Ley 30947 |
| `emar.requiredProviderAttributeTypes` | uuid de los tipos de atributo de proveedor de colegio, colegiatura, profesión y vínculo | Directiva 343, 6.1.4 |

Frontend (`openmrs-esm-emar-app`): `showUnsignedNotice` = `true` mientras no exista firmador IOFE.

## 3. Textos con la cita normativa (opcional)

Los textos que se muestran al usuario son neutrales. Para que la pantalla muestre la cita normativa, como en la
versión 0.1.0:

**Frontend** — *Translation overrides* de O3 en la configuración de la distribución
(`esm-config`: `module-config.ts`, clave reservada `"Translation overrides"`):

```json
{
  "openmrs-esm-emar-app": {
    "Translation overrides": {
      "es": {
        "refusalDetail": "Avise al médico tratante: debe documentar la negativa del paciente (DS 027-2015-SA art. 17).",
        "suspectedAdrHelp": "Al guardar se abrirá el registro de la sospecha (Ley 29459 art. 36)."
      }
    }
  }
}
```

**Backend** — mensajes del módulo con la cita, por el dominio `messageproperties` de Initializer
(archivo `messageproperties/<institución>/emar-pe_es.properties`, caracteres no ASCII como escapes Unicode):

```properties
emar.error.lateEntryReasonRequired=Registro tardío: indique el motivo (NTS 139, 4.3.3 a)
emar.error.correctionFieldRequired=Indique qué dato se corrige (correctedFields) y el cambio (DS 009-2017-SA art. 47 c)
emar.error.recordLocked=Los registros de administración de medicamentos (MAR) no se modifican por esta vía: use la corrección con motivo del módulo MAR (DS 009-2017-SA arts. 46-47)
```

❓ No verificado: que un mensaje cargado por Initializer prevalezca sobre el mismo código del `messages_es.properties`
del módulo. Comprobarlo en una instancia de prueba antes de depender de ello.

## 4. Bloqueantes regulatorios que el módulo no resuelve

Acreditación SIHCE (Directiva 373, num. 5.11), firma digital IOFE (Ley 27269), alojamiento (Directiva 343) y datos
personales sensibles (Ley 29733): dependen de la distribución y de la institución, no de este módulo.
