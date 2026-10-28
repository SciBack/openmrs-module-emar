#!/usr/bin/env bash
# Integration test of the emar module against a DISPOSABLE server (see env.example.sh).
# Fictitious data: patient 99999901, notes "HTEST". Each case prints the expected and the obtained HTTP code.
# Requires BSD date (macOS) and python3.
set -uo pipefail; cd "$(dirname "$0")"; source common.sh
ago() { date -v-"$1"M +%Y-%m-%dT%H:%M:%S%z | sed -E 's/([0-9]{2})$/:\1/'; }
CT=(-H 'Content-Type: application/json'); FT=(-H 'Content-Type: application/fhir+json')
OUT=$(mktemp -d)
N=0; OK=0
check() { # check "title" expected user method url [body]
	local t="$1" exp="$2" u="$3" m="$4" url="$5" body="${6:-}"
	N=$((N+1))
	if [ -n "$body" ]; then
		curl -s -o "$OUT/r.json" -w '%{http_code}' -u "$u" "${FT[@]}" -X "$m" "$url" -d "$body" > "$OUT/c"
	else
		curl -s -o "$OUT/r.json" -w '%{http_code}' -u "$u" -X "$m" "$url" > "$OUT/c"
	fi
	local c; c=$(cat "$OUT/c")
	[ "$c" = "$exp" ] && { OK=$((OK+1)); r="✅"; } || r="❌"
	printf '%s %02d %s → expected %s, got %s\n' "$r" "$N" "$t" "$exp" "$c"
	python3 - "$OUT/r.json" <<'P' 2>/dev/null
import json, sys
d = json.load(open(sys.argv[1]))
def pick(d):
    if d.get('resourceType') == 'OperationOutcome':
        i = d['issue'][0]; return {'code': (i.get('details', {}).get('coding') or [{}])[0].get('code'), 'diag': i.get('diagnostics', '')[:140]}
    if 'error' in d: e = d['error']; return {k: (str(e.get(k))[:140]) for k in ('code', 'message') if e.get(k)}
    return None
p = pick(d)
if p: print('      ', json.dumps(p, ensure_ascii=False))
P
}
field() { python3 -c "import json,sys;d=json.load(open(sys.argv[2]));print(eval(sys.argv[1]))" "$1" "$OUT/r.json" 2>/dev/null; }
ext() { python3 -c "import json,sys;d=json.load(open(sys.argv[2]));print([e for e in d.get('extension',[]) if e['url'].endswith(sys.argv[1])])" "$1" "$OUT/r.json"; }
ma() { # ma status extra request effective
	echo "{\"resourceType\":\"MedicationAdministration\",\"status\":\"$1\",$2 \"subject\":{\"reference\":\"Patient/$PAT\"},$3 \"effectiveDateTime\":\"$4\",\"note\":[{\"text\":\"HTEST integration test\"}]}"
}
REQ="\"request\":{\"reference\":\"MedicationRequest/$ORD\"},"

echo "== 1. Configuration and recording against the order"
check "GET /emar/configuration (nurse)" 200 "$NUR" GET "$R/emar/configuration"
echo "       privileges: $(field "d['user']['privileges']")"
echo "       reasons: $(field "[m['display'] for m in d['reasonsNotGiven']]")"
check "POST completed against the order (nurse)" 201 "$NUR" POST "$F/MedicationAdministration" "$(ma completed '' "$REQ" "$(ago 3)")"
ID1=$(field "d['id']"); ENC1=$(field "d['context']['reference'].split('/')[1]")
echo "       id=$ID1 dose=$(field "d['dosage']['dose']") route=$(field "d['dosage']['route']['coding'][0]['display']") performer=$(field "d['performer'][0]['actor']['display']") countersign=$(ext countersign-status)"
check "GET MedicationAdministration/{id}" 200 "$NUR" GET "$F/MedicationAdministration/$ID1"

