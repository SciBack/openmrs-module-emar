# eMAR module API (`emar`) — frontend contract

> Contract version: **emar 0.2.0** · OpenMRS core 2.8.x · fhir2 4.3.0 · webservices.rest 3.5.0.
> Behaviour is the one integration-tested on 26-Oct-2026 (50/50 cases) under the module's previous identifiers;
> 0.2.0 renames identifiers, paths, JSON fields and codes to English (see «Changes»). The integration suite was
> translated to the new names (`test-integration/`) but has not been re-run with them yet.

Base: `/openmrs`. Authentication: the O3 session (`JSESSIONID` cookie) or Basic. Dates: ISO 8601 with offset
(`2026-10-23T10:15:00-05:00`). The whole API reads and writes **encounter + obs group** (no tables of its own).

- **FHIR R4** `/ws/fhir2/R4/MedicationAdministration` → read, search and **create** (scheduled or ad hoc).
- **REST** `/ws/rest/v1/emar/...` → only what FHIR does not provide: configuration, correction, countersignature,
  regularization, suspected adverse drug reaction (ADR), history and worklists.

Texts returned by the API (error messages, the «Restricted treatment» label) follow the user's locale through the
module's `messages*.properties` (English and Spanish are shipped). Codes, field names and values are not localized.

## 1. Fixed identifiers (shipped Initializer configuration, `initializer-config/`)

Common prefix `5c1bac4d-4152-4000-8000-000000000` + 3 digits. They can be overridden with the global properties
`emar.uuid.*` (see the README), but the frontend **must not** hard-code them: it reads them from
`GET /emar/configuration`.

| What | UUID (suffix) |
|---|---|
| Encounter type «Medication Administration» | `…201` |
| Encounter role «Medication administrator (MAR)» (who administers) | `…211` |
| Encounter role «Ordering clinician (MAR)» (ad hoc) | `…212` |
| Encounter role «Countersigner (MAR)» | `…213` |
| Group concept «Medication administration record» | `…101` |
| Group concept «Suspected adverse drug reaction» | `…150` |

## 2. Privileges

| Privilege | Grants |
|---|---|
| `eMAR: View` | read and search administrations, history, configuration |
| `eMAR: Record` | record as an independent professional (no countersignature) |
| `eMAR: Record With Countersignature` | record as «pending countersignature» (technician, intern, student) |
| `eMAR: Record Ad Hoc` | record without a prior order (verbal or emergency order) |
| `eMAR: Correct` | correct or mark as «entered in error» (new version with a reason) |
| `eMAR: Countersign` | countersign pending records and see the countersignature worklist |
| `eMAR: Regularize` | link the order that regularizes an ad hoc record and see the regularization worklist |
| `eMAR: Manage Pharmacovigilance` | suspected ADR worklist and marking them as notified |
| `eMAR: View Restricted Medications` | see the name of medications with reinforced confidentiality |

Recording a suspected ADR requires `eMAR: Record` or `eMAR: Record With Countersignature`.
`GET /emar/configuration` returns the current user's privileges (`user.privileges`) to show or hide actions.

## 3. Errors

| HTTP | When | Body |
|---|---|---|
| 400 | Malformed parameters (search without `patient`/`request`, invalid JSON, unreadable date) | FHIR: `OperationOutcome`; REST: `{"error":{"code":"EMAR_BAD_REQUEST","message":…}}` |
| 401 | No session | standard |
| 403 | A privilege (`eMAR: …` or core) is missing. **Never 500** | FHIR: `OperationOutcome` (`forbidden`); REST: webservices.rest standard |
| 404 | The uuid is not a current eMAR record | FHIR: `OperationOutcome`; REST: `{"error":{"code":"EMAR_NOT_FOUND",…}}` |
| 422 | A clinical rule is broken (list below) | FHIR: `OperationOutcome` with `issue[0].details.coding[0]` = `{system: "http://fhir.openmrs.org/code-system/emar-error", code}`; REST: `{"error":{"code":…,"message":…}}` |

422 codes (`code`):

