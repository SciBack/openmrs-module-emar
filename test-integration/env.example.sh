#!/usr/bin/env bash
# Integration test environment. Copy to env.sh (git-ignored) and fill in.
# Use a DISPOSABLE server only (never a production or pilot instance) and fictitious data only
# (patient 99999901, notes "HTEST").
EMAR_BASE=http://127.0.0.1:8080/openmrs

# Credentials ("user:password")
EMAR_ADMIN=                 # superuser (setup and the restricted-medication global property)
EMAR_NURSE=                 # user whose role inherits "eMAR: Nurse"
EMAR_PHYSICIAN=             # user whose role inherits "eMAR: Physician"
EMAR_NO_PRIVILEGES=         # user without any eMAR privilege (e.g. a pharmacy user)
EMAR_TECH=htest.tech:Htest-Tech-2026   # created by 01-prepare.sh with "eMAR: Supervised Recorder"

# Users to grant the eMAR roles to (01-prepare.sh) and their existing base roles (kept)
EMAR_NURSE_USER_UUID=
EMAR_NURSE_BASE_ROLE_UUID=
EMAR_PHYSICIAN_USER_UUID=
EMAR_PHYSICIAN_BASE_ROLE_UUID=
EMAR_TECH_BASE_ROLE_UUID=   # a base role for the technician user

# Fictitious clinical data
EMAR_PATIENT=               # patient uuid (fictitious, e.g. identifier 99999901)
EMAR_ORDER=                 # active DrugOrder of that patient
EMAR_PROVIDER_NURSE=        # provider of EMAR_NURSE
EMAR_PROVIDER_PHYSICIAN=    # provider of EMAR_PHYSICIAN
EMAR_DRUG_IM=               # Drug for the ad hoc case (an intramuscular injection)
EMAR_DRUG_IM_CONCEPT=       # concept of that Drug
EMAR_ROUTE_IM=160243AAAAAAAAAAAAAAAAAAAAAAAAAAAAAA   # CIEL: intramuscular
EMAR_UNIT_ML=162263AAAAAAAAAAAAAAAAAAAAAAAAAAAAAA    # CIEL: milliliter
EMAR_FREQUENCY=             # an OrderFrequency uuid
EMAR_LOCATION=              # login/visit location
EMAR_VISIT_TYPE=            # visit type for the active visit
EMAR_ORDER_ENCOUNTER_TYPE=  # encounter type used to place orders by REST
EMAR_CLINICIAN_ENCOUNTER_ROLE=
EMAR_CARE_SETTING=6f0c9a92-6f24-11e3-af88-005056821db0   # core: outpatient