echo "== 2. Rules (422) and privileges (403)"
check "not-done without reason" 422 "$NUR" POST "$F/MedicationAdministration" "$(ma not-done '' "$REQ" "$(ago 2)")"
check "not-done with a coded reason (refusal)" 201 "$NUR" POST "$F/MedicationAdministration" "$(ma not-done "\"statusReason\":[{\"coding\":[{\"code\":\"${U}112\"}],\"text\":\"HTEST afraid\"}]," "$REQ" "$(ago 2)")"
ID_ND=$(field "d['id']")
echo "       dosage (must be None: not-done inherits no dose or route from the order)=$(field "d.get('dosage')")"
[ "$(field "d.get('dosage')")" = "None" ] && { N=$((N+1)); OK=$((OK+1)); echo "✅ $N not-done without dose or route"; } || { N=$((N+1)); echo "❌ $N not-done carries dose or route"; }
check "late entry (2 h ago) without reason" 422 "$NUR" POST "$F/MedicationAdministration" "$(ma completed '' "$REQ" "$(ago 120)")"
check "late entry with reason" 201 "$NUR" POST "$F/MedicationAdministration" "$(ma completed "\"extension\":[{\"url\":\"$EXT/late-entry-reason\",\"valueString\":\"HTEST simultaneous care\"}]," "$REQ" "$(ago 120)")"
check "future time" 422 "$NUR" POST "$F/MedicationAdministration" "$(ma completed '' "$REQ" "2030-01-01T00:00:00-05:00")"
check "performer other than the user" 422 "$NUR" POST "$F/MedicationAdministration" "$(ma completed "\"performer\":[{\"actor\":{\"reference\":\"Practitioner/$PROV_PHY\"}}]," "$REQ" "$(ago 1)")"
check "user without eMAR records → 403, not 500" 403 "$NOP" POST "$F/MedicationAdministration" "$(ma completed '' "$REQ" "$(ago 1)")"
check "user without eMAR reads → 403" 403 "$NOP" GET "$F/MedicationAdministration/$ID1"
check "user without eMAR: REST /emar/configuration → 403" 403 "$NOP" GET "$R/emar/configuration"
check "search without patient or request → 400" 400 "$NUR" GET "$F/MedicationAdministration"
check "uuid that is not an eMAR record → 404" 404 "$NUR" GET "$F/MedicationAdministration/$PAT"

echo "== 3. Countersignature (technician → nurse)"
check "technician records (pending)" 201 "$TEC" POST "$F/MedicationAdministration" "$(ma completed '' "$REQ" "$(ago 1)")"
ID_T=$(field "d['id']"); echo "       countersign=$(ext countersign-status)"
check "countersignature worklist (nurse)" 200 "$NUR" GET "$R/emar/pending/countersign?patient=$PAT"
echo "       includes the technician's record: $(field "any(r['uuid']=='$ID_T' for r in d['results'])")"
check "technician tries to countersign → 403" 403 "$TEC" POST "$R/emar/administration/$ID_T/countersign" '{}'
check "nurse countersigns" 200 "$NUR" POST "$R/emar/administration/$ID_T/countersign" '{"note":"HTEST checked"}'
echo "       countersign=$(field "d['countersign']")"
check "countersign again → 422" 422 "$NUR" POST "$R/emar/administration/$ID_T/countersign" '{}'

echo "== 4. Ad hoc (verbal order) and regularization"
ADHOC="\"medicationReference\":{\"reference\":\"Medication/$DRUG_IM\"},\"reasonCode\":[{\"text\":\"HTEST verbal order\"}],\"dosage\":{\"dose\":{\"value\":1,\"code\":\"$ML\"},\"route\":{\"coding\":[{\"code\":\"$ROUTE_IM\"}]}},"
EX_A="\"extension\":[{\"url\":\"$EXT/administration-type\",\"valueCode\":\"ad-hoc\"},{\"url\":\"$EXT/ad-hoc-modality\",\"valueCode\":\"verbal\"}"
check "ad hoc without orderer" 422 "$NUR" POST "$F/MedicationAdministration" "$(ma completed "$ADHOC $EX_A]," '' "$(ago 1)")"
check "ad hoc with ordering clinician" 201 "$NUR" POST "$F/MedicationAdministration" "$(ma completed "$ADHOC $EX_A,{\"url\":\"$EXT/orderer\",\"valueReference\":{\"reference\":\"Practitioner/$PROV_PHY\"}}]," '' "$(ago 1)")"
ID_A=$(field "d['id']"); echo "       regularization=$(ext regularization-status) orderer=$(ext /orderer | cut -c1-120)"
check "technician ad hoc → 403 (no eMAR: Record Ad Hoc)" 403 "$TEC" POST "$F/MedicationAdministration" "$(ma completed "$ADHOC $EX_A,{\"url\":\"$EXT/orderer\",\"valueReference\":{\"reference\":\"Practitioner/$PROV_PHY\"}}]," '' "$(ago 1)")"
check "regularization worklist (physician)" 200 "$PHY" GET "$R/emar/pending/regularization?orderer=$PROV_PHY"
echo "       includes the ad hoc: $(field "any(r['uuid']=='$ID_A' for r in d['results'])"), dueDate=$(field "[r['regularization']['dueDate'] for r in d['results'] if r['uuid']=='$ID_A']")"
VIS=$(curl -s -u "$ADM" "$R/visit?patient=$PAT&includeInactive=false" | grep -o '[0-9a-f-]\{36\}' | head -1)
echo "       (the physician's order is created through core REST with its real time; an order from a previous run is stopped first)"
for o in $(curl -s -u "$ADM" "$R/order?patient=$PAT&v=custom:(uuid,action,drug:(uuid))" | python3 -c "import json,sys;[print(o['uuid']) for o in json.load(sys.stdin)['results'] if o.get('action')!='DISCONTINUE' and o.get('drug') and o['drug']['uuid']=='$DRUG_IM']"); do
	curl -s -o /dev/null -u "$ADM" "${CT[@]}" -X POST "$R/encounter" -d "{\"patient\":\"$PAT\",\"encounterType\":\"$EMAR_ORDER_ENCOUNTER_TYPE\",\"visit\":\"$VIS\",\"location\":\"$LOC\",\"encounterProviders\":[{\"provider\":\"$PROV_PHY\",\"encounterRole\":\"$EMAR_CLINICIAN_ENCOUNTER_ROLE\"}],\"orders\":[{\"type\":\"drugorder\",\"action\":\"DISCONTINUE\",\"previousOrder\":\"$o\",\"patient\":\"$PAT\",\"careSetting\":\"$EMAR_CARE_SETTING\",\"orderer\":\"$PROV_PHY\",\"drug\":\"$DRUG_IM\",\"concept\":\"$EMAR_DRUG_IM_CONCEPT\",\"orderReasonNonCoded\":\"HTEST previous run\"}]}"; done; sleep 2
