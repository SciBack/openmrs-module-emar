#!/usr/bin/env bash
# Common variables of the integration tests. Values come from env.sh (see env.example.sh).
ENV_FILE="${EMAR_TEST_ENV:-$(dirname "${BASH_SOURCE[0]}")/env.sh}"
[ -f "$ENV_FILE" ] || { echo "Missing $ENV_FILE (copy env.example.sh)"; exit 1; }
source "$ENV_FILE"
B=$EMAR_BASE; F=$B/ws/fhir2/R4; R=$B/ws/rest/v1
ADM="$EMAR_ADMIN"; NUR="$EMAR_NURSE"; PHY="$EMAR_PHYSICIAN"; NOP="$EMAR_NO_PRIVILEGES"; TEC="$EMAR_TECH"
PAT=$EMAR_PATIENT; ORD=$EMAR_ORDER
PROV_NUR=$EMAR_PROVIDER_NURSE; PROV_PHY=$EMAR_PROVIDER_PHYSICIAN
DRUG_IM=$EMAR_DRUG_IM; ROUTE_IM=$EMAR_ROUTE_IM; ML=$EMAR_UNIT_ML
LOC=$EMAR_LOCATION; U=5c1bac4d-4152-4000-8000-000000000
EXT=http://fhir.openmrs.org/ext/emar
req() { local t="$1"; shift; echo "### $t"; curl -s -w '\n[HTTP %{http_code}]\n' "$@"; echo; }