| Code | Rule |
|---|---|
| `EMAR_PATIENT_NOT_FOUND` | `subject` does not exist |
| `EMAR_NO_ACTIVE_VISIT` | the patient has no active visit started before the effective time (the UI should offer to start one) |
| `EMAR_INVALID_ORDER` | `request` does not exist, is not a drug order or belongs to another patient |
| `EMAR_ORDER_NOT_ACTIVE` | the order was stopped or expired at the effective time → record as ad hoc |
| `EMAR_MEDICATION_ORDER_MISMATCH` | `medicationReference` differs from the order's `Drug` |
| `EMAR_MEDICATION_REQUIRED` | ad hoc (or an order without `Drug`) without `medicationReference` |
| `EMAR_FUTURE_DATETIME` | effective time in the future (2 min tolerance) |
| `EMAR_LATE_ENTRY_REASON_REQUIRED` | effective time earlier than now − `lateEntryWindowMinutes` without a late-entry reason |
| `EMAR_NOT_DONE_REASON_REQUIRED` | `not-done` without a coded reason |
| `EMAR_INVALID_TYPE` | inconsistent `administration-type`: `ad-hoc` with `request`, or another type without `request` |
| `EMAR_INVALID_STATUS` | status other than `completed` / `not-done` on creation («entered in error» only through a correction) |
| `EMAR_AD_HOC_ORDERER_REQUIRED` | ad hoc without the ordering clinician (provider) |
| `EMAR_AD_HOC_MODALITY_REQUIRED` | ad hoc without modality (verbal / emergency) |
| `EMAR_AD_HOC_REASON_REQUIRED` | ad hoc without a reason |
| `EMAR_USER_WITHOUT_PROVIDER` | the user has no associated provider |
| `EMAR_PERFORMER_MISMATCH` | a `performer` different from the user's provider was sent (the performer is always the recorder) |
| `EMAR_PROVIDER_CREDENTIALS_MISSING` | `eMAR: Record` but the required provider attributes are missing (and no `eMAR: Record With Countersignature`) |
| `EMAR_INVALID_CONCEPT` | a code (reason, route, site, unit) is not a valid concept |
| `EMAR_CORRECTION_REASON_REQUIRED` | correction without a reason |
| `EMAR_CORRECTION_FIELD_REQUIRED` | correction without «corrected field» or without changes |
| `EMAR_RECORD_NOT_CURRENT` | correcting/countersigning a voided version (use the current one, see history) |
| `EMAR_COUNTERSIGN_NOT_PENDING` | the record is not pending countersignature |
| `EMAR_COUNTERSIGN_OWN_RECORD` | the countersigner is the same provider who recorded |
| `EMAR_NOT_AD_HOC` | regularization of a record that is not an ad hoc pending regularization |
| `EMAR_ADR_INCOMPLETE` | suspected ADR without description, severity or identification date, or with inconsistent dates |
| `EMAR_ADR_ALREADY_NOTIFIED` | the suspected ADR was already notified |
| `EMAR_CONFIGURATION_INCOMPLETE` | missing metadata (concepts, encounter type or role): install the Initializer configuration |

**Record locks** (not API, but the frontend must know): the obs and the encounter of an administration **cannot be
edited, voided, unvoided or purged** through `/ws/rest/v1/obs`, `/ws/rest/v1/encounter` or FHIR
`Observation`/`Encounter`. REST answers **403**; the generic FHIR routes answer an error (500 from fhir2, see the
README «Known limitations»). To change something: `POST /emar/administration/{uuid}/correction`.

## 4. FHIR `MedicationAdministration`

Extension base URL: `http://fhir.openmrs.org/ext/emar/` (one constant, `EmarConstants.EXT`). Below, `…/` stands for
that base.

### 4.1 Create — `POST /ws/fhir2/R4/MedicationAdministration` → `201` with the resource

Scheduled (against an active order). The minimum is `status`, `subject` and `request`; dose, unit and route come from
the order when not sent; the default time is now; the performer is always the user's provider.

```json
{
  "resourceType": "MedicationAdministration",
  "status": "completed",
  "subject": { "reference": "Patient/<patient uuid>" },
  "request": { "reference": "MedicationRequest/<DrugOrder uuid>" },
  "effectiveDateTime": "2026-10-23T10:15:00-05:00",
  "dosage": {
    "dose": { "value": 1 },
    "route": { "coding": [ { "code": "<route concept uuid>" } ] },
    "site":  { "coding": [ { "code": "<site concept uuid>" } ] }
  },
  "note": [ { "text": "No incidents" } ],
  "extension": [
    { "url": "http://fhir.openmrs.org/ext/emar/administration-type", "valueCode": "scheduled" },
    { "url": "http://fhir.openmrs.org/ext/emar/lot-number", "valueString": "L2026-118" },
    { "url": "http://fhir.openmrs.org/ext/emar/expiration-date", "valueDate": "2027-05-31" },
    { "url": "http://fhir.openmrs.org/ext/emar/location", "valueReference": { "reference": "Location/<uuid>" } }
  ]
}
```

