# openmrs-module-emar — Electronic Medication Administration Record (eMAR)

OpenMRS backend module (`.omod`, module id **`emar`**, package `org.openmrs.module.emar`) that records **medication
administration** against the medication order and publishes it as FHIR R4 **`MedicationAdministration`** through
`fhir2`, **without modifying OpenMRS or fhir2, without tables of its own and without Liquibase changesets**. Each
record is a «Medication Administration» **encounter** with an **obs group** linked to the order (`obs.order`); records
therefore stay in the health record even if the module is removed.

Frontend: the O3 microfrontend `openmrs-esm-emar-app`. Frontend contract: **[`docs/API.md`](docs/API.md)**.

Requirements: OpenMRS core 2.8.x (tested with 2.8.9), fhir2 4.3.0, webservices.rest 3.5.0 (as in the O3 Reference
Application 3.7.1), Java 21 on the server (compiled with `release 8`).

> **Healthcare disclaimer.** This software is distributed under the MPL 2.0 with the OpenMRS Healthcare Disclaimer
> (see [LICENSE](LICENSE)). It is not a substitute for clinical judgement, and each deployment is responsible for its
> own regulatory compliance. Country-specific mappings of rules and settings live in
> [`docs/regulatory-profiles/`](docs/regulatory-profiles/).

## What it does