curl -s -o "$OUT/r.json" -u "$ADM" "${CT[@]}" -X POST "$R/encounter" -d "{\"patient\":\"$PAT\",\"encounterType\":\"$EMAR_ORDER_ENCOUNTER_TYPE\",\"visit\":\"$VIS\",\"location\":\"$LOC\",\"encounterProviders\":[{\"provider\":\"$PROV_PHY\",\"encounterRole\":\"$EMAR_CLINICIAN_ENCOUNTER_ROLE\"}],\"orders\":[{\"type\":\"drugorder\",\"patient\":\"$PAT\",\"careSetting\":\"$EMAR_CARE_SETTING\",\"orderer\":\"$PROV_PHY\",\"drug\":\"$DRUG_IM\",\"dosingType\":\"org.openmrs.SimpleDosingInstructions\",\"dose\":1,\"doseUnits\":\"$ML\",\"route\":\"$ROUTE_IM\",\"frequency\":\"$EMAR_FREQUENCY\",\"quantity\":1,\"quantityUnits\":\"$ML\",\"numRefills\":0}]}"
ORD_REG=$(field "d['orders'][0]['uuid']"); echo "       regularizing order=$ORD_REG"
check "physician regularizes with the order" 200 "$PHY" POST "$R/emar/administration/$ID_A/regularization" "{\"order\":\"$ORD_REG\"}"
echo "       regularization=$(field "d['regularization']")"

echo "== 5. Correction with a reason, history and entered in error"
check "correction without reason → 422" 422 "$NUR" POST "$R/emar/administration/$ID1/correction" '{"correctedFields":["dose"],"changes":{"dose":0.5}}'
check "dose correction" 201 "$NUR" POST "$R/emar/administration/$ID1/correction" '{"reason":"HTEST typed 1; 0.5 was given","correctedFields":["dose"],"changes":{"dose":0.5}}'
ID1B=$(field "d['uuid']"); echo "       new=$ID1B previous=$(field "d['previousVersion']") dose=$(field "d['dose']") fields=$(field "d['correctedFields']")"
check "FHIR of the voided version → 404" 404 "$NUR" GET "$F/MedicationAdministration/$ID1"
check "FHIR of the current version" 200 "$NUR" GET "$F/MedicationAdministration/$ID1B"
echo "       previous-version=$(ext previous-version | cut -c1-140) corrected-field=$(ext corrected-field | cut -c1-120)"
check "history from the voided uuid" 200 "$NUR" GET "$R/emar/administration/$ID1/history"
echo "       versions=$(field "[(v['uuid'][:8],v['current'],v['dose'],v['voidReason']) for v in d['versions']]")"
check "correct the voided version → 422" 422 "$NUR" POST "$R/emar/administration/$ID1/correction" '{"reason":"x","correctedFields":["dose"],"changes":{"dose":2}}'
check "entered in error (not-done record)" 201 "$NUR" POST "$R/emar/administration/$ID_ND/correction" '{"reason":"HTEST wrong patient","correctedFields":["status"],"changes":{"status":"entered-in-error"}}'
echo "       status=$(field "d['status']")"