Not administered: `"status": "not-done"` (no `dosage`, lot number or expiration date: even if sent they are dropped
and **not** inherited from the order) + `statusReason` with the **uuid** of the reason (answers listed in
`configuration.reasonsNotGiven`) and, optionally, its detail in `text`:

```json
"statusReason": [ { "coding": [ { "code": "5c1bac4d-4152-4000-8000-000000000112" } ], "text": "Afraid of needles" } ]
```

Late entry (effective time earlier than now − `lateEntryWindowMinutes`):

```json
{ "url": "http://fhir.openmrs.org/ext/emar/late-entry-reason", "valueString": "Simultaneous emergency" }
```

Ad hoc / verbal or emergency order (no `request`; requires `eMAR: Record Ad Hoc`):

```json
{
  "resourceType": "MedicationAdministration",
  "status": "completed",
  "subject": { "reference": "Patient/<uuid>" },
  "medicationReference": { "reference": "Medication/<Drug uuid>" },
  "effectiveDateTime": "2026-10-23T10:20:00-05:00",
  "reasonCode": [ { "text": "Asthma attack" } ],
  "dosage": { "dose": { "value": 2, "code": "<unit uuid>" }, "route": { "coding": [ { "code": "<route uuid>" } ] } },
  "extension": [
    { "url": "http://fhir.openmrs.org/ext/emar/administration-type", "valueCode": "ad-hoc" },
    { "url": "http://fhir.openmrs.org/ext/emar/ad-hoc-modality", "valueCode": "verbal" },
    { "url": "http://fhir.openmrs.org/ext/emar/orderer", "valueReference": { "reference": "Practitioner/<clinician provider uuid>" } }
  ]
}
```

Values: `administration-type` ∈ `scheduled | single-dose | prn | ad-hoc` (defaults: `scheduled` with an order,
`ad-hoc` without); `ad-hoc-modality` ∈ `verbal | emergency`.

### 4.2 Read — `GET /ws/fhir2/R4/MedicationAdministration/{uuid}` → `200`

Returns the **current version**. The uuid of a voided (corrected) version → `404`; to see it use
`GET /emar/administration/{uuid}/history`. Output fields in addition to the input ones:

| Field | Content |
|---|---|
| `id` | uuid of this version's obs group |
| `meta.lastUpdated` | recording time (`date_created`, not editable) |
| `meta.security` | `{system: "http://terminology.hl7.org/CodeSystem/v3-Confidentiality", code: "R"}` if the medication is restricted |
| `context` | `Encounter/{uuid}` (stable across versions: identifies the record) |
| `performer[].actor` | `Practitioner/{uuid}` + `display` (who administered); `function.coding[0].code` = `performer` |
| `medicationReference` | `Medication/{Drug uuid}` + `display`. If restricted and the user lacks `eMAR: View Restricted Medications`: **no** `medicationReference`; `medicationCodeableConcept.text` = the localized «Restricted treatment» label |
| `dosage.dose` | `value`, `unit` (display name), `code` (concept uuid); `system` UCUM only if the concept has a UCUM mapping (then `code` is the UCUM code) |
| extension `…/countersign-status` | `not-required | pending | countersigned` |
| extension `…/countersigner` / `…/countersign-date` | when countersigned |
| extension `…/regularization-status` | `pending | regularized` (ad hoc only) + `…/regularizing-order` (`MedicationRequest/{uuid}`) |
| extension `…/previous-version` | `MedicationAdministration/{uuid}` of the corrected version |
| extension `…/correction-reason` / `…/corrected-field` (repeatable, `valueCode` = field **code**: `dose`, `date-time`, `route`, `site`, `medication`, `status`, `other`; not a uuid) | for a correction |
| extension `…/late-entry-reason` | reason, for a late entry |
| extensions `…/orderer`, `…/lot-number`, `…/expiration-date`, `…/location`, `…/administration-type`, `…/ad-hoc-modality` | as in 4.1 |

### 4.3 Search — `GET /ws/fhir2/R4/MedicationAdministration?...` → `200` `Bundle`

| Parameter | Example | Note |
|---|---|---|
| `patient` | `patient=<uuid>` | required unless `request` is given |
| `request` | `request=<order uuid>` | administrations of one order |
| `status` | `status=completed,not-done` | `completed | not-done | entered-in-error` |
| `effective-time` | `effective-time=ge2026-10-23&effective-time=lt2026-10-24` | effective time range |