| Function | How |
|---|---|
| Given / not given against an **active** order | time (default now), dose/unit/route (default: the order's), site, lot number and expiration date, note; performer = the user's provider; location = the visit's |
| Not given | **coded** reason required (+ detail); «patient refused» is flagged so that the UI asks to notify the prescriber |
| Ad hoc (verbal or emergency order) | ordering clinician (provider) + modality + reason required → «pending regularization» with a deadline (`emar.regularizationDeadlineHours`) and a worklist; the clinician regularizes it with an order (not retroactive) |
| Late entry | if the time is earlier than now − `emar.lateEntryWindowMinutes`, a reason is required and the record is flagged; `date_created` is never edited |
| Corrections | nothing is deleted: the current version is **voided** with the reason and a new one is created with `previous_version`, «correction reason» and «corrected field»; «entered in error» = a correction with status `entered-in-error`; version history |
| Countersignature | users with only `eMAR: Record With Countersignature` (technician, intern, student) create «pending» records; someone else with `eMAR: Countersign` countersigns them (never the same provider) |
| Record locks | see below |
| Suspected adverse drug reaction (ADR) | obs group in the same encounter; worklist with a reporting deadline by severity (`emar.adrSevereReportingDeadlineHours`, default 24 h; `emar.adrNonSevereReportingDeadlineHours`, default 72 h) and a «notified» mark |
| Confidentiality | medications in `emar.restrictedMedicationConcepts` (e.g. HIV, mental health) are shown as «Restricted treatment» without `eMAR: View Restricted Medications`, and carry `meta.security` = `R` |
| Audit | one JSON event per read, write, denial and record-lock rejection (logger `org.openmrs.module.emar.AUDIT`) |

### Record locks

1. **AOP advice** (`config.xml`) on `ObsService`, `EncounterService` and `PatientService`: rejects with **403**
   `saveObs/voidObs/unvoidObs/purgeObs` and `save/void/unvoid/purgeEncounter` on eMAR obs or encounters that do not come
   from the module (REST `/obs`, `/encounter`, legacy UI, other modules), **including for superusers**. Patient merge
   and patient void/unvoid are allowed and audited.
2. **Hibernate interceptor** (`RecordLockInterceptor`): for writes that bypass the services (e.g. FHIR `DELETE` of
   `Observation`, which fhir2 performs through its DAO): rejects inserts and updates outside the module and **every
   purge**.

## Build

```bash
./build.sh                 # Maven in Docker (maven:3.9-eclipse-temurin-21): unit tests + .omod
./build.sh -DskipTests
# → omod/target/emar-<version>.omod (≈ 100 KB; only the module's own classes)
```

## Install

1. **Metadata** (before or together with the module): copy `initializer-config/` into the distribution's Initializer
   configuration, in their own subfolders: `concepts/emar/`, `encountertypes/emar/`, `encounterroles/emar/`,
   `privileges/emar/`, `roles/emar/` (and, optionally, `globalproperties/emar/`). Stable UUIDs with the prefix
   `5c1bac4d-4152-4000-8000-000000000` (concepts, encounter type and role); privileges and roles use random UUIDs.
2. Grant roles: make the institution's roles **inherit** `eMAR: Nurse`, `eMAR: Supervised Recorder`,
   `eMAR: Physician`, `eMAR: Pharmacovigilance Officer` or `eMAR: Restricted Medications Viewer`, or list the
   privileges directly.
3. Put `emar-<version>.omod` in the distribution's modules (requires `fhir2` and `webservices.rest`) and start.
   Check: `GET /ws/fhir2/R4/metadata` lists `MedicationAdministration`;
   `GET /ws/rest/v1/module/emar?v=full` → `started: true`.
4. Audit visible in the log: native global property `log.level` = `…,org.openmrs.module.emar.AUDIT:info`.

## Configuration (optional global properties; no row = default)

| Property | Default | What |
|---|---|---|
| `emar.lateEntryWindowMinutes` | 30 | minutes after which an entry is late (0 = no control) |
| `emar.regularizationDeadlineHours` | 24 | deadline to regularize an ad hoc administration |
| `emar.requireActiveVisit` | true | without an active visit → 422 `EMAR_NO_ACTIVE_VISIT` |
| `emar.restrictedMedicationConcepts` | `…170` | drug concepts or sets with reinforced confidentiality |
| `emar.requiredProviderAttributeTypes` | empty | provider attribute type uuids required to record without countersignature (e.g. professional registration) |
| `emar.adrSevereReportingDeadlineHours` | 24 | reporting deadline of a severe suspected ADR |
| `emar.adrNonSevereReportingDeadlineHours` | 72 | reporting deadline of a mild or moderate suspected ADR |
| `emar.uuid.<conceptKey>`, `emar.uuid.encounterType`, `emar.uuid.performerRole`, `emar.uuid.ordererRole`, `emar.uuid.countersignerRole` | the Initializer ones | to use the distribution's own metadata (`<conceptKey>` is the camelCase name of `ConceptKey`, e.g. `emar.uuid.administrationRecord`) |

**Languages.** Messages returned by the API are in `omod/src/main/resources/messages.properties` (English) and
`messages_es.properties` (Spanish), resolved in the user's locale. The Spanish names of the encounter type and
encounter roles are served the same way (`ui.i18n.EncounterType.name.<uuid>`, `ui.i18n.EncounterRole.name.<uuid>`).
Concepts have `en` and `es` names in the Initializer CSV.

## Privileges and roles

| Privilege | Grants |
|---|---|
| `eMAR: View` | read and search administrations, history, configuration |
| `eMAR: Record` | record as an independent professional |
| `eMAR: Record With Countersignature` | record as «pending countersignature» |
| `eMAR: Record Ad Hoc` | record without a prior order |
| `eMAR: Correct` | correct or mark as entered in error |
| `eMAR: Countersign` | countersign; countersignature worklist |
| `eMAR: Regularize` | regularize ad hoc records; regularization worklist |
| `eMAR: Manage Pharmacovigilance` | suspected ADR worklist; mark as notified |
| `eMAR: View Restricted Medications` | see the name of restricted medications |

| Role (`initializer-config/roles/emar/`) | Privileges |
|---|---|
| `eMAR: Nurse` | View, Record, Record Ad Hoc, Correct, Countersign |
| `eMAR: Supervised Recorder` | View, Record With Countersignature |
| `eMAR: Physician` | View, Record, Record Ad Hoc, Correct, Countersign, Regularize |
| `eMAR: Pharmacovigilance Officer` | View, Manage Pharmacovigilance |
| `eMAR: Restricted Medications Viewer` | View Restricted Medications |

**Why privileges live in Initializer and not in `config.xml`.** With Initializer they have a **stable UUID**, are
versioned together with the roles that use them (Initializer loads privileges before encounter types and roles) and
the module **creates no rows** by itself. Declared in `config.xml`, the core creates them on every start with a random
UUID, treats them as core privileges and leaves them behind after uninstalling (`OpenmrsUtil.getCorePrivileges`,
`ModuleFactory.java:729`). Without the configuration the module only works for superusers and the activator logs a
warning. Inside its operations the module uses core *proxy* privileges (`Get/Add/Edit Observations`, `Encounters`, …):
a clinical role only needs the eMAR privileges.

> Initializer does not rename privileges or roles that already exist with the same UUID
> (`PrivilegesCsvParser`/`RolesCsvParser`: «A privilege name cannot be edited»). When upgrading from a deployment that
> used other privilege/role names with these UUIDs, see the migration notes of that deployment.

## API (summary; details and error codes in [`docs/API.md`](docs/API.md))

```bash
B=http://localhost:8080/openmrs
# Record against an order (dose and route from the order)
curl -u "$U:$P" -H 'Content-Type: application/fhir+json' -X POST $B/ws/fhir2/R4/MedicationAdministration -d '{
 "resourceType":"MedicationAdministration","status":"completed",
 "subject":{"reference":"Patient/<uuid>"},"request":{"reference":"MedicationRequest/<order uuid>"}}'
# Search
curl -u "$U:$P" "$B/ws/fhir2/R4/MedicationAdministration?patient=<uuid>&status=completed&effective-time=ge2026-10-26"
# Correct, countersign, regularize, suspected ADR, worklists
curl -u "$U:$P" -H 'Content-Type: application/json' -X POST $B/ws/rest/v1/emar/administration/<uuid>/correction \
  -d '{"reason":"Typed 1 mL; 0.5 mL was given","correctedFields":["dose"],"changes":{"dose":0.5}}'
curl -u "$U:$P" -X POST -H 'Content-Type: application/json' $B/ws/rest/v1/emar/administration/<uuid>/countersign -d '{}'
curl -u "$U:$P" $B/ws/rest/v1/emar/pending/countersign
curl -u "$U:$P" $B/ws/rest/v1/emar/administration/<uuid>/history
```

Errors: 403 for a missing privilege (also in FHIR: the provider converts the exception; fhir2 4.3.0 would answer 500),
422 with an `EMAR_…` code for a rule, 404, 400.

## Uninstall (procedure verified on a test server on 26-Oct-2026, under the module's previous id)

1. Remove the `.omod` from the distribution **and** from `/openmrs/data/modules` (the reference Docker image does not
   empty that folder: `startup-init.sh:95` quotes the wildcard) and restart.
2. Do **not** delete encounters or obs: they are health records. Without the module they read as `Encounter` and
   `Observation`.
3. Optional, for a literal «no trace»: delete the `emar.started` and `emar.mandatory` rows from `global_property`
   (written by the core when starting any module).
4. Metadata: concepts stay (existing obs use them); the encounter type and roles are retired with Initializer
   (`Void/Retire` = true). Privileges cannot be retired: remove them from the roles.
5. Verification (schema snapshot before/after): **0 differences** in tables, columns, `liquibasechangelog` and
   privileges; only the 2 rows of step 3. With the module removed: FHIR `MedicationAdministration/{id}` → 404, the same
   uuid as `Observation` → 200.

## Tests

- Unit (36): `api/src/test` — rules, FHIR translator, obs mapper, service with a mocked core, record locks,
  configurable deadlines. Run with `./build.sh`.
- Integration: `test-integration/01-prepare.sh` and `test-integration/02-integration.sh` against a **disposable**
  server (never a production or pilot instance), with fictitious data (patient 99999901, notes «HTEST»). Configure
  `test-integration/env.sh` from `env.example.sh`. The previous identifiers passed 50/50 cases on 26-Oct-2026; the
  translated suite has not been re-run yet.

## Known limitations

- **FHIR `DELETE`/`PUT` of `Observation` or `Encounter` on an eMAR record** answers **500** (stopped by the Hibernate
  interceptor; fhir2 does not translate the exception). The data stays intact.
- The record locks depend on an id index loaded at startup; if the Initializer configuration is installed after the
  module, the index is completed on the first eMAR operation (≤ 60 s). Until then only the advice acts.
- The countersigner is stored as an encounter provider (role «Countersigner»). There is no digital signature.
- The obs group also appears in FHIR `Observation?patient=` (double representation, like `Immunization`).
- `meta.security` = `HTEST` sent through FHIR is not persisted.
- No active notifications (prescriber on «patient refused», pharmacovigilance on an ADR): only worklists.
  `configuration.reasonsNotGiven[].notifyPrescriber` flags the case for the frontend.
- The audit trail is a log; storage, retention and patient access belong to the health information system.
- Unrelated issue seen during testing: voiding an order through REST (`DELETE /order`) fails in webservices.rest with
  `Person.addresses … no longer referenced` (the tests stop orders with a `DISCONTINUE` order instead).

## Roadmap (hospital scope)

Scheduled doses computed from the frequency, editable schedule and shifts; per-shift grid; computed missed/late doses;
supervisor validation; ward view and alerts on the bed card (`esm-ward-app`); printable administration chart with the
professional registration; controlled substances with wasted quantity and witness; privileges to print/export/
validate/schedule/record controlled substances; ward-view performance testing; digital signature integration.

## License

[Mozilla Public License 2.0 with Healthcare Disclaimer](LICENSE) (MPL 2.0 HD), the license of OpenMRS.