echo "== 6. Suspected adverse drug reaction"
check "record a severe suspected ADR" 201 "$NUR" POST "$R/emar/administration/$ID1B/suspected-adr" "{\"description\":\"HTEST urticaria\",\"identifiedDate\":\"$(ago 1)\",\"severity\":\"severe\",\"action\":\"HTEST observation\"}"
ADR=$(field "d['uuid']"); echo "       dueDate=$(field "d['dueDate']") hoursRemaining=$(field "d['hoursRemaining']")"
check "ADR worklist without eMAR: Manage Pharmacovigilance → 403" 403 "$NUR" GET "$R/emar/pending/adr"
check "ADR worklist (admin)" 200 "$ADM" GET "$R/emar/pending/adr?patient=$PAT"
echo "       includes: $(field "[(r['severity'],r['hoursRemaining'],r['overdue']) for r in d['results'] if r['uuid']=='$ADR']")"
check "notify" 200 "$ADM" POST "$R/emar/suspected-adr/$ADR/notification" '{}'
check "notify again → 422" 422 "$ADM" POST "$R/emar/suspected-adr/$ADR/notification" '{}'

echo "== 7. FHIR searches"
check "search patient" 200 "$NUR" GET "$F/MedicationAdministration?patient=$PAT"
echo "       total=$(field "d['total']")"
check "search request + status=completed" 200 "$NUR" GET "$F/MedicationAdministration?request=$ORD&status=completed"
echo "       total=$(field "d['total']") statuses=$(field "sorted(set(e['resource']['status'] for e in d.get('entry',[])))")"
check "search effective-time last 60 min" 200 "$NUR" GET "$F/MedicationAdministration?patient=$PAT&effective-time=ge$(ago 60 | cut -c1-19)"
echo "       total=$(field "d['total']")"

echo "== 8. Record locks (outside the module)"
curl -s -o "$OUT/r.json" -u "$ADM" "$R/obs/$ID1B?v=custom:(groupMembers:(uuid,concept:(uuid)))"
MEMBER=$(field "[m['uuid'] for m in d['groupMembers'] if m['concept']['uuid'].endswith('133')][0]")
check "REST POST /obs/{member} (physician with Edit Observations)" 403 "$PHY" POST "$R/obs/$MEMBER" '{"value":"HTEST altered"}'
check "REST POST /obs/{member} (admin)" 403 "$ADM" POST "$R/obs/$MEMBER" '{"value":"HTEST altered"}'
check "REST DELETE /obs/{group} (void)" 403 "$ADM" DELETE "$R/obs/$ID1B"
check "REST DELETE /obs/{group}?purge=true (purgeObs)" 403 "$ADM" DELETE "$R/obs/$ID1B?purge=true"
check "REST DELETE /encounter/{enc}?purge=true" 403 "$ADM" DELETE "$R/encounter/$ENC1?purge=true"
check "REST POST /obs new with an eMAR question concept" 403 "$ADM" POST "$R/obs" "{\"person\":\"$PAT\",\"concept\":\"${U}133\",\"obsDatetime\":\"$(ago 1)\",\"value\":\"HTEST\"}"
echo "       (fhir2 FHIR DELETE voids through the DAO: stopped by the Hibernate interceptor; fhir2 answers an error)"
curl -s -o "$OUT/r.json" -w '       FHIR DELETE Observation/{group} → HTTP %{http_code}\n' -u "$ADM" -X DELETE "$F/Observation/$ID1B"
check "the group is still current after all of the above" 200 "$NUR" GET "$F/MedicationAdministration/$ID1B"
echo "       dose=$(field "d['dosage']['dose']['value']") note=$(field "d['note'][0]['text']")"

echo "== 9. Confidentiality (restricted medication)"
CONCEPT=$(curl -s -u "$ADM" "$R/order/$ORD?v=custom:(drug:(concept:(uuid)))" | grep -o '[0-9A-Za-z-]\{36\}' | head -1)
curl -s -o /dev/null -u "$ADM" "${CT[@]}" -X POST "$R/systemsetting" -d "{\"property\":\"emar.restrictedMedicationConcepts\",\"value\":\"$CONCEPT\"}"
check "nurse without eMAR: View Restricted Medications" 200 "$NUR" GET "$F/MedicationAdministration/$ID1B"
echo "       medication=$(field "d.get('medicationCodeableConcept',d.get('medicationReference'))") security=$(field "d['meta'].get('security')")"
check "admin (all privileges)" 200 "$ADM" GET "$F/MedicationAdministration/$ID1B"
echo "       medication=$(field "d.get('medicationReference',{}).get('display')")"
check "countersignature worklist masks the name" 200 "$NUR" GET "$R/emar/pending/countersign"
curl -s -o /dev/null -u "$ADM" -X DELETE "$R/systemsetting/emar.restrictedMedicationConcepts?purge=true"

echo; echo "SUMMARY: $OK of $N cases with the expected code"