Order: effective time descending. Current versions only. fhir2 pages the bundle (10 by default): use `_count` and
follow `link[next]`.

## 5. REST `/ws/rest/v1/emar`

### 5.1 `GET /emar/configuration` (requires `eMAR: View`)

```json
{
  "encounterType": "5c1bac4d-…-000000000201",
  "encounterRoles": { "performer": "…211", "orderer": "…212", "countersigner": "…213" },
  "parameters": { "lateEntryWindowMinutes": 30, "regularizationDeadlineHours": 24, "requireActiveVisit": true,
                  "adrSevereReportingDeadlineHours": 24, "adrNonSevereReportingDeadlineHours": 72 },
  "reasonsNotGiven": [ { "uuid": "…112", "display": "Patient refused", "notifyPrescriber": true }, … ],
  "administrationTypes": [ { "code": "scheduled", "uuid": "…119", "display": "Scheduled administration" }, … ],
  "adHocModalities": [ { "code": "verbal", "uuid": "…124", "display": "Verbal order" }, … ],
  "correctableFields": [ { "code": "dose", "uuid": "…140", "display": "Corrected field: dose" }, … ],
  "adrSeverities": [ { "code": "severe", "uuid": "…157", "display": "Severe ADR", "reportingDeadlineHours": 24 }, … ],
  "user": { "provider": { "uuid": "…", "display": "…" },
            "recordsWithCountersign": false,
            "privileges": { "view": true, "record": true, "recordWithCountersign": false, "recordAdHoc": true,
                            "correct": true, "countersign": true, "regularize": false,
                            "managePharmacovigilance": false, "viewRestricted": false } }
}
```

`display` values are concept names in the user's locale. `user.recordsWithCountersign` is true when the user's
records will be pending countersignature.

### 5.2 REST representation of a record (`record`)

Used by history and worklists:

```json
{
  "uuid": "…", "encounter": "…", "current": true, "voidReason": null,
  "patient": { "uuid": "…", "display": "…", "identifier": "99999901" },
  "order": "…|null", "medication": { "uuid": "…", "display": "…" }, "restricted": false,
  "status": "completed|not-done|entered-in-error",
  "reasonNotGiven": { "uuid": "…", "display": "…" }, "reasonDetail": "…",
  "effectiveDateTime": "2026-10-23T10:15:00-05:00", "recordedDateTime": "2026-10-23T10:16:02-05:00",
  "recordedBy": { "uuid": "<user>", "display": "…" },
  "dose": 1, "doseUnit": { "uuid": "…", "display": "…", "ucum": "mL|null" }, "route": {…}, "site": {…},
  "lotNumber": "…", "expirationDate": "2027-05-31", "note": "…",
  "type": "scheduled|single-dose|prn|ad-hoc", "adHocModality": "verbal|emergency|null", "adHocReason": "…",
  "orderer": { "uuid": "<provider>", "display": "…" },
  "regularization": { "status": "pending|regularized|null", "order": "…", "dueDate": "…" },
  "lateEntryReason": "reason|null",
  "performer": { "uuid": "<provider>", "display": "…" },
  "location": { "uuid": "…", "display": "…" },
  "countersign": { "status": "not-required|pending|countersigned", "by": {…}, "date": "…", "note": "…" },
  "previousVersion": "…|null", "correctionReason": "…", "correctedFields": ["dose"],
  "suspectedAdrs": [ "<ADR group uuid>" ]
}
```

If `restricted` is `true` and the user lacks `eMAR: View Restricted Medications`, `medication` =
`{ "uuid": null, "display": "<Restricted treatment label>" }`.

### 5.3 `GET /emar/administration/{uuid}/history` (requires `eMAR: View`)

Accepts the uuid of **any** version. Response: `{ "encounter": "…", "current": "<uuid>", "versions": [record…] }`
from the oldest to the current one (voided ones with `current: false` and `voidReason`).

### 5.4 `POST /emar/administration/{uuid}/correction` (requires `eMAR: Correct`) → `201` `record` (new version)

```json
{
  "reason": "Typed 2 mL; 1 mL was given",
  "correctedFields": ["dose"],
  "changes": { "dose": 1 }
}
```

