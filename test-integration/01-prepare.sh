#!/usr/bin/env bash
# Prepares a DISPOSABLE server: active visit of the fictitious patient, HTEST technician and eMAR roles for the test
# users. Roles are referenced by uuid. Idempotent except for the person.
set -uo pipefail; cd "$(dirname "$0")"; source common.sh
J=(-H 'Content-Type: application/json')
short() { curl -s -w ' [HTTP %{http_code}]' "$@" | cut -c1-220; echo; }
echo "### nurse += eMAR: Nurse"
short -u "$ADM" "${J[@]}" -X POST "$R/user/$EMAR_NURSE_USER_UUID" -d "{\"roles\":[\"$EMAR_NURSE_BASE_ROLE_UUID\",\"f5b657b6-9a18-4d92-b302-d00ded07cdf8\"]}"
echo "### physician += eMAR: Physician"
short -u "$ADM" "${J[@]}" -X POST "$R/user/$EMAR_PHYSICIAN_USER_UUID" -d "{\"roles\":[\"$EMAR_PHYSICIAN_BASE_ROLE_UUID\",\"f3abb833-53b8-4945-96c0-8f1386019cad\"]}"
TECH_USER=${TEC%%:*}; TECH_PASS=${TEC#*:}
if ! curl -s -u "$ADM" "$R/user?username=$TECH_USER" | grep -q uuid; then
  PER=$(curl -s -u "$ADM" "$R/person?q=HTEST%20Nursing&v=custom:(uuid)" | grep -o '[0-9a-f-]\{36\}' | head -1)
  [ -z "$PER" ] && PER=$(curl -s -u "$ADM" "${J[@]}" -X POST "$R/person" -d '{"names":[{"givenName":"Technician","familyName":"HTEST Nursing"}],"gender":"F","birthdate":"1995-01-01"}' | grep -o '"uuid":"[^"]*"' | head -1 | cut -d'"' -f4)
  echo "### user $TECH_USER (person $PER) with eMAR: Supervised Recorder"
  short -u "$ADM" "${J[@]}" -X POST "$R/user" -d "{\"person\":\"$PER\",\"username\":\"$TECH_USER\",\"password\":\"$TECH_PASS\",\"roles\":[\"$EMAR_TECH_BASE_ROLE_UUID\",\"e835152c-f1f2-4650-898f-e1af94e747de\"]}"
  echo "### provider HTEST-TECH-01"
  short -u "$ADM" "${J[@]}" -X POST "$R/provider" -d "{\"person\":\"$PER\",\"identifier\":\"HTEST-TECH-01\"}"
fi
if ! curl -s -u "$ADM" "$R/visit?patient=$PAT&includeInactive=false" | grep -q uuid; then
  echo "### active visit of the fictitious patient"
  short -u "$ADM" "${J[@]}" -X POST "$R/visit" -d "{\"patient\":\"$PAT\",\"visitType\":\"$EMAR_VISIT_TYPE\",\"location\":\"$LOC\",\"startDatetime\":\"$(date -v-3H +%Y-%m-%dT%H:%M:%S%z)\"}"
fi
echo "### state"; curl -s -u "$ADM" "$R/visit?patient=$PAT&includeInactive=false&v=custom:(uuid,startDatetime)"; echo