`changes` accepts: `dose`, `doseUnit` (uuid), `route` (uuid), `site` (uuid), `effectiveDateTime`, `medication`
(Drug uuid), `status` (`completed | not-done | entered-in-error`), `reasonNotGiven` (uuid), `reasonDetail`,
`lotNumber`, `expirationDate`, `note`. `correctedFields` ∈ `dose | date-time | route | site | medication | status |
other`. **Entered in error**: `{"reason": "…", "correctedFields": ["status"], "changes": {"status": "entered-in-error"}}`.
The previous version is voided (not deleted) with the reason; the new one carries `previousVersion`. An **omission**
is not corrected: it is recorded as a late entry.

### 5.5 `POST /emar/administration/{uuid}/countersign` (requires `eMAR: Countersign`) → `200` `record`

`{ "note": "Checked with the technician" }` (note optional). The countersigner is the user's provider and cannot be
the one who recorded.

### 5.6 `POST /emar/administration/{uuid}/regularization` (requires `eMAR: Regularize`) → `200` `record`

`{ "order": "<DrugOrder uuid of the same patient>" }`. The order must belong to the patient and be activated at or
after the administration time (not retroactive).

### 5.7 `POST /emar/administration/{uuid}/suspected-adr` → `201` `suspectedAdr`

Requires `eMAR: Record` or `eMAR: Record With Countersignature`.

```json
{
  "description": "Urticaria on the forearm 10 min after",
  "onsetDate": "2026-10-23T10:25:00-05:00",
  "identifiedDate": "2026-10-23T10:30:00-05:00",
  "severity": "mild|moderate|severe",
  "action": "Infusion stopped; chlorphenamine IM"
}
```

Response `suspectedAdr`:
`{ "uuid", "record", "encounter", "patient", "medication", "restricted", "description", "onsetDate", "identifiedDate",
"severity", "action", "notification": { "status": "pending|notified", "date" }, "recordedBy", "dueDate": "…",
"hoursRemaining": 23.5, "overdue": false }`. Reporting deadline of the health professional: global properties
`emar.adrSevereReportingDeadlineHours` (default **24 h**) and `emar.adrNonSevereReportingDeadlineHours` (default
**72 h**).

### 5.8 `POST /emar/suspected-adr/{uuid}/notification` (requires `eMAR: Manage Pharmacovigilance`) → `200` `suspectedAdr`

`{ "date": "2026-10-23T12:00:00-05:00" }` (defaults to now).

### 5.9 Worklists

| Path | Privilege | Filters | Response |
|---|---|---|---|
| `GET /emar/pending/countersign` | `eMAR: Countersign` | `patient`, `location` | `{ "results": [record…] }` |
| `GET /emar/pending/regularization` | `eMAR: Regularize` | `patient`, `orderer` (provider) | `{ "results": [record…] }` with `regularization.dueDate` |
| `GET /emar/pending/adr` | `eMAR: Manage Pharmacovigilance` | `patient` | `{ "results": [suspectedAdr…] }` sorted by `dueDate` |

In worklists, restricted medications are shown with the «Restricted treatment» label unless the user has
`eMAR: View Restricted Medications`.

## Changes

- 23-Oct-2026: first version of the contract.
- 23-Oct-2026: the corrected-field extension carries the field **code** (like the administration type), not a uuid;
  `INVALID_TYPE` error and `user.recordsWithCountersign` added.
- 26-Oct-2026: `not-done` no longer stores or returns dose, unit, route, site, lot number or expiration date (it used
  to inherit them from the order). Same when a record is corrected to `not-done`.
- 28-Oct-2026 (0.2.0): module renamed `emar`; everything translated to English with no behaviour change:
  REST base `/ws/rest/v1/mar` → `/ws/rest/v1/emar` (paths, query parameters and JSON fields in English, error body
  `{"error":{"code","message"}}`); error codes `MAR_*` → `EMAR_*`; FHIR extensions moved to
  `http://fhir.openmrs.org/ext/emar/` with English names; coded values in English (`scheduled`, `single-dose`,
  `emergency`, `pending`, `countersigned`, `regularized`, `mild|moderate|severe`, `notified`, field codes); privileges
  `eMAR: …`; ADR reporting deadlines configurable (`emar.adr*ReportingDeadlineHours`, same defaults); error messages and
  the restricted label localized (English, Spanish).
- 26-Dec-2026 (0.2.1): no contract change. Fixes a random HTTP 500 («Transaction rolled back») when anyone edited a
  clinical text obs while the record lock index was being reloaded.
